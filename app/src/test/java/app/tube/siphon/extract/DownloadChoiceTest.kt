package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DownloadChoiceTest {
    private fun video(q: Int, codec: String, mime: String = "video/mp4", fps: Int = 30) =
        StreamOption("v$q$codec", mime, q, fps, q * 1000, codec, isVideoOnly = true, isAudioOnly = false, label = "${q}p", width = q * 16 / 9)
    private fun audio(bitrate: Int, mime: String = "audio/mp4", kind: AudioKind? = null) =
        StreamOption("a$bitrate$mime$kind", mime, 0, 0, bitrate, "mp4a", isVideoOnly = false, isAudioOnly = true, label = "", audioKind = kind)

    private val streams = Streams(
        null, null,
        muxed = listOf(StreamOption("m360", "video/mp4", 360, 30, 500, "avc1", isVideoOnly = false, isAudioOnly = false, label = "360p", width = 640)),
        videoOnly = listOf(video(1080, "avc1"), video(1080, "av01"), video(720, "av01"), video(2160, "vp9", "video/webm"), video(480, "avc1")),
        audio = listOf(audio(128_000), audio(160_000, "audio/webm"), audio(192_000, kind = AudioKind.Dubbed), audio(48_000)),
    )

    @Test fun picksH264AndOriginalSound() {
        val plan = chooseDownload(streams, audioOnly = false, maxQuality = 1080) as DownloadPlan.Split
        assertEquals("v1080avc1", plan.video.url)
        assertEquals(128_000, plan.audio.bitrate)
    }

    @Test fun av1WhenThatsAllAtTheQuality() {
        val plan = chooseDownload(streams, audioOnly = false, maxQuality = 720) as DownloadPlan.Split
        assertEquals("v720av01", plan.video.url)
    }

    @Test fun soundAloneAndFallbacks() {
        assertEquals(128_000, (chooseDownload(streams, audioOnly = true, maxQuality = 0) as DownloadPlan.Audio).audio.bitrate)
        val onlyMuxed = streams.copy(videoOnly = emptyList())
        assertEquals("m360", (chooseDownload(onlyMuxed, audioOnly = false, maxQuality = 720) as DownloadPlan.Muxed).stream.url)
        assertNull(chooseDownload(Streams(null, "hls", emptyList(), emptyList(), emptyList()), audioOnly = false, maxQuality = 720))
        assertEquals(listOf(1080, 720, 480, 360), downloadQualities(streams))
    }
}
