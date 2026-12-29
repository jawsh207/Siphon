package app.tube.siphon.player

import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.Video

/** How many videos back the trail goes. */
private const val TRAIL_LENGTH = 50

/**
 * The videos played one after another to get to [current] ([before], oldest first, by address):
 * where Previous goes back to. Opening some other video by hand starts a new trail.
 */
data class PlayTrail(val before: List<String> = emptyList(), val current: String? = null) {
    /** Playback went on from [from] to [to]. */
    fun moved(from: String, to: String): PlayTrail =
        PlayTrail((if (isAt(from)) before else emptyList()).plus(from).takeLast(TRAIL_LENGTH), to)

    /** The video played before [url], or null if there's none (or [url] was opened by hand). */
    fun previousOf(url: String): String? = if (isAt(url)) before.lastOrNull() else null

    /** Playback went back to the video before. */
    fun back(): PlayTrail = PlayTrail(before.dropLast(1), before.lastOrNull())

    /** Whether [url] was played on the way to [at]. */
    fun passed(url: String, at: String): Boolean = isAt(at) && before.any { sameVideo(it, url) }

    private fun isAt(url: String) = current?.let { sameVideo(it, url) } == true
}

/**
 * The video to play after the one at [url], from its Up next list [related]: the first that isn't
 * a Short, live, or the same video, and wasn't just played on the way there ([trail]), since two
 * videos often suggest each other. If all were, the first of them.
 */
fun upNext(related: List<ListItem>, url: String, trail: PlayTrail): Video? {
    val candidates = related.filterIsInstance<Video>().filter { !it.isShort && !it.isLive && !sameVideo(it.url, url) }
    return candidates.firstOrNull { !trail.passed(it.url, at = url) } ?: candidates.firstOrNull()
}
