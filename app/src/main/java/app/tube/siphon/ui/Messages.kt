package app.tube.siphon.ui

import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * Shows short messages at the bottom of whichever screen is open, optionally with one action
 * such as Undo. A new message replaces one still showing, so they never queue up.
 */
class Messenger(private val host: SnackbarHostState, private val scope: CoroutineScope) {
    /** Shows [text]; if [actionLabel] is given and tapped, runs [action]. */
    fun show(text: String, actionLabel: String? = null, action: (() -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val result = host.showSnackbar(text, actionLabel, duration = SnackbarDuration.Short)
            if (result == SnackbarResult.ActionPerformed) action?.invoke()
        }
    }
}

/** The app's [Messenger], provided by the app's frame to every screen. */
val LocalMessenger = staticCompositionLocalOf<Messenger> { error("No Messenger provided") }
