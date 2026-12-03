package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class YouTubeIdsTest {
    private val id = "dQw4w9WgXcQ"

    @Test fun videoIdFromEveryAddressForm() {
        listOf(
            "https://www.youtube.com/watch?v=$id",
            "https://youtube.com/watch?feature=share&v=$id&t=42",
            "https://m.youtube.com/watch?v=$id",
            "https://music.youtube.com/watch?v=$id&list=RD",
            "https://youtu.be/$id",
            "https://youtu.be/$id?t=10",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube.com/live/$id?si=abc",
            "https://www.youtube.com/embed/$id",
            "https://www.youtube-nocookie.com/embed/$id",
            " https://www.youtube.com/watch?v=$id ",
        ).forEach { assertEquals(it, id, videoIdOf(it)) }
    }

    @Test fun notAVideo() {
        assertNull(videoIdOf("https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw"))
        assertNull(videoIdOf("https://www.youtube.com/watch?v=short"))
        assertNull(videoIdOf("https://example.com/watch?v=$id"))
        assertNull(videoIdOf("not a url"))
    }

    @Test fun channelId() {
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", channelIdOf("https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw"))
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", channelIdOf("https://www.youtube.com/channel/UCuAXFkgsw1L7xaCfnd5JJOw/videos"))
        assertNull(channelIdOf("https://www.youtube.com/@handle"))
        assertNull(channelIdOf("https://www.youtube.com/channel/notanid"))
    }

    @Test fun canonicalAddressesRoundTrip() {
        assertEquals(id, videoIdOf(videoUrlOf(id)))
        assertEquals("UCuAXFkgsw1L7xaCfnd5JJOw", channelIdOf(channelUrlOf("UCuAXFkgsw1L7xaCfnd5JJOw")))
    }

    @Test fun playlistIds() {
        assertEquals("PLabc_123-x", playlistIdOf("https://www.youtube.com/playlist?list=PLabc_123-x"))
        assertEquals("PLabc", playlistIdOf("https://m.youtube.com/watch?v=$id&list=PLabc&index=2"))
        assertNull(playlistIdOf("https://www.youtube.com/watch?v=$id"))
        assertNull(playlistIdOf("https://example.com/playlist?list=PLabc"))
        assertEquals("https://www.youtube.com/playlist?list=PLabc", playlistUrlOf("PLabc"))
    }
}
