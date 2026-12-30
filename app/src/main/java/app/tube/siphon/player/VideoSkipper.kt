package app.tube.siphon.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.resumePositionMs
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.Video
import app.tube.siphon.extract.choosePlayback
import app.tube.siphon.extract.videoIdOf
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
 * video, otherwise the one played before this ([PlayTrail]). A playlist's videos that can't be
 * watched (deleted, private) are passed over, and downloaded ones play from the phone. The current video carries on until
 * the other is ready; the new one starts where it was left, and paused if playback was paused. An open video page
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
        val queued = app.queue.value?.takeIf { it.isCurrent(now.url) }?.others(forward = true).orEmpty().map { it.url }
        move(player, now, forward = true, onlyIfEnded = onlyIfEnded) {
            queued.ifEmpty {
                val hidden = app.notInterested.current()
                val related = (app.relatedCache[now.url] ?: app.source.video(now.url).related).filterNot { it is Video && hidden.hides(it) }
                listOfNotNull(upNext(related, now.url, trail)?.url)
            }
        }
        return true
    }

    /** Goes back to the video before in [player]; false if there isn't one. */
    fun previous(player: Player): Boolean {
        val now = player.currentMediaItem?.nowPlaying() ?: return false
        val urls = app.queue.value?.takeIf { it.isCurrent(now.url) }?.others(forward = false).orEmpty().map { it.url }
            .ifEmpty { listOfNotNull(trail.previousOf(now.url)) }
        if (urls.isEmpty()) return false
        move(player, now, forward = false) { urls }
        return true
    }

    /** Plays the first of the videos [find] gives that can be watched in place of [now], keeping to sound only if that's how it was. */
    private fun move(player: Player, now: NowPlaying, forward: Boolean, onlyIfEnded: Boolean = false, find: suspend () -> List<String>) {
        // Pressed again while the next one is being fetched: it's on its way.
        if (job?.isActive == true && leaving == now.url) return
        job?.cancel()
        leaving = now.url
        job = app.appScope.launch(Dispatchers.Main) {
            val item = try {
                find().firstNotNullOfOrNull { load(it, now.audioOnly) }
            } catch (e: SourceException) {
                note(app, "Skipping from ${now.videoId} failed: ${e.message}")
                null
            }
            if (item == null) {
                // Autoplay finding nothing isn't worth a message if the video has been left since.
                if (player.currentMediaItem?.mediaId == now.url) app.skipFailed.tryEmit(forward)
                return@launch
            }
            val next = item.nowPlaying()
            val start = if (next == null || next.isLive) C.TIME_UNSET else resumePositionMs(app.database.history().get(next.videoId))
            val url = item.mediaId
            // Only if nothing else has been started since.
            if (player.currentMediaItem?.mediaId != now.url) return@launch
            if (onlyIfEnded && player.playbackState != Player.STATE_ENDED) return@launch
            // Before the video changes, since a video that isn't the queue's current one ends it.
            app.queue.value?.takeIf { it.isCurrent(now.url) }?.let { queue ->
                queue.movedTo(url, forward)?.let { app.queue.value = it }
            }
            trail = when {
                forward -> trail.moved(now.url, url)
                trail.previousOf(now.url)?.let { sameVideo(it, url) } == true -> trail.back()
                else -> PlayTrail()
            }
            player.setMediaItem(item.withAddress(), start)
            player.prepare()
            // A page that hasn't caught up with an earlier move (the app was out of sight) goes
            // straight to this one.
            val behind = app.autoplayed.value?.takeIf { it.second == now.url }?.first
            app.autoplayed.value = (behind ?: now.url) to url
        }
    }

    /**
     * The video at [url], ready to play: from the phone if it's downloaded, otherwise from YouTube.
     * A download of the sound alone is used when that's what's wanted ([audioOnly]) or YouTube
     * can't be asked. Null if the video can't be watched.
     */
    private suspend fun load(url: String, audioOnly: Boolean): MediaItem? {
        val saved = videoIdOf(url)?.let(app.downloads::find)
        if (saved != null && (!saved.audioOnly || audioOnly)) return mediaItemForDownload(saved, audioOnly)
        val details = try {
            app.source.video(url)
        } catch (e: SourceException) {
            if (saved != null) return mediaItemForDownload(saved)
            if (e !is SourceException.Unavailable) throw e
            note(app, "Passed over ${videoIdOf(url)}: ${e.message}")
            return null
        }
        app.relatedCache[details.video.url] = details.related
        return choosePlayback(details.streams, details.video.isLive, app.playerPrefs.maxHeight, audioOnly)?.let { mediaItemFor(details, it) }
    }
}
