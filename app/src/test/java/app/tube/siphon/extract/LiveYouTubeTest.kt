package app.tube.siphon.extract

import java.nio.file.Files
import java.util.Locale
import kotlinx.coroutines.runBlocking
import okhttp3.Request
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * Checks against the real YouTube that everything the app needs still works with the current
 * extractor: search, suggestions, a channel and its tabs, the RSS feed, a video's streams
 * (including that a stream actually downloads) and comments.
 *
 * Skipped unless Gradle runs with -Plive. CI runs it before every release, on every extractor
 * update, and nightly; a failure there means YouTube has changed something.
 *
 * YouTube asks servers in data centres (such as GitHub's) to "sign in to confirm you're not a
 * bot" before it gives out a video's streams, whichever extractor is used, and now and then
 * answers them with a web page instead of data. Neither is a breakage the app can fix, so the
 * video and comment checks are skipped (reported as "couldn't check") rather than failed when it
 * happens. On a machine with a home connection they run in full.
 */
class LiveYouTubeTest {
    /** Sets up the source once for all the checks. */
    companion object {
        private lateinit var source: VideoSource

        /** Skips everything unless live tests were asked for. */
        @JvmStatic
        @BeforeClass
        fun setUp() {
            assumeTrue("live YouTube tests run with -Plive", System.getProperty("siphon.live") == "true")
            source = NewPipeSource.start(NewPipeSource.httpClient(Files.createTempDirectory("siphon-live").toFile()), Locale.US)
        }

        /** YouTube's first upload: short, old and unlikely to be taken down. */
        const val VIDEO = "https://www.youtube.com/watch?v=jNQXAC9IVRw"
    }

    @Test fun search() = runBlocking {
        val results = source.search("blender tutorial", SearchFilter.Videos)
        assertTrue("no search results", results.items.filterIsInstance<Video>().isNotEmpty())
        assertTrue("search has no next page", results.next != null)
        val more = source.moreSearch("blender tutorial", SearchFilter.Videos, results.next!!)
        assertTrue("second page of search is empty", more.items.isNotEmpty())
    }

    @Test fun searchChannels() = runBlocking {
        val results = source.search("blender", SearchFilter.Channels)
        assertTrue("no channels found", results.items.filterIsInstance<ChannelSummary>().isNotEmpty())
    }

    @Test fun publicLists() = runBlocking {
        // Home's chips; one empty list is fine (YouTube varies them by country), two aren't.
        val sizes = Kiosk.entries.associateWith { kiosk ->
            try {
                source.kiosk(kiosk).items.size
            } catch (_: SourceException) {
                0
            }
        }
        assertTrue("public lists are empty: $sizes", sizes.values.count { it > 0 } >= 2)
    }

    @Test fun shortsFromOtherChannels() = runBlocking {
        // The Shorts tab finds channels behind lists like this one, by id, and reads their Shorts tabs.
        val videos = source.search("#shorts", SearchFilter.Videos).items.filterIsInstance<Video>()
        val channels = videos.mapNotNull { it.channelUrl?.let(::channelIdOf) }.distinct()
        assertTrue("no channel ids in search results", channels.isNotEmpty())
        val found = channels.take(5).any { id ->
            try {
                source.channelShorts(id).any { videoIdOf(it.url) != null }
            } catch (_: SourceException.Unavailable) {
                false
            }
        }
        assertTrue("no Shorts on any of the channels", found)
    }

    @Test fun suggestions() = runBlocking {
        assertTrue("no suggestions", source.suggestions("how to").isNotEmpty())
    }

    @Test fun channelTabsAndFeed() = runBlocking {
        val found = source.search("blender", SearchFilter.Channels).items.filterIsInstance<ChannelSummary>()
        assertTrue("no channel to open", found.isNotEmpty())
        val channel = source.channel(found.first().url)
        assertTrue("channel has no name", channel.name.isNotBlank())
        val videosTab = channel.tabs.firstOrNull { it.kind == ChannelTabKind.Videos }
        assertTrue("channel has no Videos tab", videosTab != null)
        assertTrue("Videos tab is empty", source.channelTab(videosTab!!).items.isNotEmpty())
        val uploads = source.latestUploads(channel.url)
        assertTrue("RSS feed is empty", uploads.isNotEmpty())
        // The feed sorts and groups by upload time, so every entry needs one.
        assertTrue("RSS entries without an upload time", uploads.all { it.uploadedAt != null })
        assertTrue("RSS entries without a video id", uploads.all { videoIdOf(it.url) != null })
        // The feed fills in lengths from the Videos tab, fetched by channel id.
        val tab = source.channelVideos(channel.id)
        assertTrue("Videos tab by id is empty", tab.isNotEmpty())
        assertTrue("Videos tab has no lengths", tab.any { it.durationSeconds > 0 })
        // The Shorts tab answers (it may be empty for channels without Shorts).
        val shorts = source.channelShorts(channel.id)
        assertTrue("Shorts tab gave non-Shorts", shorts.all { it.isShort })
    }

    @Test fun videoStreamsDownload() = runBlocking {
        val details = unlessRefused { source.video(VIDEO) }
        assertTrue("video has no title", details.video.title.isNotBlank())
        val streams = details.streams
        assertTrue("no audio streams", streams.audio.isNotEmpty())
        assertTrue(
            "no video streams",
            streams.muxed.isNotEmpty() || streams.videoOnly.isNotEmpty() || streams.dashMpdUrl != null,
        )
        // YouTube can hand out addresses that then refuse to play (HTTP 403), so fetch the
        // first bytes of one to be sure.
        val audio = streams.audio.first().url
        val reply = NewPipeSource.httpClient(Files.createTempDirectory("siphon-live").toFile()).newCall(
            Request.Builder().url(audio).header("Range", "bytes=0-1023").build(),
        ).execute()
        reply.use { assertTrue("audio stream refused: HTTP ${it.code}", it.code == 200 || it.code == 206) }
    }

    @Test fun transcript() = runBlocking {
        // The captions fallback: the transcript panel on YouTube's website.
        val transcripts = TranscriptSource(NewPipeSource.httpClient(Files.createTempDirectory("siphon-transcript").toFile()))
        val result = transcripts.fetch("jNQXAC9IVRw")
        assertTrue("no transcript: $result", result is CaptionFetch.Loaded && result.cues.isNotEmpty())
    }

    @Test fun comments() = runBlocking {
        val comments = unlessBlocked { source.comments(VIDEO) }
        assertTrue("no comments", comments.items.isNotEmpty())
    }

    /**
     * Runs [block], skipping the test (rather than failing it) when YouTube refuses this machine
     * with its bot check, since that says nothing about whether the app works on a phone.
     */
    private suspend fun <T> unlessBlocked(block: suspend () -> T): T = try {
        block()
    } catch (e: SourceException.Blocked) {
        assumeTrue("BLOCKED: YouTube asked this machine to sign in (${e.cause?.javaClass?.simpleName}); couldn't check", false)
        throw e
    }

    /**
     * As [unlessBlocked], also skipping when YouTube says the test video "isn't available": it
     * says that to data centres it's limiting, about a video (YouTube's first upload) that is.
     */
    private suspend fun <T> unlessRefused(block: suspend () -> T): T = unlessBlocked {
        try {
            block()
        } catch (e: SourceException.Unavailable) {
            assumeTrue("BLOCKED: YouTube said YouTube's first video isn't available to this machine; couldn't check", !e.toString().contains("isn't available"))
            throw e
        }
    }

    @Test fun playlist() = runBlocking {
        val found = source.search("blender tutorial", SearchFilter.Playlists).items.filterIsInstance<PlaylistSummary>()
        assertTrue("no playlists found", found.isNotEmpty())
        val page = source.playlist(found.first().url)
        assertTrue("playlist has no name", page.name.isNotBlank())
        assertTrue("playlist has no videos", page.first.items.isNotEmpty())
    }
}
