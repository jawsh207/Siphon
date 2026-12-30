package app.tube.siphon.extract

/** How to play a video: which streams the player loads. */
sealed interface PlaybackPlan {
    /** A separate video stream and audio stream, played together (YouTube's usual way above 360p). */
    data class Split(val video: StreamOption, val audio: StreamOption) : PlaybackPlan

    /** One stream with both picture and sound. */
    data class Muxed(val stream: StreamOption) : PlaybackPlan

    /** A live stream's HLS playlist, which adapts its quality by itself. */
    data class Hls(val url: String) : PlaybackPlan

    /** Sound only, for when there's no picture to show (or only sound is wanted). */
    data class AudioOnly(val audio: StreamOption) : PlaybackPlan
}

/**
 * Codecs phones decode best, best first. H.264 (avc1) is decoded in hardware everywhere; VP9 on
 * nearly every phone of the last several years and is the only choice above 1080p; AV1 decodes in
 * software on many phones, which drains the battery, so it comes last.
 */
private fun codecRank(codec: String?): Int {
    val c = codec.orEmpty().lowercase()
    return when {
        c.startsWith("avc1") -> 3
        c.startsWith("vp9") || c.startsWith("vp09") -> 2
        c.startsWith("av01") -> 0
        else -> 1
    }
}

/** Which audio track a stream belongs to: its language and kind, as one key ("en|Original"). */
fun audioTrackKey(option: StreamOption): String = "${option.audioLanguage.orEmpty()}|${option.audioKind?.name.orEmpty()}"

/**
 * The audio tracks a video has, one per language and kind (each in several bitrates), with the
 * video's own first. Empty or one entry means there's nothing to choose.
 */
fun audioTracks(audio: List<StreamOption>): List<StreamOption> =
    audio.groupBy(::audioTrackKey).values.map { it.first() }
        .sortedWith(compareBy({ it.audioKind != AudioKind.Original }, { it.audioLanguage.orEmpty() }))

/**
 * The sound to play: the track with [trackKey] (see [audioTrackKey]) when given and present;
 * otherwise the video's own sound, the original track when YouTube marks one (videos with dubs
 * list several), else any track not marked as a dub or described version. The highest bitrate
 * of that track.
 */
fun chooseAudio(audio: List<StreamOption>, trackKey: String? = null): StreamOption? {
    val chosen = trackKey?.let { key -> audio.filter { audioTrackKey(it) == key } }.orEmpty()
    val original = audio.filter { it.audioKind == AudioKind.Original }
    val unmarked = audio.filter { it.audioKind == null }
    val pool = chosen.ifEmpty { original }.ifEmpty { unmarked }.ifEmpty { audio }
    return pool.maxByOrNull { it.bitrate }
}

/**
 * The video stream to show at most [maxHeight] in [StreamOption.quality] (the shorter side, so
 * upright videos are judged like wide ones): the best that fits, then the
 * higher frame rate, then the codec phones decode best ([codecRank]). If none fits, the
 * smallest there is.
 */
fun chooseVideo(videos: List<StreamOption>, maxHeight: Int): StreamOption? {
    val fitting = videos.filter { it.quality in 1..maxHeight }
    if (fitting.isEmpty()) return videos.filter { it.quality > 0 }.minByOrNull { it.quality }
    return fitting.maxWithOrNull(compareBy<StreamOption>({ it.quality }, { it.fps }, { codecRank(it.codec) }, { it.bitrate }))
}

/**
 * Decides how to play a video at [maxHeight] (or sound only when [audioOnly]), in the audio track
 * [audioTrack] if given: a live stream plays its HLS playlist; otherwise separate video and audio
 * streams when both exist (always, when they carry the audio track asked for: a combined stream only
 * has the video's own), else a combined stream, else sound alone. Null when there's nothing
 * playable.
 */
fun choosePlayback(streams: Streams, isLive: Boolean, maxHeight: Int, audioOnly: Boolean = false, audioTrack: String? = null): PlaybackPlan? {
    if (isLive && streams.hlsUrl != null) return PlaybackPlan.Hls(streams.hlsUrl)
    val audio = chooseAudio(streams.audio, audioTrack)
    if (audioOnly && audio != null) return PlaybackPlan.AudioOnly(audio)
    val video = chooseVideo(streams.videoOnly, maxHeight)
    val muxed = chooseVideo(streams.muxed, maxHeight)
    val hasTrack = audioTrack != null && audio != null && audioTrackKey(audio) == audioTrack
    return when {
        video != null && audio != null && (muxed == null || video.quality > muxed.quality || hasTrack) -> PlaybackPlan.Split(video, audio)
        muxed != null -> PlaybackPlan.Muxed(muxed)
        streams.hlsUrl != null -> PlaybackPlan.Hls(streams.hlsUrl)
        audio != null -> PlaybackPlan.AudioOnly(audio)
        else -> null
    }
}

/** The qualities a video can be shown at (1080 for 1080p), best first, for the quality menu. */
fun availableHeights(streams: Streams): List<Int> =
    (streams.videoOnly + streams.muxed).map { it.quality }.filter { it > 0 }.distinct().sortedDescending()
