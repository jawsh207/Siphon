package app.tube.siphon.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.tube.siphon.R
import app.tube.siphon.extract.SourceException

/**
 * What went wrong loading something from YouTube, in words, with a Try again button. Each kind of
 * failure has its own explanation, since the fixes differ: wait for a connection, wait for
 * YouTube to stop blocking, nothing (the video can't be watched), or update the app.
 */
@Composable
fun ErrorState(error: SourceException, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    val (icon, title, body) = when (error) {
        is SourceException.Offline -> Triple(Icons.Rounded.CloudOff, stringResource(R.string.error_offline_title), stringResource(R.string.error_offline_body))
        is SourceException.Blocked -> Triple(Icons.Rounded.Block, stringResource(R.string.error_blocked_title), stringResource(R.string.error_blocked_body))
        is SourceException.Unavailable -> Triple(Icons.Rounded.VisibilityOff, stringResource(R.string.error_unavailable_title), error.reason)
        is SourceException.Broken -> Triple(Icons.Rounded.BrokenImage, stringResource(R.string.error_broken_title), stringResource(R.string.error_broken_body))
    }
    EmptyState(icon, title, body, modifier, action = { Button(onClick = onRetry) { Text(stringResource(R.string.try_again)) } })
}
