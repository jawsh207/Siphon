package app.tube.siphon.data

import app.tube.siphon.extract.Video
import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionsTest {
    private fun v(id: String, short: Boolean = false, live: Boolean = false) =
        Video("https://www.youtube.com/watch?v=$id", id, id, "c", null, null, 60, 1, null, null, short, live)

    @Test fun takenInTurnsWithoutRepeats() {
        val a = listOf(v("a1"), v("a2"), v("shared"))
        val b = listOf(v("shared"), v("b2"))
        assertEquals(listOf("a1", "shared", "a2", "b2"), mixSuggestions(listOf(a, b), emptySet()).map { it.id })
    }

    @Test fun leavesOutWatchedShortsAndLive() {
        val a = listOf(v("watched"), v("s", short = true), v("l", live = true), v("ok"))
        assertEquals(listOf("ok"), mixSuggestions(listOf(a), setOf("watched")).map { it.id })
    }

    @Test fun limit() {
        val a = (1..10).map { v("a$it") }
        assertEquals(3, mixSuggestions(listOf(a), emptySet(), limit = 3).size)
    }

    @Test fun continueWatchingOnlyUnfinished() {
        fun e(id: String, pos: Long, finished: Boolean) = WatchEntry(id, "u", "t", "c", null, null, 600, pos, finished, 0)
        val history = listOf(e("a", 120_000, false), e("b", 2_000, false), e("c", 590_000, true), e("d", 30_000, false))
        assertEquals(listOf("a", "d"), continueWatching(history).map { it.videoId })
    }
}
