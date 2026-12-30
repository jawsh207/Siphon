package app.tube.siphon.ui.home

import app.tube.siphon.ui.components.toTop
import app.tube.siphon.ui.components.ScrollToTopEffect
import app.tube.siphon.ui.components.rememberTopListState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.HiddenSet
import app.tube.siphon.data.PlaylistVideo
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.watchedFraction
import app.tube.siphon.extract.Kiosk
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.Video
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.ListItemRow
import app.tube.siphon.ui.components.LocalWatched
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.WatchedBar
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The Home tab. Chips across the top choose what it shows: **For you** (videos to continue, those
 * saved to watch later, then
 * suggestions made from what was watched recently) or one of YouTube's public lists (Gaming,
 * Podcasts, Live). Pull down to refresh whichever shows.
 */
@Composable
fun HomeTab(
    state: HomeState,
    watchLater: List<PlaylistVideo>,
    hidden: HiddenSet,
    onOpenVideo: (String) -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onOpenWatchLater: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // null is For you; otherwise the chosen list.
    var chosen by rememberSaveable { mutableStateOf<Kiosk?>(null) }
    // When the tab opens, and when the app comes back with it open.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { state.refreshForYou() }
    LaunchedEffect(Unit) { state.followHistory() }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FilterChip(selected = chosen == null, onClick = { chosen = null }, label = { Text(stringResource(R.string.home_for_you)) })
            Kiosk.entries.forEach { kiosk ->
                FilterChip(selected = chosen == kiosk, onClick = { chosen = kiosk }, label = { Text(stringResource(kioskLabel(kiosk))) })
            }
        }
        val kiosk = chosen
        if (kiosk == null) {
            ForYou(state, watchLater, hidden, onOpenVideo, onOpenItem, onOpenWatchLater)
        } else {
            KioskView(state, state.kiosks.getValue(kiosk), hidden, onOpenItem)
        }
    }
}

/**
 * Continue watching, then Watch later (latest first, without those watched to the end), then
 * suggestions without the [hidden] ones.
 */
@Composable
private fun ForYou(
    state: HomeState,
    watchLater: List<PlaylistVideo>,
    hidden: HiddenSet,
    onOpenVideo: (String) -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onOpenWatchLater: () -> Unit,
) {
    val watched = LocalWatched.current
    val later = watchLater.asReversed().filter { (watched[it.videoId] ?: 0f) < 1f }
    val forYou = remember(state.forYou, hidden) { state.forYou.filterNot(hidden::hides) }
    PullToRefreshBox(isRefreshing = state.loadingForYou, onRefresh = { state.refreshForYou(force = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
            // Always there, if only a pixel or so tall: the list keeps its place by its first
            // visible item, so these arriving above "For you" as an item of its own
            // would end up scrolled out of sight.
            item(key = "continue") {
                Column(Modifier.fillMaxWidth().heightIn(min = 1.dp)) {
                    if (state.continuing.isNotEmpty()) {
                        SectionHeader(stringResource(R.string.home_continue))
                        // Back to the start when another video comes first; the row would otherwise
                        // stay with the one that was, leaving the new one out of sight.
                        val row = rememberLazyListState()
                        LaunchedEffect(state.continuing.first().videoId) { row.scrollToItem(0) }
                        LazyRow(state = row, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.continuing, key = { it.videoId }) { entry -> ContinueCard(entry) { onOpenVideo(entry.url) } }
                        }
                    }
                    if (later.isNotEmpty()) {
                        Row(Modifier.fillMaxWidth().padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            SectionHeader(stringResource(R.string.watch_later), Modifier.weight(1f))
                            TextButton(onClick = onOpenWatchLater) { Text(stringResource(R.string.show_all)) }
                        }
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(later.take(20), key = { it.id }) { video -> LaterCard(video) { onOpenVideo(video.url) } }
                        }
                    }
                }
            }
            if (forYou.isNotEmpty()) {
                item(key = "for-you-header") { SectionHeader(stringResource(R.string.home_for_you)) }
                items(forYou, key = { "for-you:${it.url}" }) { video -> ListItemRow(video, onClick = { onOpenItem(video) }, suggested = true) }
            } else if (!state.loadingForYou) {
                item(key = "empty") {
                    EmptyState(
                        Icons.Rounded.AutoAwesome,
                        stringResource(R.string.home_empty_title),
                        stringResource(if (state.hasHistory) R.string.home_empty_body_retry else R.string.home_empty_body),
                        // In the middle of the page when it's all there is (just short of the
                        // whole height, so it doesn't scroll).
                        if (state.continuing.isEmpty() && later.isEmpty()) Modifier.fillParentMaxHeight(0.98f) else Modifier.padding(top = 32.dp),
                    )
                }
            }
        }
    }
}

/** A video to carry on with: its thumbnail with how far it got, and its title. */
@Composable
private fun ContinueCard(entry: WatchEntry, onClick: () -> Unit) {
    Column(Modifier.width(220.dp).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            Thumbnail(entry.thumbnailUrl)
            WatchedBar(watchedFraction(entry), Modifier.align(Alignment.BottomCenter))
        }
        Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(entry.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** A video saved to watch later: its thumbnail with how much has been watched, and its title. */
@Composable
private fun LaterCard(video: PlaylistVideo, onClick: () -> Unit) {
    Column(Modifier.width(220.dp).clickable(onClick = onClick)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            Thumbnail(video.thumbnailUrl)
            WatchedBar(LocalWatched.current[video.videoId] ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
        Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 6.dp))
        Text(video.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
    }
}

/** One of YouTube's public lists without the [hidden] videos, loading more near the end. */
@Composable
private fun KioskView(state: HomeState, list: KioskList, hidden: HiddenSet, onOpenItem: (ListItem) -> Unit) {
    LaunchedEffect(list) { state.open(list) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { state.open(list) }
    val shown = remember(list.items, hidden) { list.items.filterNot { it is Video && hidden.hides(it) } }
    val size by rememberUpdatedState(shown.size)
    val error = list.error
    when {
        list.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        error != null && list.items.isEmpty() -> ErrorState(error, { state.open(list) })
        else -> {
            val scroll = rememberLazyListState()
            ScrollToTopEffect { scroll.toTop() }
            LaunchedEffect(scroll, list) {
                snapshotFlow { scroll.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                    .distinctUntilChanged()
                    .collect { last -> if (last >= size - 5 && list.error == null) state.loadMore(list) }
            }
            PullToRefreshBox(isRefreshing = list.refreshing, onRefresh = { state.open(list, force = true) }, modifier = Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(vertical = 8.dp)) {
                items(shown, key = { it.url }) { item -> ListItemRow(item, onClick = { onOpenItem(item) }, suggested = true) }
                if (list.loadingMore) {
                    item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                } else if (error != null) {
                    item(key = "more-error") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { state.retry(list) }) { Text(stringResource(R.string.load_more_failed)) }
                        }
                    }
                }
            }
            }
        }
    }
}

/** A public list's chip label. */
private fun kioskLabel(kiosk: Kiosk): Int = when (kiosk) {
    Kiosk.Gaming -> R.string.home_gaming
    Kiosk.Podcasts -> R.string.home_podcasts
    Kiosk.Live -> R.string.home_live
}
