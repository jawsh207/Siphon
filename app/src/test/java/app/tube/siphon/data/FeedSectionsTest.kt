package app.tube.siphon.data

import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class FeedSectionsTest {
    private val zone = ZoneId.of("America/New_York")
    private val now = ZonedDateTime.of(2026, 12, 2, 9, 0, 0, 0, zone)

    private fun at(daysAgo: Long, hour: Int) = now.minusDays(daysAgo).withHour(hour).toInstant().toEpochMilli()
    private fun section(daysAgo: Long, hour: Int = 12) = feedSection(at(daysAgo, hour), now.toInstant().toEpochMilli(), zone)

    @Test fun byCalendarDayNotHours() {
        // 00:30 today is today, 23:30 yesterday is yesterday, though both are under 10 hours ago.
        assertEquals(FeedSection.Today, section(0, 0))
        assertEquals(FeedSection.Yesterday, section(1, 23))
    }

    @Test fun laterGroups() {
        assertEquals(FeedSection.ThisWeek, section(2))
        assertEquals(FeedSection.ThisWeek, section(6))
        assertEquals(FeedSection.ThisMonth, section(7))
        assertEquals(FeedSection.ThisMonth, section(29))
        assertEquals(FeedSection.Older, section(30))
    }

    @Test fun futureTimesCountAsToday() {
        // Scheduled premieres can carry a time later today or after.
        assertEquals(FeedSection.Today, feedSection(now.plusDays(2).toInstant().toEpochMilli(), now.toInstant().toEpochMilli(), zone))
    }

    @Test fun groupsInOrderWithoutEmptyOnes() {
        val items = listOf(at(0, 8), at(3, 12), at(3, 10), at(40, 12))
        val groups = groupFeed(items, now.toInstant().toEpochMilli(), zone) { it }
        assertEquals(listOf(FeedSection.Today, FeedSection.ThisWeek, FeedSection.Older), groups.map { it.first })
        assertEquals(2, groups[1].second.size)
    }
}
