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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.watchedFraction
import app.tube.siphon.extract.Kiosk
import app.tube.siphon.extract.ListItem
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.ListItemRow
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.WatchedBar
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The Home tab. Chips across the top choose what it shows: **For you** (videos to continue, then
 * suggestions made from what was watched recently) or one of YouTube's public lists (Gaming,
 * Podcasts, Live). Pull down to refresh For you.
 */
@Composable
fun HomeTab(state: HomeState, onOpenVideo: (String) -> Unit, onOpenItem: (ListItem) -> Unit, modifier: Modifier = Modifier) {
    // null is For you; otherwise the chosen list.
    var chosen by rememberSaveable { mutableStateOf<Kiosk?>(null) }
    LaunchedEffect(Unit) { state.refreshForYou() }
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
            ForYou(state, onOpenVideo, onOpenItem)
        } else {
            KioskView(state, state.kiosks.getValue(kiosk), onOpenItem)
        }
    }
}

/** Continue watching, then suggestions. */
@Composable
private fun ForYou(state: HomeState, onOpenVideo: (String) -> Unit, onOpenItem: (ListItem) -> Unit) {
    PullToRefreshBox(isRefreshing = state.loadingForYou, onRefresh = { state.refreshForYou(force = true) }, modifier = Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
            // Always there, if only a pixel or so tall: the list keeps its place by its first
            // visible item, so Continue watching arriving above "For you" as an item of its own
            // would end up scrolled out of sight.
            item(key = "continue") {
                Column(Modifier.fillMaxWidth().heightIn(min = 1.dp)) {
                    if (state.continuing.isNotEmpty()) {
                        SectionHeader(stringResource(R.string.home_continue))
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(state.continuing, key = { it.videoId }) { entry -> ContinueCard(entry) { onOpenVideo(entry.url) } }
                        }
                    }
                }
            }
            if (state.forYou.isNotEmpty()) {
                item(key = "for-you-header") { SectionHeader(stringResource(R.string.home_for_you)) }
                items(state.forYou, key = { "for-you:${it.url}" }) { video -> ListItemRow(video, onClick = { onOpenItem(video) }) }
            } else if (!state.loadingForYou) {
                item(key = "empty") {
                    EmptyState(
                        Icons.Rounded.AutoAwesome,
                        stringResource(R.string.home_empty_title),
                        stringResource(if (state.hasHistory) R.string.home_empty_body_retry else R.string.home_empty_body),
                        // In the middle of the page when it's all there is (just short of the
                        // whole height, so it doesn't scroll).
                        if (state.continuing.isEmpty()) Modifier.fillParentMaxHeight(0.98f) else Modifier.padding(top = 32.dp),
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

/** One of YouTube's public lists, loading more near the end. */
@Composable
private fun KioskView(state: HomeState, list: KioskList, onOpenItem: (ListItem) -> Unit) {
    LaunchedEffect(list) { state.open(list) }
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
                    .collect { last -> if (last >= list.items.size - 5 && list.error == null) state.loadMore(list) }
            }
            LazyColumn(Modifier.fillMaxSize(), state = scroll, contentPadding = PaddingValues(vertical = 8.dp)) {
                items(list.items, key = { it.url }) { item -> ListItemRow(item, onClick = { onOpenItem(item) }) }
                if (list.loadingMore) {
                    item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                } else if (error != null) {
                    item(key = "more-error") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { state.loadMore(list) }) { Text(stringResource(R.string.load_more_failed)) }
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
