package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadsTest {
    @Test fun roundTrip() {
        val video = DownloadedVideo("id", "https://www.youtube.com/watch?v=id", "T", "C", null, "https://i/t.jpg", 125, false, 720, 1234, 5, "/x/id.mp4")
        assertEquals(video, decodeDownload(encodeDownload(video)))
        assertNull(decodeDownload("{}"))
        assertNull(decodeDownload("nope"))
    }
}
