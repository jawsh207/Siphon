package app.tube.siphon.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LinksTest {
    private val video = Screen.Video("https://www.youtube.com/watch?v=dQw4w9WgXcQ")

    @Test fun videos() {
        assertEquals(video, screenForLink("https://youtu.be/dQw4w9WgXcQ?si=abc"))
        assertEquals(video, screenForLink("https://m.youtube.com/watch?v=dQw4w9WgXcQ&list=PL1"))
        assertEquals(Screen.Video(video.url + "&t=90"), screenForLink("https://youtu.be/dQw4w9WgXcQ?si=abc&t=1m30s"))
        assertEquals(video, screenForLink("https://youtu.be/dQw4w9WgXcQ?t=0"))
        assertEquals(video, screenForLink("https://www.youtube.com/shorts/dQw4w9WgXcQ"))
        assertEquals(video, screenForLink("Look at this: https://youtu.be/dQw4w9WgXcQ."))
    }

    @Test fun playlistsAndChannels() {
        assertEquals(Screen.Playlist("https://www.youtube.com/playlist?list=PLabc_1"), screenForLink("https://youtube.com/playlist?list=PLabc_1&si=x"))
        assertEquals(Screen.Channel("https://www.youtube.com/@SomeOne"), screenForLink("https://www.youtube.com/@SomeOne/videos"))
        assertEquals(Screen.Channel("https://www.youtube.com/channel/UCabc"), screenForLink("https://youtube.com/channel/UCabc"))
        assertEquals(Screen.Channel("https://www.youtube.com/user/name"), screenForLink("https://www.youtube.com/user/name"))
    }

    @Test fun notYouTube() {
        assertNull(screenForLink("https://example.com/watch?v=dQw4w9WgXcQ"))
        assertNull(screenForLink("https://www.youtube.com/feed/trending"))
        assertNull(screenForLink("hello"))
    }
}
