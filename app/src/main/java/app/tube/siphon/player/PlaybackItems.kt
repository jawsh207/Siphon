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
private const val FIRST_MANIFEST = "siphon.firstManifest"
private const val SECOND_MANIFEST = "siphon.secondManifest"
private const val VIDEO_ID = "siphon.videoId"
private const val CHANNEL_URL = "siphon.channelUrl"
private const val DURATION = "siphon.duration"
private const val LIVE = "siphon.live"
private const val AUDIO_TRACK = "siphon.audioTrack"

/** The kinds of [PlaybackPlan], as stored in a MediaItem. */
internal enum class StreamKind { Split, Muxed, Hls, AudioOnly, Local, LocalAudio }

/**
 * A MediaItem for [details] played by [plan] (with the audio track [audioTrack] if one was
 * chosen): identified by the video's address, with its title, channel and thumbnail for the
 * notification and lock screen, and what the history and the mini player need.
 */
fun mediaItemFor(details: VideoDetails, plan: PlaybackPlan, audioTrack: String? = null): MediaItem {
    val extras = Bundle()
    extras.putString(VIDEO_ID, details.video.id)
    extras.putString(CHANNEL_URL, details.video.channelUrl)
    extras.putLong(DURATION, details.video.durationSeconds)
    extras.putString(AUDIO_TRACK, audioTrack)
    extras.putBoolean(LIVE, details.video.isLive)
    when (plan) {
        is PlaybackPlan.Split -> {
            extras.putString(KIND, StreamKind.Split.name)
            extras.putString(FIRST, plan.video.url)
            extras.putString(SECOND, plan.audio.url)
            extras.putString(FIRST_MANIFEST, plan.video.dashManifest)
            extras.putString(SECOND_MANIFEST, plan.audio.dashManifest)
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
            extras.putString(FIRST_MANIFEST, plan.audio.dashManifest)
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

/**
 * A MediaItem for a downloaded video (its sound alone with [audioOnly], or if that's all that was saved), played from its file on the phone; otherwise
 * like [mediaItemFor]'s, so history, the mini player and the notification treat it the same.
 */
fun mediaItemForDownload(video: app.tube.siphon.data.DownloadedVideo, audioOnly: Boolean = false): MediaItem {
    val extras = Bundle()
    extras.putString(VIDEO_ID, video.videoId)
    extras.putString(CHANNEL_URL, video.channelUrl)
    extras.putLong(DURATION, video.durationSeconds)
    extras.putString(KIND, if (video.audioOnly || audioOnly) StreamKind.LocalAudio.name else StreamKind.Local.name)
    extras.putString(FIRST, Uri.fromFile(java.io.File(video.path)).toString())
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

/**
 * This item with its address set, for handing to the service's own player: items sent by the
 * app's screens get it put back on the way (PlaybackService.Callback), these don't.
 */
fun MediaItem.withAddress(): MediaItem = buildUpon().setUri(requestMetadata.mediaUri).build()

/** Whether this item plays a download from the phone (see [mediaItemForDownload]). */
fun MediaItem.isDownload(): Boolean = requestMetadata.extras?.getString(KIND).let { it == StreamKind.Local.name || it == StreamKind.LocalAudio.name }

/**
 * The streams a MediaItem made by [mediaItemFor] asks for: its kind, one or two addresses, the
 * DASH manifest for each when there is one.
 */
internal data class StreamRequest(
    val kind: StreamKind,
    val first: String,
    val second: String?,
    val firstManifest: String?,
    val secondManifest: String?,
)

/** Reads back what [mediaItemFor] wrote, or null for an item that didn't come from it. */
internal fun MediaItem.streamRequest(): StreamRequest? {
    val extras = requestMetadata.extras ?: return null
    val kind = extras.getString(KIND)?.let { name -> StreamKind.entries.firstOrNull { it.name == name } } ?: return null
    val first = extras.getString(FIRST) ?: return null
    return StreamRequest(kind, first, extras.getString(SECOND), extras.getString(FIRST_MANIFEST), extras.getString(SECOND_MANIFEST))
}

/** What's playing, as the history and the mini player need it. */
data class NowPlaying(
    val url: String,
    val videoId: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val audioOnly: Boolean,
    val audioTrack: String?,
    val isLive: Boolean = false,
)

/** Reads what [mediaItemFor] stored about the video, or null for an item that didn't come from it. */
fun MediaItem.nowPlaying(): NowPlaying? {
    val extras = requestMetadata.extras ?: return null
    val videoId = extras.getString(VIDEO_ID) ?: return null
    return NowPlaying(
        url = mediaId,
        videoId = videoId,
        title = mediaMetadata.title?.toString().orEmpty(),
        channelName = mediaMetadata.artist?.toString().orEmpty(),
        channelUrl = extras.getString(CHANNEL_URL),
        thumbnailUrl = mediaMetadata.artworkUri?.toString(),
        durationSeconds = extras.getLong(DURATION, -1),
        audioOnly = extras.getString(KIND) == StreamKind.AudioOnly.name || extras.getString(KIND) == StreamKind.LocalAudio.name,
        audioTrack = extras.getString(AUDIO_TRACK),
        isLive = extras.getBoolean(LIVE),
    )
}
