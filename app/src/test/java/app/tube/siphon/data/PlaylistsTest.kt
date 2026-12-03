package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistsTest {
    @Test fun moving() {
        assertEquals(listOf("b", "a", "c"), moved(listOf("a", "b", "c"), 0, 1))
        assertEquals(listOf("c", "a", "b"), moved(listOf("a", "b", "c"), 2, 0))
        assertEquals(listOf("a", "b", "c"), moved(listOf("a", "b", "c"), 1, 5))
    }
}
