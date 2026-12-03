package app.tube.siphon.ui.playlist

import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.player.PlayQueue
import app.tube.siphon.player.QueuedVideo

/** Play all and Shuffle, side by side; both off when there's nothing to play. */
@Composable
fun PlayButtons(enabled: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onPlay, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.PlayArrow, null)
            Text(stringResource(R.string.play_all), Modifier.padding(start = 8.dp))
        }
        FilledTonalButton(onClick = onShuffle, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
            Icon(Icons.Rounded.Shuffle, null)
            Text(stringResource(R.string.shuffle), Modifier.padding(start = 8.dp))
        }
    }
}

/**
 * Starts playing through [videos] (shuffled if asked) as the playlist [title]: sets the queue and
 * opens the first video's page, which starts it; each next one plays when the last ends.
 */
fun playThrough(app: SiphonApplication, title: String, videos: List<QueuedVideo>, shuffle: Boolean, openVideo: (String) -> Unit) {
    if (videos.isEmpty()) return
    val order = if (shuffle) videos.shuffled() else videos
    app.queue.value = PlayQueue(title, order, 0)
    openVideo(order.first().url)
}
