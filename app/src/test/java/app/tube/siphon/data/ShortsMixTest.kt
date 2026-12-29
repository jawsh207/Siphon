package app.tube.siphon.data

import app.tube.siphon.extract.Video
import app.tube.siphon.extract.channelUrlOf
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortsMixTest {
    private fun channelId(letter: Char) = "UC" + letter.toString().repeat(22)

    private fun short(id: String, channelUrl: String? = null) = Video(
        url = "https://www.youtube.com/shorts/$id", id = id, title = id, channelName = "Channel $id", channelUrl = channelUrl,
        thumbnailUrl = null, durationSeconds = 30, viewCount = 1, uploadedAt = null, uploadedText = null, isShort = true, isLive = false,
    )

    private fun watched(id: String, channelUrl: String?) = WatchEntry(
        videoId = id, url = id, title = id, channelName = "Channel $id", channelUrl = channelUrl, thumbnailUrl = null,
        durationSeconds = 100, positionMs = 0, finished = true, lastWatchedAt = 0,
    )

    @Test fun oneOfYoursThenTwoOthersInTurns() {
        val mixed = mixShorts(listOf(short("a"), short("b")), listOf(listOf(short("x1"), short("x2")), listOf(short("y1"), short("y2"), short("y3"))), emptySet())
        assertEquals(listOf("a", "x1", "y1", "b", "x2", "y2", "y3"), mixed.map { it.id })
    }

    @Test fun eitherSideCanBeEmpty() {
        assertEquals(listOf("a", "b"), mixShorts(listOf(short("a"), short("b")), emptyList(), emptySet()).map { it.id })
        assertEquals(listOf("x", "y", "z"), mixShorts(emptyList(), listOf(listOf(short("x"), short("y"), short("z"))), emptySet()).map { it.id })
    }

    @Test fun leavesOutShownAndRepeated() {
        val mixed = mixShorts(listOf(short("a"), short("b")), listOf(listOf(short("b"), short("c"), short("d"))), setOf("a", "d"))
        assertEquals(listOf("b", "c"), mixed.map { it.id })
    }

    @Test fun channelsOnceEachWithoutSubscriptions() {
        val (one, two, three) = listOf('1', '2', '3').map(::channelId)
        val channels = shortsChannels(
            history = listOf(watched("h1", channelUrlOf(one)), watched("h2", channelUrlOf(two)), watched("h3", null)),
            videos = listOf(short("v1", channelUrlOf(two)), short("v2", channelUrlOf(three)), short("v3", "https://www.youtube.com/@handle")),
            exclude = setOf(one),
        )
        assertEquals(listOf(ShortsChannel(two, "Channel h2"), ShortsChannel(three, "Channel v2")), channels)
    }
}
