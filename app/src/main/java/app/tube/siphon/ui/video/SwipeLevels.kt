package app.tube.siphon.ui.video

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.media.AudioManager
import android.provider.Settings
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.BrightnessHigh
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** What a vertical swipe on the full-screen video changes, by where it starts. */
enum class SwipeZone {
    /** The left third: screen brightness. */
    Brightness,

    /** The right third: volume. */
    Volume,

    /** The middle: swiping down leaves full screen, as before. */
    Middle,
}

/** Which [SwipeZone] a swipe starting [x] pixels across a video [width] pixels wide is in. */
fun swipeZone(x: Float, width: Float): SwipeZone = when {
    x < width / 3 -> SwipeZone.Brightness
    x > width * 2 / 3 -> SwipeZone.Volume
    else -> SwipeZone.Middle
}

/**
 * A level (0 to 1) after a swipe of [dragPx] pixels (negative is up) from [start]: up raises it,
 * down lowers it, and swiping across most of the screen's height ([heightPx]) goes from one end
 * to the other.
 */
fun levelAfterDrag(start: Float, dragPx: Float, heightPx: Float): Float =
    (start - dragPx / (heightPx * 0.8f)).coerceIn(0f, 1f)

/**
 * Brightness and volume as swiped on the full-screen video, as in most video players: the left
 * side changes the brightness of this app's window only (the phone's own setting isn't touched,
 * and it goes back when full screen ends, see [reset]), the right side the media volume. While a
 * swipe goes on, [showing] says which, and [level] how much, for [SwipeLevelBadge].
 */
@Stable
class SwipeLevels(private val context: Context) {
    private val activity: Activity? = generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
    private val audio = context.getSystemService(AudioManager::class.java)

    /** What's being changed right now, or null. */
    var showing by mutableStateOf<SwipeZone?>(null)
        private set

    /** The level being set, 0 to 1. */
    var level by mutableFloatStateOf(0f)
        private set

    private var startLevel = 0f
    private var dragged = 0f

    /** A swipe begins in [zone] (brightness or volume). */
    fun start(zone: SwipeZone) {
        showing = zone
        dragged = 0f
        startLevel = when (zone) {
            SwipeZone.Brightness -> currentBrightness()
            SwipeZone.Volume -> audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            SwipeZone.Middle -> 0f
        }
        level = startLevel
    }

    /** The swipe moves by [amount] pixels on a screen [heightPx] tall. */
    fun drag(amount: Float, heightPx: Float) {
        val zone = showing ?: return
        dragged += amount
        level = levelAfterDrag(startLevel, dragged, heightPx)
        when (zone) {
            SwipeZone.Brightness -> setBrightness(level)
            SwipeZone.Volume -> {
                val max = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                audio.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(level * max), 0)
            }
            SwipeZone.Middle -> {}
        }
    }

    /** The swipe ends. */
    fun end() {
        showing = null
    }

    /** Hands brightness back to the phone's own setting. */
    fun reset() {
        val window = activity?.window ?: return
        window.attributes = window.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
    }

    /**
     * This window's brightness if set here; otherwise the level last swiped to this run (so only
     * the very first swipe has to guess); otherwise roughly the phone's. The phone's setting
     * isn't on the same scale as a window's brightness on every phone, so that guess can be off.
     */
    private fun currentBrightness(): Float {
        val own = activity?.window?.attributes?.screenBrightness ?: -1f
        if (own >= 0f) return own
        lastBrightness?.let { return it }
        return runCatching { Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f }.getOrDefault(0.5f)
    }

    private fun setBrightness(value: Float) {
        lastBrightness = value
        val window = activity?.window ?: return
        // Never fully black: 1% is the lowest.
        window.attributes = window.attributes.apply { screenBrightness = value.coerceAtLeast(0.01f) }
    }

    private companion object {
        /** The brightness last swiped to while the app runs. */
        var lastBrightness: Float? = null
    }
}

/** A small badge (placed at the top middle of the video) while brightness or volume is being swiped. */
@Composable
fun SwipeLevelBadge(levels: SwipeLevels, modifier: Modifier = Modifier) {
    val zone = levels.showing
    AnimatedVisibility(zone != null && zone != SwipeZone.Middle, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        Surface(shape = RoundedCornerShape(24.dp), color = Color.Black.copy(alpha = 0.6f), contentColor = Color.White) {
            Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val icon = when {
                    zone == SwipeZone.Brightness && levels.level < 0.5f -> Icons.Rounded.BrightnessLow
                    zone == SwipeZone.Brightness -> Icons.Rounded.BrightnessHigh
                    levels.level == 0f -> Icons.AutoMirrored.Rounded.VolumeOff
                    else -> Icons.AutoMirrored.Rounded.VolumeUp
                }
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp))
                LinearProgressIndicator(
                    progress = { levels.level },
                    color = Color.White,
                    trackColor = Color.White.copy(alpha = 0.3f),
                    modifier = Modifier.width(120.dp),
                )
            }
        }
    }
}
