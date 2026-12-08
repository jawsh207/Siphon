package app.tube.siphon.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerTest {
    @Test fun timer() {
        assertFalse(sleepDue(null, 0))
        assertFalse(sleepDue(SleepTimer.EndOfVideo, 0))
        assertFalse(sleepDue(SleepTimer.At(1000), 999))
        assertTrue(sleepDue(SleepTimer.At(1000), 1000))
        assertEquals(15L, minutesLeft(SleepTimer.At(15 * 60_000L), 0))
        assertEquals(1L, minutesLeft(SleepTimer.At(61_000), 30_000))
        assertNull(minutesLeft(SleepTimer.EndOfVideo, 0))
    }

    private fun queue(index: Int) = PlayQueue("q", listOf("a", "b", "c", "d").map { QueuedVideo("https://www.youtube.com/watch?v=${it.repeat(11)}", it) }, index)

    @Test fun removing() {
        assertEquals(listOf("a", "c", "d"), queue(2).without(1)!!.videos.map { it.title })
        assertEquals(1, queue(2).without(1)!!.index)
        assertEquals(2, queue(2).without(3)!!.index)
        // The one playing can't be removed.
        assertEquals(queue(2), queue(2).without(2))
    }

    @Test fun moving() {
        val moved = queue(1).moved(3, 0)
        assertEquals(listOf("d", "a", "b", "c"), moved.videos.map { it.title })
        assertEquals("b", moved.current?.title)
    }
}
