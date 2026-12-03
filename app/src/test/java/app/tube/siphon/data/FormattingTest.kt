package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingTest {
    @Test fun durations() {
        assertEquals("0:00", formatDuration(0))
        assertEquals("0:42", formatDuration(42))
        assertEquals("4:13", formatDuration(253))
        assertEquals("59:59", formatDuration(3599))
        assertEquals("1:00:00", formatDuration(3600))
        assertEquals("1:02:03", formatDuration(3723))
        assertEquals("", formatDuration(-1))
    }

    @Test fun pastSearchesComeFirstAndAreMarked() {
        val merged = mergeSuggestions(past = listOf("blender"), remote = listOf("blender tutorial", "blender donut"))
        assertEquals(listOf("blender" to true, "blender tutorial" to false, "blender donut" to false), merged)
    }

    @Test fun remoteRepeatsOfPastSearchesAreDropped() {
        val merged = mergeSuggestions(past = listOf("Blender "), remote = listOf("blender", "blender 4"))
        assertEquals(listOf("Blender" to true, "blender 4" to false), merged)
    }

    @Test fun limitsApply() {
        val past = (1..10).map { "past $it" }
        val remote = (1..20).map { "remote $it" }
        val merged = mergeSuggestions(past, remote, maxPast = 3, limit = 5)
        assertEquals(3, merged.count { it.second })
        assertEquals(5, merged.size)
    }

    @Test fun blanksAreSkipped() {
        assertEquals(listOf("a" to false), mergeSuggestions(listOf(" "), listOf("", "a")))
    }
}
