package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchProgressTest {
    private fun entry(positionMs: Long, finished: Boolean = false, durationSeconds: Long = 600) =
        WatchEntry("aaaaaaaaaaa", "u", "t", "c", null, null, durationSeconds, positionMs, finished, 0)

    @Test fun finishedNearTheEnd() {
        assertTrue(isFinished(590_000, 600_000))
        assertFalse(isFinished(500_000, 600_000))
        // Past 95% of a long video counts, for end screens.
        assertTrue(isFinished(3_450_000, 3_600_000))
        assertFalse(isFinished(10_000, 0))
    }

    @Test fun resumeOnlyFromAMeaningfulPoint() {
        assertEquals(0L, resumePositionMs(null))
        assertEquals(0L, resumePositionMs(entry(3_000)))
        assertEquals(0L, resumePositionMs(entry(300_000, finished = true)))
        assertEquals(300_000L, resumePositionMs(entry(300_000)))
    }

    @Test fun fractions() {
        assertEquals(0.5f, watchedFraction(entry(300_000)), 0.001f)
        assertEquals(1f, watchedFraction(entry(10, finished = true)), 0f)
        assertEquals(0f, watchedFraction(entry(10_000, durationSeconds = -1)), 0f)
    }
}
