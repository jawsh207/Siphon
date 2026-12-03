package app.tube.siphon.ui.video

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.formatDuration
import app.tube.siphon.extract.Chapter
import app.tube.siphon.extract.SkipSegment
import app.tube.siphon.ui.components.Thumbnail

/**
 * The seek bar's track, split at each chapter like YouTube's (a short gap between chapters), with
 * the played part ([fraction] of the whole) in [active], the rest in [inactive], and SponsorBlock's
 * [segments] marked over it in their colours.
 */
@Composable
fun SeekTrack(
    chapters: List<Chapter>,
    segments: List<SkipSegment>,
    durationMs: Long,
    fraction: Float,
    active: Color,
    inactive: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxWidth().height(4.dp)) {
        val gap = 2.dp.toPx()
        val radius = CornerRadius(size.height / 2)
        val starts = chapters.map { (it.startSeconds * 1000f / durationMs).coerceIn(0f, 1f) }.drop(1)
        val edges = listOf(0f) + starts + 1f
        val played = fraction.coerceIn(0f, 1f) * size.width
        edges.zipWithNext().forEach { (a, b) ->
            val left = a * size.width + if (a > 0f) gap / 2 else 0f
            val right = b * size.width - if (b < 1f) gap / 2 else 0f
            if (right <= left) return@forEach
            drawRoundRect(inactive, Offset(left, 0f), Size(right - left, size.height), radius)
            val end = played.coerceIn(left, right)
            if (end > left) drawRoundRect(active, Offset(left, 0f), Size(end - left, size.height), radius)
        }
        segments.forEach { segment ->
            val left = (segment.startMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
            val right = (segment.endMs.toFloat() / durationMs).coerceIn(0f, 1f) * size.width
            if (right > left) drawRect(categoryColor(segment.category), Offset(left, 0f), Size(right - left, size.height))
        }
    }
}

/**
 * The chapters under the video's title: a row of cards (still, time and title) that scrolls to
 * keep the one playing in view. Tapping a card jumps there; "Chapters" opens the full list.
 */
@Composable
fun ChaptersCard(chapters: List<Chapter>, current: Int, onSeek: (Chapter) -> Unit, onOpenAll: () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onOpenAll).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.chapters), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.chapters_all))
        }
        val list = rememberLazyListState()
        LaunchedEffect(current) { if (current >= 0) list.animateScrollToItem(current) }
        LazyRow(state = list, contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(chapters, key = { _, c -> c.startSeconds }) { index, chapter ->
                Surface(
                    onClick = { onSeek(chapter) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (index == current) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.width(168.dp),
                ) {
                    Column {
                        if (chapter.thumbnailUrl != null) {
                            Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) { Thumbnail(chapter.thumbnailUrl) }
                        }
                        Column(Modifier.padding(10.dp)) {
                            Text(
                                formatDuration(chapter.startSeconds.toLong()),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(chapter.title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

/** Every chapter in a sheet, the one playing marked; tapping one jumps there and closes the sheet. */
@Composable
fun ChaptersSheet(chapters: List<Chapter>, current: Int, onSeek: (Chapter) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            stringResource(R.string.chapters),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 8.dp),
        )
        val list = rememberLazyListState(initialFirstVisibleItemIndex = current.coerceAtLeast(0))
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 16.dp), modifier = Modifier.navigationBarsPadding()) {
            itemsIndexed(chapters, key = { _, c -> c.startSeconds }) { index, chapter ->
                val playing = index == current
                Row(
                    Modifier.fillMaxWidth().clickable { onSeek(chapter); onDismiss() }.padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (chapter.thumbnailUrl != null) {
                        Box(Modifier.width(112.dp).aspectRatio(16f / 9f)) { Thumbnail(chapter.thumbnailUrl) }
                    }
                    Column(Modifier.weight(1f)) {
                        Text(
                            chapter.title,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (playing) FontWeight.Bold else null,
                            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            formatDuration(chapter.startSeconds.toLong()),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
