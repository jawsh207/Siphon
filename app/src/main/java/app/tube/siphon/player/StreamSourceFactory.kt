@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.tube.siphon.player

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import android.net.Uri
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.dash.manifest.DashManifestParser
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.text.DefaultSubtitleParserFactory
import androidx.media3.extractor.text.SubtitleExtractor

/**
 * Turns a video's MediaItem (see [mediaItemFor]) into what ExoPlayer loads: separate video and
 * audio files played together, one combined file, a live HLS playlist, or audio alone. Separate
 * files are played through their DASH manifests when they have one, so they're fetched in small
 * ranges the way YouTube's servers require; otherwise as plain files. Caption tracks are added
 * alongside. Each part keeps the item's title and artwork, so the notification shows them
 * whichever part ExoPlayer reports as current.
 */
class StreamSourceFactory(private val dataSourceFactory: DataSource.Factory) : MediaSource.Factory {
    private val subtitleParsers = DefaultSubtitleParserFactory()
    private val captionDataSources = ForgivingDataSource.Factory(dataSourceFactory)
    // Waits and tries again when YouTube says "too many requests" (YouTubeRetryPolicy).
    private val retry = YouTubeRetryPolicy()
    private val progressive = ProgressiveMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(retry)
    private val hls = HlsMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(retry)
    private val dash = DashMediaSource.Factory(dataSourceFactory).setLoadErrorHandlingPolicy(retry)

    override fun setDrmSessionManagerProvider(provider: DrmSessionManagerProvider): MediaSource.Factory = apply {
        progressive.setDrmSessionManagerProvider(provider)
        hls.setDrmSessionManagerProvider(provider)
        dash.setDrmSessionManagerProvider(provider)
    }

    override fun setLoadErrorHandlingPolicy(policy: LoadErrorHandlingPolicy): MediaSource.Factory = apply {
        progressive.setLoadErrorHandlingPolicy(policy)
        hls.setLoadErrorHandlingPolicy(policy)
        dash.setLoadErrorHandlingPolicy(policy)
    }

    override fun getSupportedTypes(): IntArray = intArrayOf(C.CONTENT_TYPE_OTHER, C.CONTENT_TYPE_HLS, C.CONTENT_TYPE_DASH)

    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val request = mediaItem.streamRequest() ?: return progressive.createMediaSource(mediaItem)
        fun part(url: String) = mediaItem.buildUpon().setUri(url).build()
        fun file(url: String, manifest: String?): MediaSource {
            val parsed = manifest?.let { text ->
                runCatching { DashManifestParser().parse(Uri.parse(url), text.byteInputStream()) }.getOrNull()
            }
            return if (parsed != null) dash.createMediaSource(parsed, part(url)) else progressive.createMediaSource(part(url))
        }
        val main = when (request.kind) {
            StreamKind.Split -> listOf(
                file(request.first, request.firstManifest),
                file(request.second ?: request.first, request.secondManifest),
            )
            StreamKind.AudioOnly -> listOf(file(request.first, request.firstManifest))
            StreamKind.Muxed -> listOf(progressive.createMediaSource(part(request.first)))
            StreamKind.Hls -> listOf(hls.createMediaSource(part(request.first).buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build()))
        }
        // Captions don't matter when only sound plays.
        val captions = if (request.kind == StreamKind.AudioOnly) emptyList() else request.captions.mapIndexed(::captionSource)
        val all = main + captions
        // Offsets adjusted, since the files' timestamps needn't start at the same point.
        return if (all.size == 1) all.single() else MergingMediaSource(/* adjustPeriodTimeOffsets = */ true, *all.toTypedArray())
    }

    /**
     * A caption track as its own source, parsed into captions as it's read (the way ExoPlayer's
     * own factory adds caption files), labelled so the settings sheet can list it.
     */
    private fun captionSource(index: Int, caption: CaptionRequest): MediaSource {
        val format = Format.Builder()
            .setId("caption:$index")
            .setSampleMimeType(MimeTypes.TEXT_VTT)
            .setLanguage(caption.language.ifEmpty { null })
            .setLabel(caption.label.ifEmpty { null })
            .build()
        val extractors = ExtractorsFactory { arrayOf(SubtitleExtractor(subtitleParsers.create(format), format)) }
        // A caption file that can't be fetched becomes an empty one rather than stopping playback.
        return ProgressiveMediaSource.Factory(captionDataSources, extractors).createMediaSource(MediaItem.fromUri(caption.url))
    }
}
