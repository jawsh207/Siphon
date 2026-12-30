package app.tube.siphon.ui.history

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.DownloadedVideo
import app.tube.siphon.data.Downloads
import app.tube.siphon.data.formatDuration
import app.tube.siphon.ui.components.Badge
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.LocalWatched
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.WatchedBar
import app.tube.siphon.ui.components.rememberTopListState

/**
 * History's Downloads: downloads under way (with their progress) and saved ones, newest first,
 * each with its quality (or "Audio only") and size. Tapping a saved one plays it from the phone;
 * the cross deletes it, or gives up on one that failed.
 */
@Composable
fun DownloadsList(downloads: Downloads, onPlay: (DownloadedVideo) -> Unit) {
    val saved by downloads.saved.collectAsState()
    val active by downloads.active.collectAsState()
    if (saved.isEmpty() && active.isEmpty()) {
        EmptyState(Icons.Rounded.Download, stringResource(R.string.downloads_empty_title), stringResource(R.string.downloads_empty_body))
        return
    }
    LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
        items(active.entries.toList(), key = { "active:${it.key}" }) { (videoId, progress) ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        if (progress.failed) stringResource(R.string.download_failed) else stringResource(R.string.download_running),
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(progress.title.ifBlank { videoId }, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (!progress.failed) {
                        if (progress.fraction >= 0) {
                            LinearProgressIndicator(progress = { progress.fraction }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp))
                        }
                    }
                }
                if (progress.failed) {
                    IconButton(onClick = { downloads.abandon(videoId) }) { Icon(Icons.Rounded.Close, stringResource(R.string.download_delete)) }
                }
            }
        }
        items(saved, key = { it.path }) { video ->
            Row(
                Modifier.animateItem().fillMaxWidth().clickable { onPlay(video) }.padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top,
            ) {
                Box(Modifier.width(140.dp).aspectRatio(16f / 9f)) {
                    Thumbnail(video.thumbnailUrl)
                    formatDuration(video.durationSeconds).ifEmpty { null }?.let { Badge(it, live = false, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)) }
                    WatchedBar(LocalWatched.current[video.videoId] ?: 0f, Modifier.align(Alignment.BottomCenter))
                }
                Column(Modifier.weight(1f)) {
                    Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Text(
                        "${if (video.audioOnly) stringResource(R.string.audio_only) else "${video.quality}p"} · ${video.sizeBytes / (1024 * 1024)} MB",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { downloads.delete(video) }) { Icon(Icons.Rounded.Close, stringResource(R.string.download_delete)) }
            }
        }
    }
}
