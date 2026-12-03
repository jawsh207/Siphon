package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChaptersTest {
    @Test fun plainList() {
        val text = """
            Thanks for watching!

            0:00 Intro
            1:05 - Setup
            12:30 | The results
            1:02:03 Outro
        """.trimIndent()
        val chapters = chaptersFromDescription(text, isHtml = false, durationSeconds = 4000)
        assertEquals(listOf("Intro", "Setup", "The results", "Outro"), chapters.map { it.title })
        assertEquals(listOf(0, 65, 750, 3723), chapters.map { it.startSeconds })
    }

    @Test fun timeAfterTitleAndBrackets() {
        val text = "Intro (00:00)\nMiddle - [2:00]\nEnd 4:00"
        val chapters = chaptersFromDescription(text, isHtml = false, durationSeconds = 300)
        assertEquals(listOf(0, 120, 240), chapters.map { it.startSeconds })
        assertEquals("Middle", chapters[1].title)
    }

    @Test fun html() {
        val html = """<a href="https://www.youtube.com/watch?v=x&amp;t=0s">0:00</a> Start<br><a href="#">1:00</a> Q&amp;A<br>2:00 End"""
        val chapters = chaptersFromDescription(html, isHtml = true, durationSeconds = 0)
        assertEquals(listOf("Start", "Q&A", "End"), chapters.map { it.title })
    }

    @Test fun notAList() {
        // Not starting at 0:00, too few, or out of order.
        assertTrue(chaptersFromDescription("1:00 a\n2:00 b\n3:00 c", false, 0).isEmpty())
        assertTrue(chaptersFromDescription("0:00 a\n2:00 b", false, 0).isEmpty())
        assertTrue(chaptersFromDescription("0:00 a\n2:00 b\n1:00 c", false, 0).isEmpty())
        assertTrue(chaptersFromDescription("See 0:00 and 1:00 and 2:00 in the video", false, 0).isEmpty())
    }

    @Test fun stopsAtTheVideosEnd() {
        val chapters = chaptersFromDescription("0:00 a\n1:00 b\n2:00 c\n9:00 d", false, durationSeconds = 300)
        assertEquals(3, chapters.size)
    }

    @Test fun chapterAtTime() {
        val chapters = listOf(Chapter("a", 0), Chapter("b", 60), Chapter("c", 120))
        assertEquals(0, chapterIndexAt(chapters, 0))
        assertEquals(1, chapterIndexAt(chapters, 119))
        assertEquals(2, chapterIndexAt(chapters, 500))
        assertEquals(-1, chapterIndexAt(emptyList(), 10))
    }
}
