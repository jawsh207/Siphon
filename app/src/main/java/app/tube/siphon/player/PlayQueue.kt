package app.tube.siphon.player

import app.tube.siphon.extract.videoIdOf

/** A video in a [PlayQueue]: its address and title (to show what's next). */
data class QueuedVideo(val url: String, val title: String)

/**
 * A playlist being played through: its [title], its videos in playing order and which one is
 * playing. When a video ends, or Next is pressed in the notification, the next one plays (before
 * autoplay is considered); opening any other video ends the queue.
 */
data class PlayQueue(val title: String, val videos: List<QueuedVideo>, val index: Int) {
    /** The video that should be playing. */
    val current: QueuedVideo? get() = videos.getOrNull(index)

    /** The video after it, or null at the end. */
    val next: QueuedVideo? get() = videos.getOrNull(index + 1)

    /** The video before it, or null at the start. */
    val previous: QueuedVideo? get() = videos.getOrNull(index - 1)

    /** Whether [url] is the video that should be playing (compared by video id). */
    fun isCurrent(url: String): Boolean = current?.let { sameVideo(it.url, url) } == true

    /** The queue moved on to the next video. */
    fun advanced(): PlayQueue = copy(index = index + 1)

    /** The queue went back to the previous video. */
    fun wentBack(): PlayQueue = copy(index = index - 1)
}

/** Whether two YouTube addresses are the same video, however each is written. */
fun sameVideo(a: String, b: String): Boolean = (videoIdOf(a) ?: a) == (videoIdOf(b) ?: b)
