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
import java.time.ZoneId
import kotlinx.coroutines.launch

/**
 * The History tab: every video watched, most recent first, under Today, Yesterday, This week,
 * This month and Older (by when it was last watched). Each shows how far it got; tapping one
 * opens it (resuming where it was left), and the cross removes it from the history. Turning
 * history off or clearing it is in Settings.
 */
@Composable
fun HistoryTab(history: HistoryDao, keepingHistory: Boolean, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val entries by remember { history.observe() }.collectAsState(initial = null)
    val list = entries ?: return
    if (list.isEmpty()) {
        EmptyState(
            Icons.Rounded.History,
            stringResource(R.string.history_empty_title),
            stringResource(if (keepingHistory) R.string.history_empty_body else R.string.history_off_body),
            modifier,
        )
        return
    }
    val now = remember(list) { System.currentTimeMillis() }
    val groups = remember(list, now) { groupFeed(list, now, ZoneId.systemDefault()) { it.lastWatchedAt } }
    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        groups.forEach { (section, items) ->
            item(key = "section:${section.name}") { SectionHeader(stringResource(sectionLabel(section))) }
            items(items, key = { it.videoId }) { entry ->
                HistoryRow(entry, onClick = { onOpen(entry.url) }, onRemove = { scope.launch { history.delete(entry.videoId) } })
            }
        }
    }
}

/** One watched video: thumbnail with length and how far it got, title, channel, and remove. */
@Composable
private fun HistoryRow(entry: WatchEntry, onClick: () -> Unit, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, top = 8.dp, bottom = 8.dp),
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
