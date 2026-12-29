package app.tube.siphon.player

import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.Video
import app.tube.siphon.extract.choosePlayback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Moves playback to the next or previous video: for autoplay when one ends ([PlaybackCare]), and
 * for the buttons in the notification and on headphones ([SkippingPlayer]), which work with the
 * app closed too.
 *
 * Next is the playlist's next video while one is being played through ([PlayQueue]), otherwise
 * the first suitable one in the video's Up next ([upNext]) that isn't hidden (NotInterested). Previous is the playlist's previous
 * video, otherwise the one played before this ([PlayTrail]). The current video carries on until
 * the other is ready, and the new one starts paused if playback was paused. An open video page
 * follows along ([SiphonApplication.autoplayed]). Used from the main thread only.
 */
class VideoSkipper(private val app: SiphonApplication) {
    private var trail = PlayTrail()
    private var job: Job? = null
    private var leaving: String? = null

    /**
     * Goes on to the next video in [player]; false if nothing Siphon started is loaded. With
     * [onlyIfEnded] (autoplay), it stays if the video has been started again in the meantime.
     */
    fun next(player: Player, onlyIfEnded: Boolean = false): Boolean {
        val now = player.currentMediaItem?.nowPlaying() ?: return false
        val queued = app.queue.value?.takeIf { it.isCurrent(now.url) }?.next?.url
        move(player, now, forward = true, onlyIfEnded = onlyIfEnded) {
            queued ?: run {
                val hidden = app.notInterested.current()
                val related = (app.relatedCache[now.url] ?: app.source.video(now.url).related).filterNot { it is Video && hidden.hides(it) }
                upNext(related, now.url, trail)?.url
            }
        }
        return true
    }

    /** Goes back to the video before in [player]; false if there isn't one. */
    fun previous(player: Player): Boolean {
        val now = player.currentMediaItem?.nowPlaying() ?: return false
        val url = app.queue.value?.takeIf { it.isCurrent(now.url) }?.previous?.url ?: trail.previousOf(now.url) ?: return false
        move(player, now, forward = false) { url }
        return true
    }

    /** Plays the video [find] gives in place of [now], keeping to sound only if that's how it was. */
    private fun move(player: Player, now: NowPlaying, forward: Boolean, onlyIfEnded: Boolean = false, find: suspend () -> String?) {
        // Pressed again while the next one is being fetched: it's on its way.
        if (job?.isActive == true && leaving == now.url) return
        job?.cancel()
        leaving = now.url
        job = app.appScope.launch(Dispatchers.Main) {
            val details = try {
                app.source.video(find() ?: return@launch)
            } catch (e: SourceException) {
                note(app, "Skipping from ${now.videoId} failed: ${e.message}")
                return@launch
            }
            val url = details.video.url
            app.relatedCache[url] = details.related
            val plan = choosePlayback(details.streams, details.video.isLive, app.playerPrefs.maxHeight, now.audioOnly) ?: return@launch
            // Only if nothing else has been started since.
            if (player.currentMediaItem?.mediaId != now.url) return@launch
            if (onlyIfEnded && player.playbackState != Player.STATE_ENDED) return@launch
            // Before the video changes, since a video that isn't the queue's current one ends it.
            app.queue.value?.takeIf { it.isCurrent(now.url) }?.let { queue ->
                val moved = if (forward) queue.advanced() else queue.wentBack()
                if (moved.isCurrent(url)) app.queue.value = moved
            }
            trail = when {
                forward -> trail.moved(now.url, url)
                trail.previousOf(now.url)?.let { sameVideo(it, url) } == true -> trail.back()
                else -> PlayTrail()
            }
            // The address is set here because the service's own player doesn't get it put back
            // the way items sent by the app's screens do (PlaybackService.Callback).
            val item: MediaItem = mediaItemFor(details, plan)
            player.setMediaItem(item.buildUpon().setUri(item.requestMetadata.mediaUri).build())
            player.prepare()
            // A page that hasn't caught up with an earlier move (the app was out of sight) goes
            // straight to this one.
            val behind = app.autoplayed.value?.takeIf { it.second == now.url }?.first
            app.autoplayed.value = (behind ?: now.url) to url
        }
    }
}
