package app.tube.siphon.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.formatDuration
import app.tube.siphon.extract.ChannelSummary
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.PlaylistSummary
import app.tube.siphon.extract.Video
import app.tube.siphon.ui.video.LocalVideoMenu
import app.tube.siphon.ui.video.VideoMenuTarget
import coil3.compose.AsyncImage

/** Thumbnails in result rows are this wide; the text takes the rest of the row. */
private val THUMB_WIDTH = 160.dp

/** One search result or list entry, drawn to suit what it is. [suggested] marks a video Siphon suggested, which its menu can hide. */
@Composable
fun ListItemRow(item: ListItem, onClick: () -> Unit, modifier: Modifier = Modifier, suggested: Boolean = false) {
    when (item) {
        is Video -> VideoRow(item, onClick, modifier, suggested)
        is ChannelSummary -> ChannelRow(item, onClick, modifier)
        is PlaylistSummary -> PlaylistRow(item, onClick, modifier)
    }
}

/**
 * A video: its thumbnail with the length (or LIVE) in the corner, then the title over two lines
 * and "channel · views · when" under it. YouTube's own "3 days ago" wording is used for when,
 * already in the phone's language. A long press opens its menu (VideoMenuSheet).
 */
@Composable
fun VideoRow(video: Video, onClick: () -> Unit, modifier: Modifier = Modifier, suggested: Boolean = false) {
    val menu = LocalVideoMenu.current
    val details = listOfNotNull(video.channelName.ifBlank { null }, viewsText(video.viewCount), video.uploadedText)
    RowFrame(onClick, modifier, onLongClick = { menu(VideoMenuTarget(video, suggested)) }) {
        Box(Modifier.width(THUMB_WIDTH).aspectRatio(16f / 9f)) {
            Thumbnail(video.thumbnailUrl)
            WatchedBar(LocalWatched.current[video.id] ?: 0f, Modifier.align(Alignment.BottomCenter))
            val badge = when {
                video.isLive -> stringResource(R.string.live)
                else -> formatDuration(video.durationSeconds).ifEmpty { null }
            }
            if (badge != null) {
                Badge(
                    badge,
                    live = video.isLive,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** A channel: its avatar centred where a thumbnail would be, then its name and subscribers. */
@Composable
fun ChannelRow(channel: ChannelSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RowFrame(onClick, modifier) {
        Box(Modifier.width(THUMB_WIDTH).aspectRatio(16f / 9f), contentAlignment = Alignment.Center) {
            AsyncImage(
                model = channel.avatarUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (channel.verified) {
                    Icon(
                        Icons.Rounded.Verified,
                        stringResource(R.string.verified),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp).size(14.dp),
                    )
                }
            }
            subscribersText(channel.subscriberCount)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** A playlist: its first video's thumbnail with the number of videos on it, then its name and owner. */
@Composable
fun PlaylistRow(playlist: PlaylistSummary, onClick: () -> Unit, modifier: Modifier = Modifier) {
    RowFrame(onClick, modifier) {
        Box(Modifier.width(THUMB_WIDTH).aspectRatio(16f / 9f)) {
            Thumbnail(playlist.thumbnailUrl)
            Row(
                Modifier.align(Alignment.BottomEnd).padding(6.dp)
                    .background(Color.Black.copy(alpha = 0.75f), RoundedCornerShape(6.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null, tint = Color.White, modifier = Modifier.size(14.dp))
                videoCountText(playlist.videoCount)?.let {
                    Text(it, style = MaterialTheme.typography.labelSmall, color = Color.White, modifier = Modifier.padding(start = 2.dp))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(playlist.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            playlist.channelName?.ifBlank { null }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** The shared layout of a result row: a picture on the left and text beside it, tappable as a whole. */
@Composable
private fun RowFrame(onClick: () -> Unit, modifier: Modifier, onLongClick: (() -> Unit)? = null, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Row(
        modifier.fillMaxWidth()
            .combinedClickable(onLongClickLabel = onLongClick?.let { stringResource(R.string.more) }, onLongClick = onLongClick, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
        content = content,
    )
}

/** A 16:9 picture with rounded corners, filled with a neutral colour while it loads. */
@Composable
fun Thumbnail(url: String?, modifier: Modifier = Modifier) {
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** The small label in a thumbnail's corner: a video's length, or LIVE in red. */
@Composable
fun Badge(text: String, live: Boolean, modifier: Modifier = Modifier) {
    Surface(
        color = if (live) Color(0xFFCC0000) else Color.Black.copy(alpha = 0.75f),
        contentColor = Color.White,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier,
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
    }
}

/**
 * How much of each video has been watched (0 to 1, by video id), from the watch history, so any
 * thumbnail can show its [WatchedBar]. Provided by SiphonApp.
 */
val LocalWatched = compositionLocalOf<Map<String, Float>> { emptyMap() }

/** A thin red bar along the bottom of a thumbnail showing how much of the video has been watched. */
@Composable
fun WatchedBar(fraction: Float, modifier: Modifier = Modifier) {
    if (fraction <= 0f) return
    Box(modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp).height(3.dp).background(Color.White.copy(alpha = 0.4f), RoundedCornerShape(2.dp))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).height(3.dp).background(Color(0xFFE53935), RoundedCornerShape(2.dp)))
    }
}
