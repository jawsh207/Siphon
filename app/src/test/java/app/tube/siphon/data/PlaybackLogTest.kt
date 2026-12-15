package app.tube.siphon.data

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackLogTest {
    @Test fun keepsTheNewestLinesAcrossRestarts() {
        val dir = Files.createTempDirectory("log").toFile()
        val log = PlaybackLog(dir)
        repeat(250) { log.add("line $it") }
        val lines = PlaybackLog(dir).lines()
        assertEquals(200, lines.size)
        assertTrue(lines.first().endsWith("line 50"))
        assertTrue(lines.last().endsWith("line 249"))
        log.clear()
        assertTrue(PlaybackLog(dir).lines().isEmpty())
    }

    @Test fun errorsWithTheirCauses() {
        val error = IllegalStateException("outer", java.io.IOException("inner"))
        assertEquals("IllegalStateException: outer ← IOException: inner", describeError(error))
    }
}
