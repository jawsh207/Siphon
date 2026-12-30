package app.tube.siphon.ui.video

import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.runtime.DisposableEffect
import app.tube.siphon.ui.LocalMiniPlayerSpot
import app.tube.siphon.ui.LocalOnTop
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import app.tube.siphon.player.NowPlaying
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.tube.siphon.R
import app.tube.siphon.player.PlaybackState
import app.tube.siphon.player.playOrPause
import app.tube.siphon.player.nowPlaying

/**
 * The video that's playing, shrunk to a bar so the rest of the app can be used: the moving
 * picture, title and channel, play/pause (a spinner while waiting for data) and close, with a
 * thin progress line. Tapping it opens the video's page again ([onOpen]); so does dragging it up,
 * the page following the finger out of the mini player ([MiniPlayerPull]). Close stops playback. It springs
 * up from the bottom when something starts and drops away when playback is closed, still showing
 * the last video on the way out.
 */
@Composable
fun MiniPlayer(player: Player?, state: PlaybackState, onOpen: (String) -> Unit, pull: MiniPlayerPull, modifier: Modifier = Modifier) {
    val current = state.item?.nowPlaying()?.takeIf { player != null }
    var last by remember { mutableStateOf(current) }
    if (current != null) last = current
    AnimatedVisibility(
        visible = current != null,
        enter = slideInVertically(spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)) { it } +
            expandVertically(spring(stiffness = Spring.StiffnessMediumLow), expandFrom = Alignment.Top) + fadeIn(),
        exit = slideOutVertically(spring(stiffness = Spring.StiffnessMedium)) { it } +
            shrinkVertically(spring(stiffness = Spring.StiffnessMedium)) + fadeOut(),
        modifier = modifier,
    ) {
        val now = last ?: return@AnimatedVisibility
        if (player != null) MiniPlayerBar(player, state, now, onOpen, pull)
    }
}

/** What dragging the mini player up does, step by step; the app frame moves the page (ScreenPull). */
interface MiniPlayerPull {
    /** A drag up began: the page of the video at [url] opens in the mini player's place. */
    fun start(url: String)

    /** The finger moved [amount] pixels (negative upwards). */
    fun drag(amount: Float)

    /** The finger let go at [velocity] pixels a second, having to be [far] pixels up to open the page. */
    fun release(far: Float, velocity: Float)

    /** The drag was cut off with the mini player going away: the page opens. */
    fun interrupted()
}

/**
 * Dragging up from here pulls the page of the video at [url] open. The finger's movements keep
 * coming here after the page opens over the mini player, since this is where it went down.
 */
@Composable
private fun Modifier.pullUp(url: String, pull: MiniPlayerPull): Modifier {
    // Read when needed, so a new video starting mid-drag doesn't restart the gesture.
    val currentUrl by rememberUpdatedState(url)
    val currentPull by rememberUpdatedState(pull)
    return pointerInput(Unit) {
        val far = 96.dp.toPx()
        val tracker = VelocityTracker()
        var pulling = false
        val letGo = { velocity: Float ->
            if (pulling) {
                pulling = false
                currentPull.release(far, velocity)
            }
        }
        try {
            detectVerticalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragEnd = { letGo(tracker.calculateVelocity().y) },
                onDragCancel = { letGo(0f) },
                onVerticalDrag = { change, amount ->
                    change.consume()
                    tracker.addPointerInputChange(change)
                    // Downwards does nothing until the page has been pulled up some.
                    if (!pulling && amount < 0) {
                        pulling = true
                        currentPull.start(currentUrl)
                    }
                    if (pulling) currentPull.drag(amount)
                },
            )
        } finally {
            if (pulling) currentPull.interrupted()
        }
    }
}

/** The bar itself, for [now]. */
@Composable
private fun MiniPlayerBar(player: Player, state: PlaybackState, now: NowPlaying, onOpen: (String) -> Unit, pull: MiniPlayerPull) {
    Surface(
        onClick = { onOpen(now.url) },
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.pullUp(now.url, pull).fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
    ) {
        Column {
            Row(Modifier.height(64.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                // Under a video's page (shown while it's dragged down) the picture belongs to the
                // page: a player draws on one surface at a time.
                // Where the picture is, for a video's page to shrink into.
                val spot = LocalMiniPlayerSpot.current
                val me = remember { Any() }
                DisposableEffect(spot) { onDispose { spot?.clear(me) } }
                val picture = Modifier.onGloballyPositioned { spot?.report(me, it.boundsInRoot()) }
                if (now.audioOnly || !LocalOnTop.current) {
                    app.tube.siphon.ui.components.Thumbnail(now.thumbnailUrl, picture.height(48.dp).aspectRatio(16f / 9f))
                } else {
                    VideoSurface(player, state.isActive, picture.height(48.dp).aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)))
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(now.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        now.channelName,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (state.isBuffering && state.playWhenReady) {
                    LoadingIndicator(Modifier.size(48.dp))
                } else {
                    IconButton(onClick = { player.playOrPause() }, shapes = IconButtonDefaults.shapes()) {
                        Crossfade(state.playWhenReady, label = "playPause") { playing ->
                            Icon(
                                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                stringResource(if (playing) R.string.pause else R.string.play),
                            )
                        }
                    }
                }
                IconButton(onClick = {
                    player.stop()
                    player.clearMediaItems()
                }) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.close))
                }
            }
            if (state.durationMs > 0) {
                LinearProgressIndicator(
                    progress = { (state.positionMs.toFloat() / state.durationMs).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    drawStopIndicator = {},
                    gapSize = 0.dp,
                )
            }
        }
    }
}
