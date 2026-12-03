package app.tube.siphon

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
import app.tube.siphon.ui.SiphonApp
import app.tube.siphon.ui.theme.SiphonTheme

/** Whether the app is showing as a picture-in-picture window, so the video page shows only the video. */
val LocalInPictureInPicture = compositionLocalOf { false }

/**
 * The app's only screen holder; everything inside it is drawn by [SiphonApp]. It also tracks
 * picture-in-picture: while in it, screens show only the video; and when the little window is
 * closed (rather than expanded back), [onPictureInPictureClosed] runs, which pauses the video.
 */
class MainActivity : ComponentActivity() {
    private var inPictureInPicture by mutableStateOf(false)
    private var leftPictureInPicture = false

    /** Set by the video page: what to do when the picture-in-picture window is closed. */
    var onPictureInPictureClosed: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalInPictureInPicture provides inPictureInPicture) {
                SiphonTheme {
                    SiphonApp()
                }
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        if (!isInPictureInPictureMode && inPictureInPicture) leftPictureInPicture = true
        inPictureInPicture = isInPictureInPictureMode
    }

    // Expanding the window back to full screen resumes the activity; closing it stops it instead.
    override fun onResume() {
        super.onResume()
        leftPictureInPicture = false
    }

    override fun onStop() {
        super.onStop()
        if (leftPictureInPicture) onPictureInPictureClosed?.invoke()
        leftPictureInPicture = false
    }
}
