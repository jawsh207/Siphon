package app.tube.siphon

import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import app.tube.siphon.ui.SiphonApp
import kotlinx.coroutines.flow.MutableStateFlow
import app.tube.siphon.ui.theme.SiphonTheme

/** Whether the app is showing as a picture-in-picture window, so the video page shows only the video. */
val LocalInPictureInPicture = compositionLocalOf { false }

/**
 * Links handed to the app to open (a YouTube link tapped elsewhere, something shared to Siphon,
 * or a new-upload notification) or an icon shortcut's action ([Shortcut]), one at a time;
 * [SiphonApp] opens each and clears it.
 */
val LocalIncomingLink = compositionLocalOf<MutableStateFlow<String?>> { MutableStateFlow(null) }

/**
 * The app's only screen holder; everything inside it is drawn by [SiphonApp]. It also tracks
 * picture-in-picture: while in it, screens show only the video; and when the little window is
 * closed (rather than expanded back), [onPictureInPictureClosed] runs, which stops the video.
 * Links it's opened with (or sent while open) go to [LocalIncomingLink].
 */
class MainActivity : ComponentActivity() {
    private var inPictureInPicture by mutableStateOf(false)
    private val pictureInPictureWatch = PictureInPictureWatch()
    private val incoming = MutableStateFlow<String?>(null)

    /** Set by [SiphonApp]: what to do when the picture-in-picture window is closed. */
    var onPictureInPictureClosed: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Not again after a rotation or the like, which recreates the activity with the same intent.
        // Nor when it's reopened from Recents, which hands over the link it was first opened with.
        val fromRecents = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !fromRecents) take(intent)
        // Recreated as a picture-in-picture window (the phone went dark, say): Android reports
        // changes, not that it already is one.
        if (isInPictureInPictureMode) {
            inPictureInPicture = true
            pictureInPictureWatch.changed(inPictureInPicture = true, onScreen = true)
        }
        setContent {
            CompositionLocalProvider(LocalInPictureInPicture provides inPictureInPicture, LocalIncomingLink provides incoming) {
                SiphonTheme {
                    SiphonApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        take(intent)
    }

    /** The link [intent] carries, if any: a tapped link's address, or shared text; or the icon shortcut ([Shortcut]) it came from. */
    private fun take(intent: Intent?) {
        val link = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            else -> Shortcut.of(intent?.action)?.action
        }
        if (!link.isNullOrBlank()) incoming.value = link
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPictureInPicture = isInPictureInPictureMode
        val onScreen = lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        if (pictureInPictureWatch.changed(isInPictureInPictureMode, onScreen)) onPictureInPictureClosed?.invoke()
    }

    override fun onResume() {
        super.onResume()
        pictureInPictureWatch.resumed()
    }

    override fun onStop() {
        super.onStop()
        if (pictureInPictureWatch.stopped()) onPictureInPictureClosed?.invoke()
    }
}
