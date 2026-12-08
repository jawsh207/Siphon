package app.tube.siphon.extract

/** The files to fetch for a download: a video file and its sound, one file with both, or sound alone. */
sealed interface DownloadPlan {
    /** The quality saved (shorter side, as "720p"), 0 for sound alone. */
    val quality: Int

    /** Separate picture and sound files, put together into one MP4 after fetching. */
    data class Split(val video: StreamOption, val audio: StreamOption) : DownloadPlan {
        override val quality get() = video.quality
    }

    /** One file with picture and sound. */
    data class Muxed(val stream: StreamOption) : DownloadPlan {
        override val quality get() = stream.quality
    }

    /** Sound alone, as an M4A file. */
    data class Audio(val audio: StreamOption) : DownloadPlan {
        override val quality get() = 0
    }
}

/** Whether [stream] is in an MP4-family container (MP4 video, M4A sound), which Android can put together. */
private fun isMp4(stream: StreamOption) = stream.mimeType?.contains("mp4") == true

/**
 * What to download for [streams]: sound alone ([audioOnly]), or the best picture no taller than
 * [maxQuality] with the best sound. Only MP4-family files are used, since Android's own tools
 * can put those together into a file any player opens: H.264 pictures first (they play
 * everywhere), AV1 if that's all there is at that quality, and AAC sound in M4A, preferring the
 * video's original language. A single file with both is used when no separate picture fits.
 * Null when nothing suitable is offered (a live video, say).
 */
fun chooseDownload(streams: Streams, audioOnly: Boolean, maxQuality: Int): DownloadPlan? {
    val sounds = streams.audio.filter(::isMp4)
    val sound = (sounds.filter { it.audioKind == null || it.audioKind == AudioKind.Original }.ifEmpty { sounds }).maxByOrNull { it.bitrate }
    if (audioOnly) return sound?.let { DownloadPlan.Audio(it) }
    val pictures = streams.videoOnly.filter { isMp4(it) && it.quality in 1..maxQuality }
    val best = pictures.maxOfOrNull { it.quality }
    val picture = pictures.filter { it.quality == best }
        .sortedWith(compareByDescending<StreamOption> { it.codec?.startsWith("avc1") == true }.thenByDescending { it.fps }.thenByDescending { it.bitrate })
        .firstOrNull()
    if (picture != null && sound != null) return DownloadPlan.Split(picture, sound)
    return streams.muxed.filter { isMp4(it) && it.quality <= maxQuality }.maxByOrNull { it.quality }?.let { DownloadPlan.Muxed(it) }
}

/** The qualities a download can be saved at, for the choices offered (MP4 pictures, highest first). */
fun downloadQualities(streams: Streams): List<Int> =
    (streams.videoOnly + streams.muxed).filter { isMp4(it) && it.quality > 0 }.map { it.quality }.distinct().sortedDescending()
