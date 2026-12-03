package app.tube.siphon.data

import app.tube.siphon.extract.Video
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedMergeTest {
    private val day = 24L * 60 * 60 * 1000
    private val now = Instant.parse("2026-12-02T12:00:00Z").toEpochMilli()
    private val channel = "UCuAXFkgsw1L7xaCfnd5JJOw"

    private fun video(id: String, uploadedAt: Long? = now - day, duration: Long = -1, short: Boolean = false) = Video(
        url = "https://www.youtube.com/watch?v=$id",
        id = id,
        title = "Title $id",
        channelName = "Channel",
        channelUrl = null,
        thumbnailUrl = "https://i.ytimg.com/vi/$id/hqdefault.jpg",
        durationSeconds = duration,
        viewCount = -1,
        uploadedAt = uploadedAt?.let { Instant.ofEpochMilli(it) },
        uploadedText = null,
        isShort = short,
        isLive = false,
    )

    private fun row(id: String, duration: Long, firstSeen: Long) = mergeFeed(channel, emptyList(), listOf(video(id)), firstSeen)
        .single().copy(durationSeconds = duration)

    @Test fun newVideosAreSeenNow() {
        val rows = mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa")), now)
        assertEquals(1, rows.size)
        assertEquals(now, rows[0].firstSeenAt)
        assertEquals(channel, rows[0].channelId)
        assertEquals("aaaaaaaaaaa", rows[0].videoId)
    }

    @Test fun keepsFirstSeenAndKnownDuration() {
        val earlier = now - 3 * day
        val existing = listOf(row("aaaaaaaaaaa", duration = 212, firstSeen = earlier))
        val merged = mergeFeed(channel, existing, listOf(video("aaaaaaaaaaa", duration = -1)), now).single()
        assertEquals(earlier, merged.firstSeenAt)
        assertEquals(212L, merged.durationSeconds)
    }

    @Test fun freshDurationWins() {
        val existing = listOf(row("aaaaaaaaaaa", duration = 212, firstSeen = now - day))
        assertEquals(300L, mergeFeed(channel, existing, listOf(video("aaaaaaaaaaa", duration = 300)), now).single().durationSeconds)
    }

    @Test fun missingUploadTimeFallsBackToNow() {
        assertEquals(now, mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa", uploadedAt = null)), now).single().uploadedAt)
    }

    @Test fun dropsOldVideosAndUnknownIds() {
        val old = video("bbbbbbbbbbb", uploadedAt = now - (FEED_KEEP_DAYS + 1) * day)
        val noId = video("x").copy(url = "https://example.com/x")
        assertTrue(mergeFeed(channel, emptyList(), listOf(old, noId), now).isEmpty())
    }

    @Test fun onceAShortAlwaysAShort() {
        val existing = mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa", short = true)), now)
        assertTrue(mergeFeed(channel, existing, listOf(video("aaaaaaaaaaa", short = false)), now).single().isShort)
    }

    @Test fun lengthsFilledFromTheVideosTab() {
        val rows = mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa"), video("bbbbbbbbbbb"), video("ccccccccccc", duration = 99)), now)
        val tab = listOf(video("aaaaaaaaaaa", duration = 300), video("ccccccccccc", duration = 120), video("zzzzzzzzzzz", duration = 50))
        val filled = fillDurations(rows, tab)
        // Only the one that had no length and is on the tab changes.
        assertEquals(listOf("aaaaaaaaaaa" to 300L), filled.map { it.videoId to it.durationSeconds })
    }

    @Test fun shortsMarkedFromTheShortsTab() {
        val rows = mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa"), video("bbbbbbbbbbb")), now)
        val marked = markShorts(rows, setOf("bbbbbbbbbbb"))
        assertEquals(listOf(false, true), marked.map { it.isShort })
    }

    @Test fun viewCountsTakenFreshOrKept() {
        val first = mergeFeed(channel, emptyList(), listOf(video("aaaaaaaaaaa").copy(viewCount = 100)), now)
        assertEquals(100L, first.single().viewCount)
        assertEquals(250L, mergeFeed(channel, first, listOf(video("aaaaaaaaaaa").copy(viewCount = 250)), now).single().viewCount)
        assertEquals(100L, mergeFeed(channel, first, listOf(video("aaaaaaaaaaa").copy(viewCount = -1)), now).single().viewCount)
    }
}
