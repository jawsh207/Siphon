package app.tube.siphon.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.extract.Comment
import app.tube.siphon.ui.components.Avatar
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.compactCount
import app.tube.siphon.ui.components.currentLocale
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * The comments panel, in place of the page's details under the video (which stays put): a
 * header with a close button, then the comments, loading more near the end. Tapping a comment's
 * replies opens them in the same panel, with a back arrow to the comments. With [replyingTo]
 * set, the panel shows that comment and its replies.
 */
@Composable
fun CommentsPanel(
    title: String,
    list: CommentList,
    onClose: () -> Unit,
    closeIsBack: Boolean,
    onOpenReplies: (Comment) -> Unit,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    replyingTo: Comment? = null,
) {
    LaunchedEffect(list) { list.start() }
    Column(modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (closeIsBack) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
            }
            Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (!closeIsBack) {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.close)) }
            }
        }
        HorizontalDivider()
        val state = rememberLazyListState()
        LaunchedEffect(state, list) {
            snapshotFlow { state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
                .distinctUntilChanged()
                .collect { last -> if (last >= list.items.size - 5 && list.error == null) list.loadMore() }
        }
        val error = list.error
        when {
            list.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
            error != null && list.items.isEmpty() -> ErrorState(error, list::retry)
            list.items.isEmpty() && replyingTo == null -> EmptyState(
                Icons.Rounded.Forum,
                stringResource(R.string.comments_none_title),
                stringResource(R.string.comments_none_body),
            )
            else -> LazyColumn(Modifier.fillMaxSize(), state = state) {
                if (replyingTo != null) {
                    item(key = "parent") {
                        CommentRow(replyingTo, onOpenReplies = null, onLink = onLink)
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp))
                    }
                }
                items(list.items, key = { it.id.ifEmpty { it.hashCode().toString() } }) { comment ->
                    CommentRow(
                        comment,
                        onOpenReplies = if (replyingTo == null && comment.replies != null) ({ onOpenReplies(comment) }) else null,
                        onLink = onLink,
                        indent = replyingTo != null,
                    )
                }
                if (list.loadingMore) {
                    item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                } else if (error != null) {
                    item(key = "more-error") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = list::retry) { Text(stringResource(R.string.load_more_failed)) }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One comment: the author's picture, name (highlighted for the channel owner) and when, the text
 * with working links, its likes, a heart if the creator liked it, a pin if pinned, and a button
 * for its replies.
 */
@Composable
fun CommentRow(comment: Comment, onOpenReplies: (() -> Unit)?, onLink: (String) -> Unit, indent: Boolean = false) {
    val text = rememberRichText(comment.text, comment.textIsHtml, onLink)
    Row(
        Modifier.fillMaxWidth().padding(start = if (indent) 48.dp else 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(comment.authorAvatarUrl, comment.author.removePrefix("@"), Modifier.size(if (indent) 28.dp else 36.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (comment.pinned) {
                    Icon(Icons.Rounded.PushPin, stringResource(R.string.pinned), Modifier.size(14.dp).padding(end = 4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(
                    comment.author,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (comment.byChannelOwner) FontWeight.Bold else null,
                    color = if (comment.byChannelOwner) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                comment.publishedText?.let {
                    Text(" · $it", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 2.dp))
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.ThumbUp, stringResource(R.string.likes), Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                if (comment.likeCount > 0) {
                    Text(
                        compactCount(comment.likeCount.toLong(), currentLocale()),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 4.dp),
                    )
                }
                if (comment.heartedByCreator) {
                    Icon(Icons.Rounded.Favorite, stringResource(R.string.hearted), Modifier.padding(start = 12.dp).size(14.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
            if (onOpenReplies != null && comment.replyCount > 0) {
                TextButton(onClick = onOpenReplies, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                    Text(pluralStringResource(R.plurals.replies, comment.replyCount, comment.replyCount))
                }
            } else if (onOpenReplies != null) {
                TextButton(onClick = onOpenReplies, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 0.dp)) {
                    Text(stringResource(R.string.show_replies))
                }
            }
        }
    }
}
