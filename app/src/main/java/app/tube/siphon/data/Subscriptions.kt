package app.tube.siphon.data

import app.tube.siphon.extract.Channel
import kotlinx.coroutines.flow.Flow

/**
 * Subscribing, unsubscribing, importing and exporting, on top of the database. Screens use this
 * rather than the tables directly, so the rules (what's kept on re-subscribing, what an import
 * may change) live in one place.
 */
class Subscriptions(private val dao: SubscriptionDao) {
    /** Every subscription, by name. */
    fun observeAll(): Flow<List<Subscription>> = dao.observeAll()

    /** Whether the user subscribes to [channelId]. */
    fun observeIsSubscribed(channelId: String): Flow<Boolean> = dao.observeIsSubscribed(channelId)

    /** Subscribes to a channel from its page. */
    suspend fun subscribe(channel: Channel) {
        dao.upsert(listOf(Subscription(channel.id, channel.url, channel.name, channel.avatarUrl, System.currentTimeMillis())))
    }

    /**
     * Unsubscribes, returning the removed subscription so it can be put back with [restore]
     * (Undo). The channel's videos leave the feed straight away.
     */
    suspend fun unsubscribe(channelId: String): Subscription? {
        val existing = dao.get(channelId) ?: return null
        dao.delete(channelId)
        return existing
    }

    /** Puts back a subscription removed by [unsubscribe], as it was. */
    suspend fun restore(subscription: Subscription) {
        dao.upsert(listOf(subscription))
    }

    /**
     * Brings a subscribed channel's name and avatar up to date after its page was opened.
     * Imported subscriptions have no avatar until then.
     */
    suspend fun refreshDetails(channel: Channel) {
        dao.updateDetails(channel.id, channel.name, channel.url, channel.avatarUrl)
    }

    /**
     * Adds the channels from an imported file. Channels already subscribed to are left as they
     * are. Returns how many were new.
     */
    suspend fun import(file: ImportedFile): Int {
        val now = System.currentTimeMillis()
        val added = dao.insertNew(file.channels.map { Subscription(it.channelId, it.url, it.name, null, now) })
        return added.count { it != -1L }
    }

    /** Every subscription as a NewPipe-format file's text. */
    suspend fun export(versionName: String, versionCode: Int): String =
        writeSubscriptionFile(dao.all(), versionName, versionCode)
}
