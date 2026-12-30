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

    @Test fun fractionsInWholeHundredths() {
        val rows = listOf(
            WatchProgressRow("a", 1_000, 1_000, false),
            WatchProgressRow("b", 1_000, 500_100, false),
            WatchProgressRow("c", 1_000, 0, true),
            WatchProgressRow("d", -1, 5_000, false),
        )
        val made = watchedFractions(rows)
        assertEquals(0.01f, made["a"]!!, 0.0001f)
        assertEquals(0.51f, made["b"]!!, 0.0001f)
        assertEquals(1f, made["c"]!!, 0f)
        assertEquals(0f, made["d"]!!, 0f)
        // A few seconds more of a long video looks the same.
        assertEquals(made, watchedFractions(rows.map { if (it.videoId == "b") it.copy(positionMs = 505_000) else it }))
    }

    @Test fun fractions() {
        assertEquals(0.5f, watchedFraction(entry(300_000)), 0.001f)
        assertEquals(1f, watchedFraction(entry(10, finished = true)), 0f)
        assertEquals(0f, watchedFraction(entry(10_000, durationSeconds = -1)), 0f)
    }
}
