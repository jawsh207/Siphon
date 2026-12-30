package app.tube.siphon.player

import androidx.compose.runtime.Composable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.isFinished
import app.tube.siphon.extract.SkipSegment
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.choosePlayback
import app.tube.siphon.extract.segmentAt
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Playback that's waited for data this long without moving is treated as stuck. */
private const val STALL_MS = 15_000L

/** After a reload, the same video isn't reloaded again for this long, so a real outage doesn't loop. */
private const val RELOAD_GAP_MS = 120_000L

/**
 * Looks after whatever [player] is playing, wherever the user is: on the video page, with the mini
 * player, in another app, or with Siphon swiped out of Recents. It belongs to [PlaybackService]
 * rather than to a screen, so it lasts exactly as long as playback can. Used from the main thread
 * only; [close] ends it.
 *
 * - **History:** saves where the video is every few seconds while it plays, and whenever it
 *   pauses or changes, so it resumes from there (unless history is turned off in Settings).
 * - **Stuck playback:** if it waits for data for [STALL_MS] while meant to be playing, or YouTube
 *   refuses a request (stream addresses expire after some hours), it fetches fresh addresses for
 *   the same video and carries on from the same point, with the same quality and audio choices.
 *   It does this at most once every two minutes per video; after that the error stands.
 * - **Playlists:** when a playlist is being played through (PlayQueue), its next video plays
 *   when one ends; opening any other video ends the queue.
 * - **Autoplay:** when a video ends and autoplay is on (Settings), the next one starts, wherever
 *   the user is ([VideoSkipper] chooses and starts it, for playlists too).
 * - **Sleep timer:** pauses at the time set, or stops at the end of the video instead of going
 *   on to the next one ([SiphonApplication.sleepTimer]).
 * - **SponsorBlock:** when a video starts, asks SponsorBlock for its marked parts (sponsors and
 *   whichever other kinds are chosen in Settings) and puts them in [SiphonApplication.skipSegments].
 *   If skipping is automatic, playback jumps past each one as it's reached, once per video (so
 *   going back to watch it isn't fought), and [SiphonApplication.skipped] says so, for the app's
 *   screens to offer Undo.
 */
