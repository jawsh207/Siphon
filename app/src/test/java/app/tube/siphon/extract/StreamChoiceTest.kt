package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamChoiceTest {
    private fun video(height: Int, codec: String, fps: Int = 30, bitrate: Int = height * 1000) =
        StreamOption("v$height$codec$fps", null, height, fps, bitrate, codec, isVideoOnly = true, isAudioOnly = false, label = "${height}p")
    private fun audio(bitrate: Int, kind: AudioKind? = null, lang: String? = null) =
        StreamOption("a$bitrate$kind$lang", null, 0, 0, bitrate, "opus", isVideoOnly = false, isAudioOnly = true, label = "", audioKind = kind, audioLanguage = lang)
    private fun muxed(height: Int) = video(height, "avc1").copy(url = "m$height", isVideoOnly = false)

    @Test fun tallestThatFitsThenBestCodec() {
        val videos = listOf(video(2160, "vp9"), video(1080, "av01"), video(1080, "vp9"), video(1080, "avc1"), video(720, "avc1"))
        assertEquals("v1080avc130", chooseVideo(videos, 1080)!!.url)
        assertEquals("v2160vp930", chooseVideo(videos, 2160)!!.url)
        assertEquals("v720avc130", chooseVideo(videos, 900)!!.url)
    }

    @Test fun higherFrameRateBeforeCodec() {
        val videos = listOf(video(1080, "avc1", fps = 30), video(1080, "vp9", fps = 60))
        assertEquals("v1080vp960", chooseVideo(videos, 1080)!!.url)
    }

    @Test fun smallestWhenNothingFits() {
        assertEquals("v720avc130", chooseVideo(listOf(video(1080, "avc1"), video(720, "avc1")), 360)!!.url)
    }

    @Test fun originalAudioOverDubsEvenIfLouder() {
        val tracks = listOf(audio(160, AudioKind.Dubbed, "de"), audio(128, AudioKind.Original, "en"), audio(64, AudioKind.Original, "en"))
        assertEquals("a128Originalen", chooseAudio(tracks)!!.url)
    }

    @Test fun unmarkedAudioWhenNoOriginal() {
        val tracks = listOf(audio(160, AudioKind.Descriptive), audio(128), audio(64))
        assertEquals("a128nullnull", chooseAudio(tracks)!!.url)
    }

    @Test fun splitBeatsLowerMuxed() {
        val streams = Streams(null, null, muxed = listOf(muxed(360)), videoOnly = listOf(video(1080, "avc1")), audio = listOf(audio(128)))
        val plan = choosePlayback(streams, isLive = false, maxHeight = 1080)
        assertEquals(PlaybackPlan.Split(video(1080, "avc1"), audio(128)), plan)
    }

    @Test fun chosenTrackBeatsMuxedOfTheSameQuality() {
        val dub = audio(128, AudioKind.Dubbed, "de")
        val streams = Streams(null, null, muxed = listOf(muxed(360)), videoOnly = listOf(video(360, "avc1")), audio = listOf(audio(128, AudioKind.Original, "en"), dub))
        assertEquals(PlaybackPlan.Split(video(360, "avc1"), dub), choosePlayback(streams, isLive = false, maxHeight = 360, audioTrack = audioTrackKey(dub)))
        assertEquals(PlaybackPlan.Muxed(muxed(360)), choosePlayback(streams, isLive = false, maxHeight = 360))
        // A track this video doesn't have changes nothing.
        assertEquals(PlaybackPlan.Muxed(muxed(360)), choosePlayback(streams, isLive = false, maxHeight = 360, audioTrack = "fr|Dubbed"))
    }

    @Test fun muxedWhenNoSplit() {
        val streams = Streams(null, null, muxed = listOf(muxed(360)), videoOnly = emptyList(), audio = emptyList())
        assertEquals(PlaybackPlan.Muxed(muxed(360)), choosePlayback(streams, isLive = false, maxHeight = 1080))
    }

    @Test fun liveUsesHls() {
        val streams = Streams(null, "https://hls", muxed = listOf(muxed(360)), videoOnly = emptyList(), audio = emptyList())
        assertEquals(PlaybackPlan.Hls("https://hls"), choosePlayback(streams, isLive = true, maxHeight = 1080))
    }

    @Test fun audioOnlyWhenAsked() {
        val streams = Streams(null, null, muxed = emptyList(), videoOnly = listOf(video(1080, "avc1")), audio = listOf(audio(128)))
        assertEquals(PlaybackPlan.AudioOnly(audio(128)), choosePlayback(streams, isLive = false, maxHeight = 1080, audioOnly = true))
    }

    @Test fun nothingPlayable() {
        assertNull(choosePlayback(Streams(null, null, emptyList(), emptyList(), emptyList()), isLive = false, maxHeight = 1080))
    }

    @Test fun heightsForTheMenu() {
        val streams = Streams(null, null, muxed = listOf(muxed(360)), videoOnly = listOf(video(1080, "avc1"), video(1080, "vp9"), video(720, "avc1")), audio = emptyList())
        assertEquals(listOf(1080, 720, 360), availableHeights(streams))
    }

    @Test fun chosenTrackWins() {
        val tracks = listOf(audio(160, AudioKind.Dubbed, "de"), audio(128, AudioKind.Original, "en"), audio(64, AudioKind.Dubbed, "de"))
        assertEquals("a160Dubbedde", chooseAudio(tracks, "de|Dubbed")!!.url)
        // A track that isn't there falls back to the original.
        assertEquals("a128Originalen", chooseAudio(tracks, "fr|Dubbed")!!.url)
    }

    @Test fun tracksListedOriginalFirst() {
        val tracks = listOf(audio(160, AudioKind.Dubbed, "de"), audio(64, AudioKind.Dubbed, "de"), audio(128, AudioKind.Original, "en"), audio(96, AudioKind.Dubbed, "es"))
        assertEquals(listOf("en|Original", "de|Dubbed", "es|Dubbed"), audioTracks(tracks).map(::audioTrackKey))
    }

    @Test fun uprightVideosJudgedByTheirShorterSide() {
        val short1080 = video(1920, "vp9").copy(url = "short1080", width = 1080)
        val short720 = video(1280, "vp9").copy(url = "short720", width = 720)
        assertEquals("short1080", chooseVideo(listOf(short1080, short720), 1080)!!.url)
        assertEquals(listOf(1080, 720), availableHeights(Streams(null, null, emptyList(), listOf(short1080, short720), emptyList())))
    }
}
