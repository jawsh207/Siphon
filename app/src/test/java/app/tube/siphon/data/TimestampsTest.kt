package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimestampsTest {
    private val id = "dQw4w9WgXcQ"

    @Test fun linksToMomentsInThisVideo() {
        assertEquals(90L, timestampSeconds("https://www.youtube.com/watch?v=$id&t=90", id))
        assertEquals(90L, timestampSeconds("https://www.youtube.com/watch?v=$id&t=90s", id))
        assertEquals(90L, timestampSeconds("https://www.youtube.com/watch?v=$id&t=1m30s", id))
        assertEquals(3723L, timestampSeconds("https://youtu.be/$id?t=1h2m3s", id))
    }

    @Test fun notAMomentInThisVideo() {
        assertNull(timestampSeconds("https://www.youtube.com/watch?v=aaaaaaaaaaa&t=90", id))
        assertNull(timestampSeconds("https://www.youtube.com/watch?v=$id", id))
        assertNull(timestampSeconds("https://example.com/?t=90", id))
        assertNull(timestampSeconds("https://www.youtube.com/watch?v=$id&t=soon", id))
    }

    @Test fun times() {
        assertEquals(0L, parseTime("0"))
        assertEquals(45L, parseTime("45s"))
        assertEquals(120L, parseTime("2m"))
        assertNull(parseTime(""))
        assertNull(parseTime("-5"))
    }
}
