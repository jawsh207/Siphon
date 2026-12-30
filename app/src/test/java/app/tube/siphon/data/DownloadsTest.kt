package app.tube.siphon.data

import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsTest {
    @Test fun partsAreKeptApartByFile() {
        val address = "https://r1.googlevideo.com/videoplayback?id=o-A&itag=137&clen=1000&expire=1"
        assertEquals("id.137.1000.part", partName("id", address))
        // A fresh address for the same file carries on; another quality doesn't.
        assertEquals(partName("id", address), partName("id", address.replace("expire=1", "expire=2")))
        assertNotEquals(partName("id", address), partName("id", address.replace("137", "136")))
        assertEquals("id.140-lang_en.1000.part", partName("id", "https://r1.googlevideo.com/videoplayback?itag=140&clen=1000&xtags=lang%3Den"))
        assertNull(partName("id", "https://r1.googlevideo.com/videoplayback?itag=137"))
    }

    @Test fun connectionTrouble() {
        assertTrue(isConnectionTrouble(IOException("x", SocketTimeoutException())))
        assertTrue(isConnectionTrouble(UnknownHostException()))
        assertFalse(isConnectionTrouble(IOException("HTTP 403")))
    }

    @Test fun roundTrip() {
        val video = DownloadedVideo("id", "https://www.youtube.com/watch?v=id", "T", "C", null, "https://i/t.jpg", 125, false, 720, 1234, 5, "/x/id.mp4")
        assertEquals(video, decodeDownload(encodeDownload(video)))
        assertNull(decodeDownload("{}"))
        assertNull(decodeDownload("nope"))
    }
}
