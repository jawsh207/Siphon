package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptsTest {
    @Test fun params() {
        // The value YouTube's website sends for the video HYrRYCSRxdE.
        assertEquals("qgkPCgtIWXJSWUNTUnhkRRgB", transcriptPanelParams("HYrRYCSRxdE"))
    }

    @Test fun answer() {
        fun line(time: String, vararg texts: String) =
            """{"macroMarkersPanelItemViewModel":{"item":{"timelineItemViewModel":{"timestamp":"$time","contentItems":[${texts.joinToString(",") { """{"transcriptSegmentViewModel":{"simpleText":"$it","timestamp":"$time"}}""" }}]}}}}"""
        val json = """{"responseContext":{},"content":{"a":{"contents":[${line("0:01", "All right,", "so here we are")},${line("0:05", "[Music]")},${line("1:02:03", "The end")},{"timelineChapterViewModel":{}}]}}}"""
        assertEquals(
            listOf(
                CaptionCue(1_000, 5_000, "All right, so here we are"),
                CaptionCue(5_000, 3_723_000, "[Music]"),
                CaptionCue(3_723_000, 3_728_000, "The end"),
            ),
            parseTranscriptPanel(json),
        )
        assertTrue(parseTranscriptPanel("""{"responseContext":{}}""").isEmpty())
        assertTrue(parseTranscriptPanel("nope").isEmpty())
    }
}
