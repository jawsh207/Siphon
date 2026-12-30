package app.tube.siphon.extract

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class CachingVideoSourceTest {
    /** Counts calls, and answers with how many there have been. */
    private class Counting : VideoSource {
        var calls = 0
        override suspend fun suggestions(query: String) = listOf("$query ${++calls}")
        override suspend fun comments(videoUrl: String, page: NextPage?) = Results(emptyList<Comment>(), null).also { calls++ }
        override suspend fun search(query: String, filter: SearchFilter) = error("unused")
        override suspend fun moreSearch(query: String, filter: SearchFilter, page: NextPage) = error("unused")
        override suspend fun channel(url: String) = error("unused")
        override suspend fun channelTab(tab: ChannelTab, page: NextPage?) = error("unused")
        override suspend fun latestUploads(channelUrl: String) = error("unused")
        override suspend fun channelVideos(channelId: String) = error("unused")
        override suspend fun channelShorts(channelId: String) = error("unused")
        override suspend fun kiosk(kiosk: Kiosk, page: NextPage?) = Results(emptyList<ListItem>(), null).also { calls++ }
        override suspend fun playlist(url: String) = error("unused")
        override suspend fun morePlaylist(url: String, page: NextPage) = error("unused")
        override suspend fun video(url: String) = error("unused")
        override suspend fun replies(videoUrl: String, page: NextPage) = error("unused")
    }

    @Test fun keptWhileFresh() = runBlocking {
        var now = 0L
        val counting = Counting()
        val cached = CachingVideoSource(counting) { now }
        assertEquals(listOf("a 1"), cached.suggestions("a"))
        now += 9 * 60_000
        assertEquals(listOf("a 1"), cached.suggestions("a"))
        assertEquals(listOf("b 2"), cached.suggestions("b"))
        now += 2 * 60_000
        // Ten minutes on, "a" is asked again.
        assertEquals(listOf("a 3"), cached.suggestions("a"))
    }

    @Test fun forgettingAPublicList() = runBlocking {
        val counting = Counting()
        val cached = CachingVideoSource(counting) { 0L }
        cached.kiosk(Kiosk.Live)
        cached.kiosk(Kiosk.Live)
        assertEquals(1, counting.calls)
        cached.forget(Kiosk.Gaming)
        cached.kiosk(Kiosk.Live)
        assertEquals(1, counting.calls)
        cached.forget(Kiosk.Live)
        cached.kiosk(Kiosk.Live)
        assertEquals(2, counting.calls)
    }

    @Test fun laterPartsAndForgetting() = runBlocking {
        val counting = Counting()
        val cached = CachingVideoSource(counting) { 0L }
        cached.comments("v")
        cached.comments("v")
        assertEquals(1, counting.calls)
        cached.forget("v")
        cached.comments("v")
        assertEquals(2, counting.calls)
    }
}
