package app.tube.siphon.data

import app.tube.siphon.extract.ChannelSummary
import app.tube.siphon.extract.PlaylistSummary
import app.tube.siphon.extract.Video
import java.nio.file.Files
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ListCacheTest {
    private val items = listOf(
        Video("https://www.youtube.com/watch?v=a", "a", "Title", "Chan", null, "https://i/a.jpg", 125, 42, Instant.ofEpochMilli(1_700_000_000_000), "1 day ago", false, true),
        Video("https://www.youtube.com/watch?v=b", "b", "B", "", "https://c", null, -1, -1, null, null, true, false),
        ChannelSummary("https://www.youtube.com/channel/c", "Chan", null, 1000, true),
        PlaylistSummary("https://www.youtube.com/playlist?list=p", "List", "https://i/p.jpg", null, 12),
    )

    @Test fun roundTrip() {
        val back = decodeList(encodeList(CachedList(5, items)))
        assertEquals(5L, back.savedAt)
        assertEquals(items, back.items)
    }

    @Test fun skipsWhatItCantRead() {
        val back = decodeList("""{"savedAt":1,"items":[{"kind":"video","url":"u"},{"kind":"channel","url":"c","name":"N"},{"kind":"other","url":"x"}]}""")
        assertEquals(listOf(ChannelSummary("c", "N", null, -1, false)), back.items)
    }

    @Test fun files() {
        val dir = Files.createTempDirectory("cache").toFile()
        val cache = ListCache(dir)
        assertNull(cache.read("home"))
        cache.write("home", items)
        assertEquals(items, cache.read("home")?.items)
        cache.writeRelated(mapOf("u" to CachedList(3, items.take(1))))
        assertEquals(mapOf("u" to CachedList(3, items.take(1))), cache.readRelated())
        dir.deleteRecursively()
    }
}
