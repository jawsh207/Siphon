package app.tube.siphon.data

import app.tube.siphon.extract.Video
import app.tube.siphon.extract.channelIdOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** What identifies a channel among the hidden ones: its id, or its address when that isn't known. */
fun channelKeyOf(channelUrl: String): String = channelIdOf(channelUrl) ?: channelUrl

/** The videos (by id) and channels (by [channelKeyOf]) the user said they're not interested in. */
data class HiddenSet(val videos: Set<String> = emptySet(), val channels: Set<String> = emptySet()) {
    /** Whether [video] shouldn't be suggested. */
    fun hides(video: Video): Boolean = video.id in videos || video.channelUrl?.let { channelKeyOf(it) in channels } == true
}

/** The [HiddenSet] of the database's rows. */
fun hiddenSetOf(rows: List<HiddenItem>): HiddenSet {
    val (videos, channels) = rows.partition { it.kind == HiddenItem.VIDEO }
    return HiddenSet(videos.mapTo(HashSet()) { it.key }, channels.mapTo(HashSet()) { it.key })
}

/**
 * The suggestions the user doesn't want: videos, and whole channels, hidden from a suggestion's
 * long-press menu. They're left out wherever Siphon suggests something (Home, Shorts, Up next and
 * autoplay), but still show where the user went looking: searches, channel pages, the feed.
 */
class NotInterested(private val dao: HiddenDao, scope: CoroutineScope) {
    /** Everything hidden, latest first, for Settings. */
    val all: Flow<List<HiddenItem>> = dao.observe()

    /** What to leave out, for the screens; empty for a moment at launch, until it's been read. */
    val hidden: StateFlow<HiddenSet> = all.map(::hiddenSetOf).stateIn(scope, SharingStarted.Eagerly, HiddenSet())

    /** What to leave out, read now, for making a list of suggestions. */
    suspend fun current(): HiddenSet = hiddenSetOf(dao.all())

    /** Hides one video. */
    suspend fun hideVideo(video: Video): HiddenItem =
        HiddenItem(video.id, HiddenItem.VIDEO, video.title, System.currentTimeMillis()).also { dao.upsert(it) }

    /** Hides everything by [video]'s channel; null if its channel isn't known. */
    suspend fun hideChannel(video: Video): HiddenItem? {
        val url = video.channelUrl ?: return null
        return HiddenItem(channelKeyOf(url), HiddenItem.CHANNEL, video.channelName, System.currentTimeMillis()).also { dao.upsert(it) }
    }

    /** Lets something be suggested again. */
    suspend fun show(item: HiddenItem) = dao.delete(item.key)

    /** Lets everything be suggested again. */
    suspend fun showAll() = dao.clear()
}
