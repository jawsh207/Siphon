package app.tube.siphon.data

import app.tube.siphon.extract.Video
import app.tube.siphon.extract.channelIdOf
import app.tube.siphon.extract.channelUrlOf
import java.time.Instant

/** A channel to look for Shorts on: its "UC…" id, and its name to show if its Shorts tab doesn't say. */
data class ShortsChannel(val id: String, val name: String)

/**
 * The channels behind watched videos ([history]) and suggested ones ([videos]), each once,
 * leaving out those in [exclude] (channel ids): where to look for Shorts beyond the user's
 * subscriptions. Videos whose channel isn't known by its id are skipped.
 */
fun shortsChannels(history: List<WatchEntry>, videos: List<Video>, exclude: Set<String>): List<ShortsChannel> {
    val seen = HashSet(exclude)
    return (history.map { it.channelUrl to it.channelName } + videos.map { it.channelUrl to it.channelName })
        .mapNotNull { (url, name) -> url?.let(::channelIdOf)?.takeIf(seen::add)?.let { ShortsChannel(it, name) } }
}

/**
 * One part of the Shorts tab: a Short from the user's subscriptions ([own]), then two from other
 * channels ([others], one list per channel, taken in turns so no channel dominates), and so on;
 * when one side runs out the other carries on. Shorts in [shown] (video ids) and repeats are left
 * out.
 */
fun mixShorts(own: List<Video>, others: List<List<Video>>, shown: Set<String>): List<Video> {
    val longest = others.maxOfOrNull { it.size } ?: 0
    val inTurns = (0 until longest).flatMap { i -> others.mapNotNull { it.getOrNull(i) } }
    val seen = HashSet(shown)
    val mine = own.filter { seen.add(it.id) }
    val rest = inTurns.filter { seen.add(it.id) }
    val out = ArrayList<Video>(mine.size + rest.size)
    var m = 0
    var r = 0
    while (m < mine.size || r < rest.size) {
        if (m < mine.size) out += mine[m++]
        repeat(2) { if (r < rest.size) out += rest[r++] }
    }
    return out
}

/** A video from the feed as the app's [Video], to show beside ones that came straight from YouTube. */
fun FeedVideo.toVideo(): Video = Video(
    url = url,
    id = videoId,
    title = title,
    channelName = channelName,
    channelUrl = channelUrlOf(channelId),
    thumbnailUrl = thumbnailUrl,
    durationSeconds = durationSeconds,
    viewCount = viewCount,
    uploadedAt = Instant.ofEpochMilli(uploadedAt),
    uploadedText = null,
    isShort = isShort,
    isLive = isLive,
)
