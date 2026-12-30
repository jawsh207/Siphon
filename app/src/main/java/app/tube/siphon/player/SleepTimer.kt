package app.tube.siphon.player

/** When playback should stop by itself: at a time, or when the video playing ends. */
sealed interface SleepTimer {
    /** Pause at [atMs] (milliseconds since 1970). */
    data class At(val atMs: Long) : SleepTimer

    /** Stop when the video playing now ends, instead of going on to the next one. */
    data object EndOfVideo : SleepTimer
}

/** Whether [timer] has run out at [nowMs]: only a timer set for a time can. */
fun sleepDue(timer: SleepTimer?, nowMs: Long): Boolean = timer is SleepTimer.At && nowMs >= timer.atMs

/** Whole minutes left on [timer] at [nowMs], rounded up; null for none or for end of video. */
fun minutesLeft(timer: SleepTimer?, nowMs: Long): Long? =
    (timer as? SleepTimer.At)?.let { ((it.atMs - nowMs).coerceAtLeast(0) + 59_999) / 60_000 }

/** [queue] without its video at [position]; null if that leaves nothing, and the playing one stays playing. */
fun PlayQueue.without(position: Int): PlayQueue? {
    if (position !in videos.indices || position == index) return this
    val rest = videos.filterIndexed { i, _ -> i != position }
    return copy(videos = rest, index = if (position < index) index - 1 else index).takeIf { rest.isNotEmpty() }
}

/** [this] queue with the video at [from] moved to [to], the playing one still marked as playing. */
fun PlayQueue.moved(from: Int, to: Int): PlayQueue {
    if (from !in videos.indices || to !in videos.indices || from == to) return this
    val list = videos.toMutableList()
    val item = list.removeAt(from)
    list.add(to, item)
    // By place, not by looking for the video, which may be in the list twice.
    val playing = when {
        index == from -> to
        index in (from + 1)..to -> index - 1
        index in to until from -> index + 1
        else -> index
    }
    return copy(videos = list, index = playing)
}
