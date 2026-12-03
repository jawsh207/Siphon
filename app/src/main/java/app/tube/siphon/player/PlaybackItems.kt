package app.tube.siphon.player

import android.net.Uri
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import app.tube.siphon.extract.PlaybackPlan
import app.tube.siphon.extract.VideoDetails

/*
 * How a video travels from the screen to the playback service: as a MediaItem whose extras say
 * which streams to load. The screen and the service talk through a MediaController, which
 * carries MediaItems as Bundles, so the plan is written as plain strings.
 */

private const val KIND = "siphon.kind"
private const val FIRST = "siphon.first"
private const val SECOND = "siphon.second"

/** The kinds of [PlaybackPlan], as stored in a MediaItem. */
internal enum class StreamKind { Split, Muxed, Hls, AudioOnly }

/**
 * A MediaItem for [details] played by [plan]: identified by the video's address, with its title,
 * channel and thumbnail for the notification and lock screen.
 */
fun mediaItemFor(details: VideoDetails, plan: PlaybackPlan): MediaItem {
    val extras = Bundle()
    when (plan) {
        is PlaybackPlan.Split -> {
            extras.putString(KIND, StreamKind.Split.name)
            extras.putString(FIRST, plan.video.url)
            extras.putString(SECOND, plan.audio.url)
        }
        is PlaybackPlan.Muxed -> {
            extras.putString(KIND, StreamKind.Muxed.name)
            extras.putString(FIRST, plan.stream.url)
        }
        is PlaybackPlan.Hls -> {
            extras.putString(KIND, StreamKind.Hls.name)
            extras.putString(FIRST, plan.url)
        }
        is PlaybackPlan.AudioOnly -> {
            extras.putString(KIND, StreamKind.AudioOnly.name)
            extras.putString(FIRST, plan.audio.url)
        }
    }
    val video = details.video
    return MediaItem.Builder()
        .setMediaId(video.url)
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(video.title)
                .setArtist(video.channelName)
                .setArtworkUri(video.thumbnailUrl?.let(Uri::parse))
                .build(),
        )
        .setRequestMetadata(MediaItem.RequestMetadata.Builder().setMediaUri(Uri.parse(video.url)).setExtras(extras).build())
        .build()
}

/** The streams a MediaItem made by [mediaItemFor] asks for: its kind and one or two addresses. */
internal data class StreamRequest(val kind: StreamKind, val first: String, val second: String?)

/** Reads back what [mediaItemFor] wrote, or null for an item that didn't come from it. */
internal fun MediaItem.streamRequest(): StreamRequest? {
    val extras = requestMetadata.extras ?: return null
    val kind = extras.getString(KIND)?.let { name -> StreamKind.entries.firstOrNull { it.name == name } } ?: return null
    val first = extras.getString(FIRST) ?: return null
    return StreamRequest(kind, first, extras.getString(SECOND))
}
