package app.tube.siphon.ui.shorts

import app.tube.siphon.ui.components.rememberTopGridState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import app.tube.siphon.data.FeedDao
import app.tube.siphon.data.FeedVideo
import app.tube.siphon.ui.components.EmptyState
import coil3.compose.AsyncImage

/** How many Shorts the tab shows at most. */
private const val SHORTS_LIMIT = 300

/**
 * The Shorts tab: Shorts from subscribed channels (from the feed, so the last 90 days), newest
 * first, as a grid of tall cards. Tapping one opens the full-screen viewer at that Short, from
 * where the rest can be swiped through.
 */
@Composable
fun ShortsTab(feed: FeedDao, onOpen: (List<String>, Int) -> Unit, modifier: Modifier = Modifier) {
    val shorts by remember { feed.observeShorts(SHORTS_LIMIT) }.collectAsState(initial = null)
    val list = shorts ?: return
    if (list.isEmpty()) {
        EmptyState(
            Icons.Rounded.SmartDisplay,
            stringResource(R.string.shorts_empty_title),
            stringResource(R.string.shorts_empty_body),
            modifier,
        )
        return
    }
    val ids = remember(list) { list.map { it.videoId } }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(112.dp),
        state = rememberTopGridState(),
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        itemsIndexed(list, key = { _, it -> it.videoId }) { index, short -> ShortCard(short) { onOpen(ids, index) } }
    }
}

/** One Short: its picture filling a tall card, with its title over a shade at the bottom. */
@Composable
private fun ShortCard(short: FeedVideo, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().aspectRatio(9f / 16f).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest).clickable(onClick = onClick)) {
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
