package app.tube.siphon.player

import androidx.media3.datasource.DefaultDataSource
import android.app.PendingIntent
import android.content.Intent
import app.tube.siphon.data.describeError
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import android.net.Uri
import android.util.Log
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.tube.siphon.MainActivity
import app.tube.siphon.SiphonApplication
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.runBlocking

/**
 * Plays videos, on screen or in the background. Running as a media session service is what lets
 * playback carry on with the screen off or the app in the background, with controls in the
 * notification, on the lock screen and on headphones and watches; Android shows the
 * notification by itself while something plays, with Previous, play/pause and Next
 * ([SkippingPlayer]). [PlaybackCare] looks after it meanwhile (history, autoplay, the sleep timer
 * and so on). The app's screens control it through a
 * MediaController (see rememberPlayer).
 *
 * Video requests go through the app's own OkHttp client, so they get the shaping YouTube's video
 * servers expect (StreamRequests), and a refused address is swapped for a fresh one
 * (FreshAddresses). Audio pauses when headphones are unplugged and for calls.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null
    private var care: PlaybackCare? = null

    override fun onCreate() {
        super.onCreate()
        val app = application as SiphonApplication
        // When YouTube turns an address down part way through, a fresh one is swapped in.
        val fresh = FreshAddresses(
            lookUp = { videoUrl ->
                app.source.forget(videoUrl)
                val streams = runBlocking { app.source.video(videoUrl) }.streams
                (streams.muxed + streams.videoOnly + streams.audio).map { it.url }
            },
            note = { note(app, it) },
        )
        // Refused stream requests are written to the playback log, to see why a video stopped.
        val client = app.httpClient.newBuilder().addInterceptor(fresh).addNetworkInterceptor { chain ->
            val response = chain.proceed(chain.request())
            if (response.code >= 400) {
                val url = chain.request().url
                note(app, "Stream request refused with ${response.code} (itag ${url.queryParameter("itag")}, client ${url.queryParameter("c")}, ${chain.request().header("Range") ?: "whole file"})")
            }
            response
        }.build()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(StreamSourceFactory(DefaultDataSource.Factory(this, OkHttpDataSource.Factory(client)), fresh::remember))
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        // Tapping the notification brings the app back where it was.
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val id = mediaItem?.mediaId ?: return
                val request = mediaItem.requestMetadata.extras
                note(app, "Playing ${id.substringAfter("v=")} (${request?.getString("siphon.kind") ?: "?"}, itags ${listOfNotNull(request?.getString("siphon.first"), request?.getString("siphon.second")).joinToString("+") { Uri.parse(it).getQueryParameter("itag") ?: "file" }})")
            }

            override fun onPlayerError(error: PlaybackException) {
                note(app, "Error on ${player.currentMediaItem?.mediaId?.substringAfter("v=")}: ${error.errorCodeName}: ${describeError(error.cause ?: error)}")
            }
        })
        care = PlaybackCare(player, app)
        session = MediaSession.Builder(this, SkippingPlayer(player, app.skipper))
            .setSessionActivity(open)
            .setCallback(Callback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    /** Swiping the app away from recents stops playback, unless it's playing in the background on purpose. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = session?.player
        // A video that ended or failed still counts as meant to be playing, so that's asked too.
        val going = player != null && player.playWhenReady && player.mediaItemCount > 0 &&
            (player.playbackState == Player.STATE_READY || player.playbackState == Player.STATE_BUFFERING)
        if (!going) stopSelf()
    }

    override fun onDestroy() {
        care?.close()
        care = null
        session?.run {
            player.release()
            release()
        }
        session = null
        super.onDestroy()
    }

    /**
     * Accepts the app's MediaItems. Media3 strips the address from items a controller sends, for
     * safety, so it's put back from the request metadata the app filled in (see [mediaItemFor]).
     */
    private class Callback : MediaSession.Callback {
        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: MutableList<MediaItem>,
        ): ListenableFuture<MutableList<MediaItem>> = Futures.immediateFuture(
            mediaItems.map { item ->
                item.buildUpon().setUri(item.requestMetadata.mediaUri ?: android.net.Uri.parse(item.mediaId)).build()
            }.toMutableList(),
        )
    }
}

/** Writes [text] to the playback log (Settings → Playback log) and Android's log. */
internal fun note(app: SiphonApplication, text: String) {
    Log.i("SiphonPlayer", text)
    app.playbackLog.add(text)
}
