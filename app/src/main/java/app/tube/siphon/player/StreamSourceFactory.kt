package app.tube.siphon.player

import androidx.media3.common.C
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

/**
 * Turns a video's MediaItem (see [mediaItemFor]) into what ExoPlayer loads: separate video and
 * audio files played together, one combined file, a live HLS playlist, or audio alone. Separate
 * files are played through their DASH manifests when they have one, so they're fetched in small
 * ranges the way YouTube's servers require; otherwise as plain files. Each part keeps the item's
 * title and artwork, so the notification shows them whichever part ExoPlayer reports as current.
 */
class StreamSourceFactory(dataSourceFactory: DataSource.Factory) : MediaSource.Factory {
    private val progressive = ProgressiveMediaSource.Factory(dataSourceFactory)
    private val hls = HlsMediaSource.Factory(dataSourceFactory)
    private val dash = DashMediaSource.Factory(dataSourceFactory)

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
        return when (request.kind) {
            // Offsets adjusted, since the two files' timestamps needn't start at the same point.
            StreamKind.Split -> MergingMediaSource(
                /* adjustPeriodTimeOffsets = */ true,
                file(request.first, request.firstManifest),
                file(request.second ?: request.first, request.secondManifest),
            )
            StreamKind.AudioOnly -> file(request.first, request.firstManifest)
            StreamKind.Muxed -> progressive.createMediaSource(part(request.first))
            StreamKind.Hls -> hls.createMediaSource(part(request.first).buildUpon().setMimeType(MimeTypes.APPLICATION_M3U8).build())
        }
    }
}
