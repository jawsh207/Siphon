package app.tube.siphon.ui.playlist

import app.tube.siphon.ui.components.WatchedBar
import app.tube.siphon.ui.components.LocalWatched
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.LargeFlexibleTopAppBar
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.PlaylistVideo
import app.tube.siphon.data.WATCH_LATER
import app.tube.siphon.data.formatDuration
import app.tube.siphon.data.moved
import app.tube.siphon.player.QueuedVideo
import app.tube.siphon.ui.components.Badge
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.Thumbnail
import kotlinx.coroutines.launch

/**
 * One of the user's own playlists: Play all and Shuffle, then its videos in order. Each video's
 * menu moves it up, down, to the top or to the bottom, or takes it out. The top bar's menu renames
 * or deletes the playlist (deleting asks first, and closes the page).
 */
@Composable
fun MyPlaylistScreen(id: Long, app: SiphonApplication, onBack: () -> Unit, onOpenVideo: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val playlists = app.playlists
    val playlist by remember(id) { playlists.observe(id) }.collectAsState(initial = null)
    val videos by remember(id) { playlists.observeVideos(id) }.collectAsState(initial = emptyList())
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var deleted by remember { mutableStateOf(false) }
    LaunchedEffect(deleted) { if (deleted) onBack() }
    val name = playlist?.name.orEmpty()

    // The name starts large and shrinks into the bar as the list scrolls up.
    val collapse = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(collapse.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                scrollBehavior = collapse,
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            // Watch later keeps its name.
                            if (id != WATCH_LATER) DropdownMenuItem(text = { Text(stringResource(R.string.playlist_rename)) }, onClick = { menu = false; renaming = true })
                            DropdownMenuItem(text = { Text(stringResource(R.string.playlist_delete)) }, onClick = { menu = false; deleting = true })
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), contentPadding = PaddingValues(bottom = 16.dp)) {
            item(key = "play") {
                val queued = videos.map { QueuedVideo(it.url, it.title) }
                PlayButtons(
                    enabled = queued.isNotEmpty(),
                    onPlay = { playThrough(app, name, queued, shuffle = false, openVideo = onOpenVideo) },
                    onShuffle = { playThrough(app, name, queued, shuffle = true, openVideo = onOpenVideo) },
                )
            }
            if (videos.isEmpty()) {
                item(key = "empty") {
                    EmptyState(
                        Icons.AutoMirrored.Rounded.PlaylistPlay,
                        stringResource(R.string.playlist_empty_title),
                        stringResource(R.string.playlist_empty_body),
                        Modifier.padding(top = 32.dp),
                    )
                }
            }
            itemsIndexed(videos, key = { _, row -> row.id }) { index, row ->
                fun move(to: Int) = scope.launch { playlists.reorder(id, moved(videos, index, to).map { it.id }) }
                PlaylistRow(
                    row = row,
                    onClick = { onOpenVideo(row.url) },
                    onTop = if (index > 0) ({ move(0) }) else null,
                    onUp = if (index > 0) ({ move(index - 1) }) else null,
                    onDown = if (index < videos.lastIndex) ({ move(index + 1) }) else null,
                    onBottom = if (index < videos.lastIndex) ({ move(videos.lastIndex) }) else null,
                    onRemove = { scope.launch { playlists.removeRow(id, row.id) } },
                    // Moving a video slides it to its new place, and the rest make room.
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }

    if (renaming) {
        NameDialog(stringResource(R.string.playlist_rename), name, onConfirm = { scope.launch { playlists.rename(id, it) } }, onDismiss = { renaming = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.playlist_delete)) },
            text = { Text(stringResource(R.string.playlist_delete_body, name)) },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    scope.launch {
                        playlists.delete(id)
                        deleted = true
                    }
                }) { Text(stringResource(R.string.playlist_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** A video in the user's playlist, with a menu to move it or take it out. */
@Composable
private fun PlaylistRow(
    row: PlaylistVideo,
    onClick: () -> Unit,
    onTop: (() -> Unit)?,
    onUp: (() -> Unit)?,
    onDown: (() -> Unit)?,
    onBottom: (() -> Unit)?,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menu by remember { mutableStateOf(false) }
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(Modifier.width(140.dp).aspectRatio(16f / 9f)) {
            Thumbnail(row.thumbnailUrl)
            formatDuration(row.durationSeconds).ifEmpty { null }?.let { Badge(it, live = false, modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp)) }
            WatchedBar(LocalWatched.current[row.videoId] ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
        Column(Modifier.weight(1f)) {
            Text(row.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(row.channelName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.more)) }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                onTop?.let { DropdownMenuItem(text = { Text(stringResource(R.string.move_top)) }, onClick = { menu = false; it() }) }
                onUp?.let { DropdownMenuItem(text = { Text(stringResource(R.string.move_up)) }, onClick = { menu = false; it() }) }
                onDown?.let { DropdownMenuItem(text = { Text(stringResource(R.string.move_down)) }, onClick = { menu = false; it() }) }
                onBottom?.let { DropdownMenuItem(text = { Text(stringResource(R.string.move_bottom)) }, onClick = { menu = false; it() }) }
                DropdownMenuItem(text = { Text(stringResource(R.string.playlist_remove)) }, onClick = { menu = false; onRemove() })
            }
        }
    }
}
