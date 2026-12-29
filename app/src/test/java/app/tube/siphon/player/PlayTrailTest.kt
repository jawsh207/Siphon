package app.tube.siphon.player

import app.tube.siphon.extract.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayTrailTest {
    private fun url(letter: Char) = "https://www.youtube.com/watch?v=" + letter.toString().repeat(11)

    private fun video(letter: Char, short: Boolean = false, live: Boolean = false) = Video(
        url = url(letter), id = letter.toString().repeat(11), title = "", channelName = "", channelUrl = null, thumbnailUrl = null,
        durationSeconds = 1, viewCount = 1, uploadedAt = null, uploadedText = null, isShort = short, isLive = live,
    )

    @Test fun goesBackTheWayItCame() {
        val trail = PlayTrail().moved(url('a'), url('b')).moved(url('b'), url('c'))
        assertEquals(url('b'), trail.previousOf(url('c')))
        assertEquals(url('a'), trail.back().previousOf(url('b')))
        assertNull(trail.back().back().previousOf(url('a')))
    }

    @Test fun aVideoOpenedByHandStartsAgain() {
        val trail = PlayTrail().moved(url('a'), url('b'))
        assertNull(trail.previousOf(url('x')))
        assertEquals(listOf(url('x')), trail.moved(url('x'), url('y')).before)
    }

    @Test fun upNextLeavesOutShortsLiveAndItself() {
        val related = listOf(video('s', short = true), video('l', live = true), video('a'), video('b'))
        assertEquals(url('b'), upNext(related, url('a'), PlayTrail())?.url)
        assertNull(upNext(related.take(3), url('a'), PlayTrail()))
    }

    @Test fun upNextDoesNotBounceBack() {
        val trail = PlayTrail().moved(url('a'), url('b'))
        assertEquals(url('c'), upNext(listOf(video('a'), video('c')), url('b'), trail)?.url)
        // Unless there's nothing else, or the trail led somewhere else.
        assertEquals(url('a'), upNext(listOf(video('a')), url('b'), trail)?.url)
        assertEquals(url('a'), upNext(listOf(video('a'), video('c')), url('z'), trail)?.url)
    }
}
