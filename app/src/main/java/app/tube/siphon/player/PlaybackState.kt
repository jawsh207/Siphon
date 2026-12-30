package app.tube.siphon.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import kotlinx.coroutines.delay

/**
 * The play button: pauses what's playing, and otherwise plays it. A video that ended starts again
 * (a live one, from now), and one that stopped on an error is loaded again, which plain play()
 * does for neither.
 */
fun Player.playOrPause() {
    if (isUnderWay()) return pause()
    if (playbackState == Player.STATE_ENDED) seekToDefaultPosition()
    if (playbackState == Player.STATE_IDLE) prepare()
    play()
}

/** Playing was asked for, and there's something still to play. */
private fun Player.isUnderWay() = playWhenReady && (playbackState == Player.STATE_READY || playbackState == Player.STATE_BUFFERING)

/** The player's state as screens show it, kept up to date by [rememberPlaybackState]. */
@Stable
class PlaybackState {
    /** Sound is coming out. */
    var isPlaying by mutableStateOf(false)
        internal set

    /** Playing was asked for (it may still be waiting for data), and it hasn't ended or failed since. */
    var playWhenReady by mutableStateOf(false)
        internal set

    /** Waiting for data. */
    var isBuffering by mutableStateOf(false)
        internal set

    /** Playing, or about to once there's data: when the screen should stay on for it. */
    val isActive: Boolean get() = isPlaying || (playWhenReady && isBuffering)

    /** Where playback is, in milliseconds. */
    var positionMs by mutableLongStateOf(0)
        internal set

    /** How long the video is (0 until known). */
    var durationMs by mutableLongStateOf(0)
        internal set

    /** How far ahead is loaded, in milliseconds. */
    var bufferedMs by mutableLongStateOf(0)
        internal set

    /** Playback speed (1 is normal). */
    var speed by mutableFloatStateOf(1f)
        internal set

    /** What's loaded, or null when nothing is. */
    var item: MediaItem? by mutableStateOf(null)
        internal set

    /** The tracks of what's loaded (for listing captions), and which are playing. */
    var tracks: Tracks by mutableStateOf(Tracks.EMPTY)
        internal set
}

/**
 * Follows [player]: its events update the state at once, and the position is read twice a second
 * so seek bars move smoothly.
 */
@Composable
fun rememberPlaybackState(player: Player?): PlaybackState {
    val state = remember { PlaybackState() }
    fun read(p: Player) {
        state.isPlaying = p.isPlaying
        state.playWhenReady = p.isUnderWay()
        state.isBuffering = p.playbackState == Player.STATE_BUFFERING
        state.positionMs = p.currentPosition.coerceAtLeast(0)
        state.durationMs = p.duration.coerceAtLeast(0)
        state.bufferedMs = p.bufferedPosition.coerceAtLeast(0)
        state.speed = p.playbackParameters.speed
        state.item = p.currentMediaItem
        state.tracks = p.currentTracks
    }
    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) = read(player)
        }
        p.addListener(listener)
        read(p)
        onDispose { p.removeListener(listener) }
    }
    LaunchedEffect(player) {
        val p = player ?: return@LaunchedEffect
        while (true) {
            read(p)
            delay(500)
        }
    }
    return state
}
