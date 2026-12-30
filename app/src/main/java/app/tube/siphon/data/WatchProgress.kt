package app.tube.siphon.data

import kotlin.math.ceil

/** Videos are counted as watched to the end within this much of it. */
private const val END_MARGIN_MS = 15_000L

/** Stopping in the first few seconds doesn't count as somewhere to resume from. */
private const val MIN_RESUME_MS = 5_000L

/**
 * Whether stopping at [positionMs] of a video [durationMs] long counts as having finished it:
 * within 15 seconds of the end, or past 95% (for long videos with end screens). Unknown lengths
 * (0 or less, as for live streams) never count as finished.
 */
fun isFinished(positionMs: Long, durationMs: Long): Boolean =
    durationMs > 0 && (positionMs >= durationMs - END_MARGIN_MS || positionMs >= durationMs * 95 / 100)

/**
 * Where to start a video again from its history [entry]: where it was left, unless it was
 * finished, barely started, or never watched, in which case from the beginning.
 */
fun resumePositionMs(entry: WatchEntry?): Long = when {
    entry == null || entry.finished -> 0
    entry.positionMs < MIN_RESUME_MS -> 0
    else -> entry.positionMs
}

/** How far through a video its history [entry] is, 0 to 1, for a progress bar on its thumbnail. */
fun watchedFraction(entry: WatchEntry): Float = fraction(entry.positionMs, entry.durationSeconds, entry.finished)

/**
 * How far through each video is, by its id, for the bars on thumbnails. In whole hundredths,
 * rounded up so a barely started one still shows, since finer steps can't be seen.
 */
fun watchedFractions(rows: List<WatchProgressRow>): Map<String, Float> =
    rows.associate { it.videoId to ceil(fraction(it.positionMs, it.durationSeconds, it.finished) * 100) / 100 }

private fun fraction(positionMs: Long, durationSeconds: Long, finished: Boolean): Float = when {
    finished -> 1f
    durationSeconds <= 0 -> 0f
    else -> (positionMs / (durationSeconds * 1000f)).coerceIn(0f, 1f)
}
