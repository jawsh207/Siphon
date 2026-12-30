package app.tube.siphon.ui.shorts

import app.tube.siphon.ui.components.rememberTopGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.HiddenSet
import app.tube.siphon.extract.Video
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.video.LocalVideoMenu
import app.tube.siphon.ui.video.VideoMenuTarget
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The Shorts tab: Shorts from subscribed channels mixed with others ([ShortsState]), as a grid of
 * tall cards that loads more near the end. Tapping one opens the full-screen viewer at that
 * Short, from where the rest can be swiped through; a long press opens its menu, where it or its
 * channel can be hidden ([hidden]). Pull down to make the list again.
 */
@Composable
fun ShortsTab(state: ShortsState, hidden: HiddenSet, onOpen: (List<String>, Int) -> Unit, modifier: Modifier = Modifier) {
    // When the tab opens, and when the app comes back with it open.
    LifecycleEventEffect(Lifecycle.Event.ON_START) { state.refresh() }
    val list = remember(state.items, hidden) { state.items.filterNot(hidden::hides) }
    val size by rememberUpdatedState(list.size)
    val error = state.error
    val grid = rememberTopGridState()
    LaunchedEffect(grid, state) {
        // The size too, so a part too short to fill the screen is followed by another.
        snapshotFlow { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to size }
            .distinctUntilChanged()
            .collect { (last, count) -> if (count > 0 && last >= count - 9 && state.error == null) state.loadMore() }
    }
    PullToRefreshBox(isRefreshing = state.loading, onRefresh = { state.refresh(force = true) }, modifier = modifier.fillMaxSize()) {
        when {
            list.isNotEmpty() -> {
                val ids = remember(list) { list.map { it.id } }
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    state = grid,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(list, key = { _, it -> it.id }) { index, short -> ShortCard(short) { onOpen(ids, index) } }
                    if (state.loadingMore) {
                        item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                        }
                    } else if (error != null) {
                        item(key = "more-error", span = { GridItemSpan(maxLineSpan) }) {
                            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                                TextButton(onClick = { state.loadMore() }) { Text(stringResource(R.string.load_more_failed)) }
                            }
                        }
                    }
                }
            }
            error != null -> ErrorState(error, { state.refresh(force = true) })
            state.ended -> EmptyState(
                Icons.Rounded.SmartDisplay,
                stringResource(R.string.shorts_empty_title),
                stringResource(R.string.shorts_empty_body),
                action = { Button(onClick = { state.refresh(force = true) }) { Text(stringResource(R.string.try_again)) } },
            )
        }
    }
}

/** One Short: its picture filling a tall card, with its title over a shade at the bottom. */
@Composable
private fun ShortCard(short: Video, onClick: () -> Unit) {
    val menu = LocalVideoMenu.current
    Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).combinedClickable(onLongClickLabel = stringResource(R.string.more), onLongClick = { menu(VideoMenuTarget(short, suggested = true)) }, onClick = onClick)) {
        AsyncImage(model = short.thumbnailUrl, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.75f))))
                .padding(8.dp),
        ) {
            Text(short.title, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(short.channelName, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1)
        }
    }
}
