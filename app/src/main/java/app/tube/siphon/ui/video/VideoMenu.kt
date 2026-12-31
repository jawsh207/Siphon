package app.tube.siphon.ui.video

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.HiddenItem
import app.tube.siphon.data.PlaylistEntry
import app.tube.siphon.data.WATCH_LATER
import app.tube.siphon.extract.Video
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.playlist.SaveToPlaylistSheet
import kotlinx.coroutines.launch

/** A video whose menu is open, and whether it was [suggested] by Siphon (so it can be hidden). */
data class VideoMenuTarget(val video: Video, val suggested: Boolean)

/** Opens a video's menu, for a long press on it anywhere. Provided by the app's frame. */
val LocalVideoMenu = staticCompositionLocalOf<(VideoMenuTarget) -> Unit> { {} }

/** A video as a playlist keeps it. */
fun Video.toPlaylistEntry() = PlaylistEntry(id, url, title, channelName, thumbnailUrl, durationSeconds)

/**
 * What a long press on a video offers: Watch later, saving it to a playlist and sharing it, and
 * for a suggestion, Not interested (hides it) and hiding everything from its channel. Hiding shows
 * a message with Undo.
 */
@Composable
fun VideoMenuSheet(target: VideoMenuTarget, app: SiphonApplication, onDismiss: () -> Unit) {
    val video = target.video
    val context = LocalContext.current
    val messenger = LocalMessenger.current
    val containing by remember(video.id) { app.playlists.observeContaining(video.id) }.collectAsState(initial = emptyList())
    val later = WATCH_LATER in containing
    var saving by remember { mutableStateOf(false) }
    if (saving) {
        SaveToPlaylistSheet(app.playlists, video.toPlaylistEntry(), onDismiss)
        return
    }
    val watchLater = stringResource(R.string.watch_later)
    val added = stringResource(R.string.watch_later_added)
    val removed = stringResource(R.string.watch_later_removed)
    val undo = stringResource(R.string.undo)
    val hiddenVideo = stringResource(R.string.hidden_video)
    val hiddenChannel = stringResource(R.string.hidden_channel, video.channelName)
    // On the app's own scope, since the sheet closes at once.
    fun hide(message: String, what: suspend () -> HiddenItem?) {
        app.appScope.launch {
            val item = what() ?: return@launch
            messenger.show(message, undo) { app.appScope.launch { app.notInterested.show(item) } }
        }
        onDismiss()
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                video.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            MenuRow(Icons.Rounded.WatchLater, if (later) stringResource(R.string.watch_later_remove) else watchLater) {
                app.appScope.launch {
                    if (later) app.playlists.remove(WATCH_LATER, video.id) else app.playlists.addToWatchLater(watchLater, video.toPlaylistEntry())
                    messenger.show(if (later) removed else added)
                }
                onDismiss()
            }
            MenuRow(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.save_to_playlist)) { saving = true }
            MenuRow(Icons.Rounded.Share, stringResource(R.string.share)) {
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, video.title).putExtra(Intent.EXTRA_TEXT, video.url)
                context.startActivity(Intent.createChooser(send, null))
                onDismiss()
            }
            if (target.suggested) {
                MenuRow(Icons.Rounded.VisibilityOff, stringResource(R.string.not_interested)) { hide(hiddenVideo) { app.notInterested.hideVideo(video) } }
                if (video.channelUrl != null) {
                    MenuRow(Icons.Rounded.Block, stringResource(R.string.not_interested_channel, video.channelName)) {
                        hide(hiddenChannel) { app.notInterested.hideChannel(video) }
                    }
                }
            }
        }
    }
}

/** One thing the menu offers. */
@Composable
private fun MenuRow(icon: ImageVector, text: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 16.dp))
    }
}
