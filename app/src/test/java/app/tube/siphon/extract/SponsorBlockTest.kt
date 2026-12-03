package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SponsorBlockTest {
    private val reply = """
        [
          {"videoID": "other", "segments": [{"category": "sponsor", "actionType": "skip", "segment": [1.0, 20.0]}]},
          {"videoID": "abc", "hash": "x", "segments": [
            {"category": "selfpromo", "actionType": "skip", "segment": [300.5, 320.0], "UUID": "2"},
            {"category": "sponsor", "actionType": "skip", "segment": [12.25, 45.0], "UUID": "1"},
            {"category": "sponsor", "actionType": "mute", "segment": [50.0, 60.0]},
            {"category": "sponsor", "actionType": "full", "segment": [0, 0]},
            {"category": "poi_highlight", "actionType": "poi", "segment": [90.0, 90.0]},
            {"category": "interaction", "actionType": "skip", "segment": [100.0, 100.4]}
          ]}
        ]
    """.trimIndent()

    @Test fun keepsThisVideosSkips() {
        val segments = parseSegments(reply, "abc")
        assertEquals(
            listOf(
                SkipSegment(SegmentCategory.Sponsor, 12_250, 45_000),
                SkipSegment(SegmentCategory.SelfPromo, 300_500, 320_000),
            ),
            segments,
        )
    }

    @Test fun badReplies() {
        assertTrue(parseSegments("not json", "abc").isEmpty())
        assertTrue(parseSegments("{}", "abc").isEmpty())
        assertTrue(parseSegments("[]", "abc").isEmpty())
    }

    @Test fun prefixIsFourHexCharacters() {
        // SHA-256 of "dQw4w9WgXcQ" starts 5f6b.
        assertEquals("5f6b", hashPrefix("dQw4w9WgXcQ"))
    }

    @Test fun whereInASegment() {
        val segments = listOf(SkipSegment(SegmentCategory.Sponsor, 10_000, 20_000))
        assertNull(segmentAt(segments, 9_999))
        assertEquals(segments[0], segmentAt(segments, 10_000))
        assertEquals(segments[0], segmentAt(segments, 19_000))
        assertNull(segmentAt(segments, 19_600))
    }
}
