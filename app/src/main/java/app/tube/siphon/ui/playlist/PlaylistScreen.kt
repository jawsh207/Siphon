package app.tube.siphon.ui.playlist

import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.LargeFlexibleTopAppBar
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.NextPage
import app.tube.siphon.extract.PlaylistPage
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.Video
import app.tube.siphon.player.QueuedVideo
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.VideoRow
import app.tube.siphon.ui.components.videoCountText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** A YouTube playlist as loaded so far: its page, its videos, and loading state. */
@Stable
class PlaylistState(private val url: String, private val app: SiphonApplication, private val scope: CoroutineScope) {
    /** The playlist's header, once loaded. */
    var page: PlaylistPage? by mutableStateOf(null)
        private set

    /** Its videos so far, each once even if the playlist repeats it. */
    var videos: List<Video> by mutableStateOf(emptyList())
        private set

    /** Loading the first part, or more. */
    var loading by mutableStateOf(false)
        private set

    /** Why the last load failed, or null. */
    var error: SourceException? by mutableStateOf(null)
        private set

    private var next: NextPage? = null

    /** Loads the playlist, or the next part of its videos. */
    fun load() {
        if (loading) return
        val more = page != null
        if (more && next == null) return
        loading = true
        error = null
        scope.launch {
            try {
                if (!more) {
                    val loaded = app.source.playlist(url)
                    page = loaded
                    videos = loaded.first.items.distinctBy { it.url }
                    next = loaded.first.next
                } else {
                    val part = app.source.morePlaylist(url, next!!)
                    val seen = videos.mapTo(HashSet()) { it.url }
                    videos = videos + part.items.filter { seen.add(it.url) }
                    next = part.next
                }
            } catch (e: SourceException) {
                error = e
            } finally {
                loading = false
            }
        }
    }
}

/**
 * A YouTube playlist's page: its picture, name, who made it (tap to open the channel) and how
 * many videos, Play all and Shuffle, then its videos, loading more near the end. Playing goes
 * through the videos loaded so far, in order or shuffled.
 */
@Composable
fun PlaylistScreen(url: String, app: SiphonApplication, onBack: () -> Unit, onOpenVideo: (String) -> Unit, onOpenChannel: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    val state = remember(url) { PlaylistState(url, app, scope) }
    LaunchedEffect(state) { state.load() }
    val list = rememberLazyListState()
    LaunchedEffect(list, state) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (state.page != null && last >= state.videos.size - 4 && state.error == null) state.load() }
    }
    val page = state.page
    // The name starts large and shrinks into the bar as the list scrolls up.
    val collapse = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(collapse.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(page?.name.orEmpty(), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                scrollBehavior = collapse,
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        val error = state.error
        when {
            page == null && error != null -> ErrorState(error, state::load, Modifier.padding(padding))
            page == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            else -> LazyColumn(Modifier.fillMaxSize().padding(padding), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
                item(key = "header") {
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.width(140.dp).aspectRatio(16f / 9f)) { Thumbnail(page.thumbnailUrl) }
                        Column(Modifier.weight(1f)) {
                            Text(page.name, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            page.channelName?.let { name ->
                                TextButton(onClick = { page.channelUrl?.let(onOpenChannel) }, contentPadding = PaddingValues(0.dp)) { Text(name) }
                            }
                            videoCountText(page.videoCount)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                    }
                }
                item(key = "play") {
                    val queued = state.videos.map { QueuedVideo(it.url, it.title) }
                    PlayButtons(
                        enabled = queued.isNotEmpty(),
                        onPlay = { playThrough(app, page.name, queued, shuffle = false, openVideo = onOpenVideo) },
                        onShuffle = { playThrough(app, page.name, queued, shuffle = true, openVideo = onOpenVideo) },
                    )
                }
                items(state.videos, key = { it.url }) { video -> VideoRow(video, onClick = { onOpenVideo(video.url) }, modifier = Modifier.animateItem()) }
                if (state.loading) item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
            }
        }
    }
}
