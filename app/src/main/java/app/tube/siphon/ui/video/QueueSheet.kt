package app.tube.siphon.ui.video

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.player.PlayQueue
import app.tube.siphon.player.moved
import app.tube.siphon.player.without

/**
 * The playlist being played through, in a sheet: every video, the one playing marked. Tap one to
 * play it; move videos up and down, or remove them (not the one playing). Changes go to
 * [onChange] straight away, so what plays next follows them.
 */
@Composable
fun QueueSheet(queue: PlayQueue, onChange: (PlayQueue?) -> Unit, onPlay: (Int) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.queue_title, queue.title),
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        val list = rememberLazyListState(initialFirstVisibleItemIndex = queue.index.coerceAtLeast(0))
        LazyColumn(state = list, modifier = Modifier.navigationBarsPadding()) {
            itemsIndexed(queue.videos, key = { i, video -> "$i:${video.url}" }) { i, video ->
                val playing = i == queue.index
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = !playing) { onPlay(i) }.padding(start = 24.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "${i + 1}",
                        style = MaterialTheme.typography.labelLarge,
                        color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(end = 16.dp),
                    )
                    Text(
                        video.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (playing) FontWeight.Bold else null,
                        color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { onChange(queue.moved(i, i - 1)) }, enabled = i > 0) {
                        Icon(Icons.Rounded.KeyboardArrowUp, stringResource(R.string.queue_up))
                    }
                    IconButton(onClick = { onChange(queue.moved(i, i + 1)) }, enabled = i < queue.videos.lastIndex) {
                        Icon(Icons.Rounded.KeyboardArrowDown, stringResource(R.string.queue_down))
                    }
                    IconButton(onClick = { onChange(queue.without(i)) }, enabled = !playing) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.queue_remove))
                    }
                }
            }
        }
    }
}
