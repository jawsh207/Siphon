package app.tube.siphon.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Where the mini player's picture is on screen (in the app's coordinates), reported by the mini
 * player drawn under a video's page, so the page can shrink into exactly that spot. Null when
 * there's no mini player.
 */
@Stable
class MiniPlayerSpot {
    /** The picture's bounds, or null. */
    var bounds by mutableStateOf<Rect?>(null)
}

/** The [MiniPlayerSpot] the mini player reports to. */
val LocalMiniPlayerSpot = staticCompositionLocalOf<MiniPlayerSpot?> { null }

/**
 * A video's page being dragged down by its picture, to show the screen it was opened from
 * underneath and shrink into the mini player. The page drags it ([drag], [release], [collapse]);
 * the app frame moves and shrinks the whole page by [offset] and keeps the screen below it drawn.
 */
@Stable
class ScreenPull(private val scope: CoroutineScope) {
    /** How far down the page is, in pixels. */
    val offset = Animatable(0f)

    /**
     * How far the page travels to close, set by the frame: down to the mini player's picture, or
     * off the screen when there's no mini player.
     */
    var height = 0f

    /** True while a let-go page finishes leaving, so the frame closes it without another animation. */
    var closing by mutableStateOf(false)
        private set

    /** Moves the page by [amount] pixels (only below where it started). */
    fun drag(amount: Float) {
        scope.launch { offset.snapTo((offset.value + amount).coerceAtLeast(0f)) }
    }

    /**
     * Lets go: past [far] pixels the page carries on down and [onClose] closes it; otherwise it
     * springs back up.
     */
    fun release(far: Float, onClose: () -> Unit) {
        if (offset.value > far) {
            collapse(onClose)
        } else {
            scope.launch { offset.animateTo(0f, spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMedium)) }
        }
    }

    /** Shrinks the page the rest of the way into the mini player, then [onClose] closes it. */
    fun collapse(onClose: () -> Unit) {
        if (closing) return
        scope.launch {
            closing = true
            offset.animateTo(height, spring(stiffness = Spring.StiffnessMediumLow))
            onClose()
            // Wait for the closed page to leave before the next one starts at the top.
            delay(250)
            offset.snapTo(0f)
            closing = false
        }
    }
}

/** The [ScreenPull] for the video page on top, or null where a page can't be dragged away. */
val LocalScreenPull = staticCompositionLocalOf<ScreenPull?> { null }

/**
 * Whether the screen reading it is the one on top. A screen left drawn under a video's page (to
 * show while that page is dragged down) is not, and keeps its Back handling switched off so Back
 * goes to the page.
 */
val LocalOnTop = staticCompositionLocalOf { true }