class PlaybackCare(private val player: Player, private val app: SiphonApplication) {
    private val scope = MainScope()
    private val lastReload = HashMap<String, Long>()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (!isPlaying) save()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED && player.repeatMode == Player.REPEAT_MODE_OFF) playNext()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val id = mediaItem?.mediaId
            loadSegments()
            // The player was closed: a sleep timer was for what was playing, not for what's next.
            if (id == null) app.sleepTimer.value = null
            // Any video that isn't the queue's own ends the queue, and so does closing the player.
            val queue = app.queue.value
            if (queue != null && (id == null || !queue.isCurrent(id))) app.queue.value = null
        }

        override fun onPlayerError(error: PlaybackException) {
            val http = generateSequence(error as Throwable) { it.cause }
                .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
            if (http != null && http.responseCode in setOf(403, 404, 410)) reload()
        }
    }

    init {
        player.addListener(listener)
        scope.launch { watchSleepTimer() }
        scope.launch { skipSegments() }
        scope.launch { watchProgress() }
    }

    /** Stops looking after the player, keeping where the video had got to. Call before releasing it. */
    fun close() {
        if (player.isPlaying) save()
        player.removeListener(listener)
        scope.cancel()
    }

    private fun loadSegments() {
        val now = player.currentMediaItem?.nowPlaying()
        if (now == null) {
            app.skipSegments.value = null
            return
        }
        // The same video reloaded (a quality change, fresh addresses) keeps what it has.
        if (app.skipSegments.value?.first == now.videoId) return
        app.skipSegments.value = now.videoId to emptyList()
        val prefs = app.playerPrefs
        if (!prefs.sponsorBlock) return
        app.appScope.launch {
            val segments = app.sponsors.segments(now.videoId, prefs.sponsorCategories)
            if (app.skipSegments.value?.first == now.videoId) app.skipSegments.value = now.videoId to segments
        }
    }

    private fun save() {
        if (!app.playerPrefs.keepHistory) return
        val now = player.currentMediaItem?.nowPlaying() ?: return
        val position = player.currentPosition
        val duration = if (player.duration > 0) player.duration else now.durationSeconds * 1000
        val entry = WatchEntry(
            videoId = now.videoId,
            url = now.url,
            title = now.title,
            channelName = now.channelName,
            channelUrl = now.channelUrl,
            thumbnailUrl = now.thumbnailUrl,
            durationSeconds = if (duration > 0) duration / 1000 else now.durationSeconds,
            // A live stream has no place to come back to: it's joined as it is now.
            positionMs = if (now.isLive) 0 else position,
            // A Short (only their viewer repeats) isn't something to carry on with later.
            finished = isFinished(position, duration) || player.repeatMode == Player.REPEAT_MODE_ONE,
            lastWatchedAt = System.currentTimeMillis(),
        )
        app.appScope.launch { app.database.history().upsert(entry) }
    }

    private fun reload() {
        // A download plays from the phone; there's nothing to fetch again.
        if (player.currentMediaItem?.isDownload() == true) return
        val now = player.currentMediaItem?.nowPlaying() ?: return
        val time = System.currentTimeMillis()
        if (time - (lastReload[now.url] ?: 0) < RELOAD_GAP_MS) return
        lastReload[now.url] = time
        val position = player.currentPosition
        note(app, "Reloading ${now.url.substringAfter("v=")} at ${position / 1000} s")
        scope.launch {
            val details = try {
                // The kept page has the addresses that stopped working.
                app.source.forget(now.url)
                app.source.video(now.url)
            } catch (e: SourceException) {
                note(app, "Reloading failed: ${e.message}")
                return@launch
            }
            val plan = choosePlayback(details.streams, details.video.isLive, app.playerPrefs.maxHeight, now.audioOnly, now.audioTrack) ?: return@launch
            // Only if the same video is still the one loaded.
            if (player.currentMediaItem?.mediaId != now.url) return@launch
            player.setMediaItem(mediaItemFor(details, plan, now.audioTrack).withAddress(), if (now.isLive) C.TIME_UNSET else position)
            // Not play(): one that was paused stays paused.
            player.prepare()
        }
    }

    /** The sleep timer: pauses when its time comes. */
    private suspend fun watchSleepTimer() {
        while (true) {
            delay(1_000)
            if (sleepDue(app.sleepTimer.value, System.currentTimeMillis())) {
                app.sleepTimer.value = null
                player.pause()
            }
        }
    }

    /** Jumps past marked parts, checked four times a second so little of one plays first. */
    private suspend fun skipSegments() {
        var video: String? = null
        val skipped = HashSet<SkipSegment>()
        while (true) {
            delay(250)
            val (id, segments) = app.skipSegments.value ?: continue
            if (id != video) {
                video = id
                skipped.clear()
            }
            if (segments.isEmpty() || !player.isPlaying || !app.playerPrefs.sponsorAutoSkip) continue
            val segment = segmentAt(segments, player.currentPosition) ?: continue
            if (!skipped.add(segment)) continue
            player.seekTo(segment.endMs)
            app.skipped.tryEmit(id to segment)
        }
    }

    /** Saves the position every few seconds, and reloads playback that's stuck. */
    private suspend fun watchProgress() {
        var bufferingSince = 0L
        var tick = 0
        while (true) {
            delay(1_000)
            val stuck = player.playWhenReady && player.playbackState == Player.STATE_BUFFERING
            if (!stuck) {
                bufferingSince = 0
            } else if (bufferingSince == 0L) {
                bufferingSince = System.currentTimeMillis()
            } else if (System.currentTimeMillis() - bufferingSince > STALL_MS) {
                bufferingSince = 0
                note(app, "Stuck loading for ${STALL_MS / 1000} s")
                reload()
            }
            if (player.isPlaying && ++tick % 5 == 0) save()
        }
    }

    private fun playNext() {
        val now = player.currentMediaItem?.nowPlaying() ?: return
        // A sleep timer set for the end of this video stops here.
        if (app.sleepTimer.value == SleepTimer.EndOfVideo) {
            app.sleepTimer.value = null
            return
        }
        // A playlist being played through comes first; at its end, autoplay may carry on.
        val queue = app.queue.value?.takeIf { it.isCurrent(now.url) }
        val queued = queue?.next
        if (queue != null && queued == null) app.queue.value = null
        if (queued == null && !app.playerPrefs.autoplay) return
        app.skipper.next(player, onlyIfEnded = true)
    }
}

/**
 * Switches the video track off while the app isn't on screen (and not in picture-in-picture), so
 * only sound is fetched and played, as NewPipe does; without a screen to draw on, the picture
 * would only cost data and battery, and could hold playback up. It's switched back on when the app
 * returns.
 */
@Composable
fun PictureOnlyOnScreen(player: Player?) {
    if (player == null) return
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, false).build()
    }
}
