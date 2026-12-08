package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UploadNotificationsTest {
    private val day = 24 * 60 * 60 * 1000L
    private val now = 100 * day

    private fun video(id: String, seen: Long, uploaded: Long, short: Boolean = false, live: Boolean = false) =
        FeedVideo(id, "c", "u$id", "t$id", "C", null, 60, uploaded, short, live, seen)

    @Test fun picksNewRecentUploads() {
        val since = now - day
        val videos = listOf(
            video("new", seen = now, uploaded = now - 1000),
            video("newer", seen = now, uploaded = now - 10),
            video("seenBefore", seen = since - 1, uploaded = now - 1000),
            video("old", seen = now, uploaded = now - 5 * day),
            video("short", seen = now, uploaded = now - 1000, short = true),
            video("live", seen = now, uploaded = now - 1000, live = true),
        )
        assertEquals(listOf("newer", "new"), uploadsToNotify(videos, since, now, includeShorts = false).map { it.videoId })
        assertEquals(listOf("newer", "new", "short"), uploadsToNotify(videos, since, now, includeShorts = true).map { it.videoId })
    }
}
