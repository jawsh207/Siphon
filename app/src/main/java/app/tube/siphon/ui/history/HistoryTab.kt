package app.tube.siphon.ui.history

import app.tube.siphon.data.DownloadedVideo
import app.tube.siphon.data.Downloads
import androidx.compose.runtime.mutableIntStateOf
import app.tube.siphon.ui.components.rememberTopListState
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
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.FeedSection
import app.tube.siphon.data.HistoryDao
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.formatDuration
import app.tube.siphon.data.groupFeed
import app.tube.siphon.data.watchedFraction
import app.tube.siphon.ui.components.Badge
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.WatchedBar
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material3.FilterChip
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.res.pluralStringResource
import app.tube.siphon.data.Playlists
import app.tube.siphon.ui.playlist.NameDialog
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * The History tab, with chips to switch between **Watched**, **Playlists** and **Downloads**
 * ([DownloadsList]).
 *
 * Watched: every video watched, most recent first, under Today, Yesterday, This week, This
 * month and Older (by when it was last watched). Each shows how far it got; tapping one opens it
 * (resuming where it was left), and the cross removes it from the history. Turning history off
 * or clearing it is in Settings.
 *
 * Playlists: the user's own playlists, most recently changed first, with New playlist.
 */
@Composable
fun HistoryTab(
    history: HistoryDao,
    keepingHistory: Boolean,
    playlists: Playlists,
    onOpen: (String) -> Unit,
    onOpenPlaylist: (Long) -> Unit,
    downloads: Downloads,
    onPlayDownload: (DownloadedVideo) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 0 Watched, 1 Playlists, 2 Downloads.
    var view by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = view == 0, onClick = { view = 0 }, label = { Text(stringResource(R.string.history_watched)) })
            FilterChip(selected = view == 1, onClick = { view = 1 }, label = { Text(stringResource(R.string.history_playlists)) })
            FilterChip(selected = view == 2, onClick = { view = 2 }, label = { Text(stringResource(R.string.history_downloads)) })
        }
        when (view) {
            1 -> PlaylistList(playlists, onOpenPlaylist)
            2 -> DownloadsList(downloads, onPlayDownload)
            else -> Watched(history, keepingHistory, onOpen)
        }
    }
}

/** The watched videos, by day. */
@Composable
private fun Watched(history: HistoryDao, keepingHistory: Boolean, onOpen: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val entries by remember { history.observe() }.collectAsState(initial = null)
    val list = entries ?: return
    if (list.isEmpty()) {
        EmptyState(
            Icons.Rounded.History,
            stringResource(R.string.history_empty_title),
            stringResource(if (keepingHistory) R.string.history_empty_body else R.string.history_off_body),
        )
        return
    }
    var cameBack by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { cameBack++ }
    val now = remember(list, cameBack) { System.currentTimeMillis() }
    val groups = remember(list, now) { groupFeed(list, now, ZoneId.systemDefault()) { it.lastWatchedAt } }
    LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
        groups.forEach { (section, items) ->
            item(key = "section:${section.name}") { SectionHeader(stringResource(sectionLabel(section))) }
            items(items, key = { it.videoId }) { entry ->
                HistoryRow(entry, onClick = { onOpen(entry.url) }, onRemove = { scope.launch { history.delete(entry.videoId) } }, Modifier.animateItem())
            }
        }
    }
}

/** The user's playlists, with New playlist at the top. */
@Composable
private fun PlaylistList(playlists: Playlists, onOpen: (Long) -> Unit) {
    val scope = rememberCoroutineScope()
    val all by remember { playlists.observeAll() }.collectAsState(initial = null)
    var naming by remember { mutableStateOf(false) }
    val list = all ?: return
    LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "new") {
            TextButton(onClick = { naming = true }, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.Add, null)
                Text(stringResource(R.string.playlist_new), Modifier.padding(start = 8.dp))
            }
        }
        if (list.isEmpty()) {
            item(key = "empty") {
                EmptyState(
                    Icons.AutoMirrored.Rounded.PlaylistPlay,
                    stringResource(R.string.playlists_empty_title),
                    stringResource(R.string.playlists_empty_body),
                    // The middle of what New playlist leaves.
                    Modifier.fillParentMaxHeight(0.85f),
                )
            }
        }
        items(list, key = { it.id }) { playlist ->
            Row(
                Modifier.animateItem().fillMaxWidth().clickable { onOpen(playlist.id) }.padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(120.dp).aspectRatio(16f / 9f)) { Thumbnail(playlist.thumbnailUrl) }
                Column(Modifier.weight(1f)) {
                    Text(playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        pluralStringResource(R.plurals.video_count, playlist.videoCount, playlist.videoCount.toString()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    if (naming) {
        NameDialog(
            title = stringResource(R.string.playlist_new),
            initial = "",
            onConfirm = { name -> scope.launch { onOpen(playlists.create(name)) } },
            onDismiss = { naming = false },
        )
    }
}

/** One watched video: thumbnail with length and how far it got, title, channel, and remove. */
@Composable
private fun HistoryRow(entry: WatchEntry, onClick: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(160.dp).aspectRatio(16f / 9f)) {
            Thumbnail(entry.thumbnailUrl)
            formatDuration(entry.durationSeconds).ifEmpty { null }?.let {
                Badge(it, live = false, modifier = Modifier.align(Alignment.BottomEnd).padding(start = 6.dp, end = 6.dp, bottom = 10.dp))
            }
            WatchedBar(watchedFraction(entry), Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f)) {
            Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(entry.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        IconButton(onClick = onRemove) {
            Icon(Icons.Rounded.Close, stringResource(R.string.history_remove), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** The heading for a date group. */
private fun sectionLabel(section: FeedSection): Int = when (section) {
    FeedSection.Today -> R.string.feed_today
    FeedSection.Yesterday -> R.string.feed_yesterday
    FeedSection.ThisWeek -> R.string.feed_this_week
    FeedSection.ThisMonth -> R.string.feed_this_month
    FeedSection.Older -> R.string.feed_older
}
