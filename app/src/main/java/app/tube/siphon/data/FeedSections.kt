package app.tube.siphon.data

import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** The date groups the feed is split into, newest first. */
enum class FeedSection { Today, Yesterday, ThisWeek, ThisMonth, Older }

/**
 * Which group a video uploaded at [uploadedAt] falls in, by the phone's calendar days in [zone]:
 * today, yesterday, the rest of the last 7 days, the rest of the last 30, or older.
 */
fun feedSection(uploadedAt: Long, now: Long, zone: ZoneId): FeedSection {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = Instant.ofEpochMilli(uploadedAt).atZone(zone).toLocalDate()
    val daysAgo = ChronoUnit.DAYS.between(day, today)
    return when {
        daysAgo <= 0 -> FeedSection.Today
        daysAgo == 1L -> FeedSection.Yesterday
        daysAgo < 7 -> FeedSection.ThisWeek
        daysAgo < 30 -> FeedSection.ThisMonth
        else -> FeedSection.Older
    }
}

/**
 * Splits the feed (already newest first) into its date groups, in order, leaving out empty
 * ones. [uploadedAt] gives each video's upload time.
 */
fun <T> groupFeed(videos: List<T>, now: Long, zone: ZoneId, uploadedAt: (T) -> Long): List<Pair<FeedSection, List<T>>> =
    videos.groupBy { feedSection(uploadedAt(it), now, zone) }.toSortedMap().map { (section, items) -> section to items }
