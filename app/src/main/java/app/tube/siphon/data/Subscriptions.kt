package app.tube.siphon.data

import app.tube.siphon.extract.Channel
import kotlinx.coroutines.flow.Flow

/** A subscription that was removed, with its videos from the feed, so both can be put back as they were. */
data class RemovedSubscription(val subscription: Subscription, val videos: List<FeedVideo>)

/**
 * Subscribing, unsubscribing, importing and exporting, on top of the database. Screens use this
 * rather than the tables directly, so the rules (what's kept on re-subscribing, what an import
 * may change) live in one place. Channels that are added are handed to [onAdded], which fetches
 * their uploads so they appear in the feed straight away.
 */
class Subscriptions(private val dao: SubscriptionDao, private val feed: FeedDao, private val onAdded: (List<Subscription>) -> Unit) {
    /** Every subscription, by name. */
    fun observeAll(): Flow<List<Subscription>> = dao.observeAll()

    /** Whether the user subscribes to [channelId]. */
    fun observeIsSubscribed(channelId: String): Flow<Boolean> = dao.observeIsSubscribed(channelId)

    /** Subscribes to a channel from its page. */
    suspend fun subscribe(channel: Channel) = subscribe(channel.id, channel.url, channel.name, channel.avatarUrl)

    /** Subscribes to a channel known by its id, address, name and picture (as on a video's page). */
    suspend fun subscribe(channelId: String, url: String, name: String, avatarUrl: String?) {
        val sub = Subscription(channelId, url, name, avatarUrl, System.currentTimeMillis())
        dao.upsert(listOf(sub))
        onAdded(listOf(sub))
    }

    /**
     * Unsubscribes, returning what was removed so it can be put back with [restore]
     * (Undo). The channel's videos leave the feed straight away.
     */
    suspend fun unsubscribe(channelId: String): RemovedSubscription? {
        val existing = dao.get(channelId) ?: return null
        val videos = feed.forChannel(channelId)
        dao.delete(channelId)
        return RemovedSubscription(existing, videos)
    }

    /**
     * Puts back a subscription removed by [unsubscribe], as it was. Its feed videos come back with
     * it, so ones already seen aren't taken for new.
     */
    suspend fun restore(removed: RemovedSubscription) {
        dao.upsert(listOf(removed.subscription))
        feed.upsert(removed.videos)
        onAdded(listOf(removed.subscription))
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
        val subs = file.channels.map { Subscription(it.channelId, it.url, it.name, null, now) }
        val rowIds = dao.insertNew(subs)
        val added = subs.filterIndexed { index, _ -> rowIds[index] != -1L }
        if (added.isNotEmpty()) onAdded(added)
        return added.size
    }

    /** Every subscription as a NewPipe-format file's text. */
    suspend fun export(versionName: String, versionCode: Int): String =
        writeSubscriptionFile(dao.all(), versionName, versionCode)
}
