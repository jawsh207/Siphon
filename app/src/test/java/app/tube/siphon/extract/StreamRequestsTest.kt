package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamRequestsTest {
    @Test fun boundedAndOpenRanges() {
        assertEquals(100L to 199L, parseRange("bytes=100-199"))
        assertEquals(100L to null, parseRange("bytes=100-"))
        assertEquals(0L to 1023L, parseRange("bytes=0-1023"))
    }

    @Test fun wholeFileNeedsNoRange() {
        assertNull(parseRange("bytes=0-"))
    }

    @Test fun otherFormsStayHeaders() {
        assertNull(parseRange("bytes=0-10,20-30"))
        assertNull(parseRange("bytes=-500"))
        assertNull(parseRange("bytes=200-100"))
    }
}
