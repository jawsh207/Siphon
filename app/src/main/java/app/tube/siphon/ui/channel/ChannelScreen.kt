package app.tube.siphon.ui.channel

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.extract.Channel
import app.tube.siphon.extract.ChannelTabKind
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.VideoSource
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.components.Avatar
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.ListItemRow
import app.tube.siphon.ui.components.subscribersText
import coil3.compose.AsyncImage
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/**
 * A channel's page: banner, avatar, name, subscribers and a Subscribe button, then its
 * description (tap to expand) and tabs for Videos, Shorts, Live and Playlists. The tabs stay
 * pinned under the top bar while their list scrolls; each list loads more near its end.
 * Unsubscribing offers Undo.
 */
@Composable
fun ChannelScreen(
    url: String,
    source: VideoSource,
    subscriptions: Subscriptions,
    onBack: () -> Unit,
    onOpen: (ListItem) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember(url) { ChannelState(url, source, subscriptions, scope) }
    LaunchedEffect(state) { state.load() }
    val channel = state.channel
    val list = rememberLazyListState()
    // The name moves into the top bar once the header has scrolled away.
    val showTitle by remember { derivedStateOf { list.firstVisibleItemIndex > 0 } }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { if (showTitle && channel != null) Text(channel.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val error = state.error
        when {
            channel == null && error != null -> ErrorState(error, state::load, Modifier.padding(padding))
            channel == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { LoadingIndicator() }
            else -> ChannelContent(channel, state, subscriptions, list, onOpen, PaddingValues(top = padding.calculateTopPadding()))
        }
    }
}

/** The header, pinned tabs and the selected tab's list, as one scrolling list. */
@Composable
private fun ChannelContent(
    channel: Channel,
    state: ChannelState,
    subscriptions: Subscriptions,
    list: androidx.compose.foundation.lazy.LazyListState,
    onOpen: (ListItem) -> Unit,
    padding: PaddingValues,
) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val tabs = state.tabs
    val current = tabs.getOrNull(selected)
    LaunchedEffect(current) { current?.let(state::open) }

    // Load more of the shown tab a few rows before its end. The header and tab row come first.
    LaunchedEffect(list, current) {
        val tab = current ?: return@LaunchedEffect
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .distinctUntilChanged()
            .collect { last -> if (last >= tab.items.size + 2 - 5 && tab.error == null) state.loadMore(tab) }
    }

    // Padded rather than content-padded, so the pinned tabs stop under the top bar, not behind it.
    LazyColumn(Modifier.fillMaxSize().padding(padding), state = list, contentPadding = PaddingValues(bottom = 16.dp)) {
        item(key = "header") { Header(channel, subscriptions) }
        if (tabs.isNotEmpty()) {
            stickyHeader(key = "tabs") {
                PrimaryScrollableTabRow(
                    selectedTabIndex = selected,
                    edgePadding = 16.dp,
                    containerColor = MaterialTheme.colorScheme.background,
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Tab(
                            selected = index == selected,
                            onClick = { selected = index },
                            text = { Text(stringResource(tabLabel(tab.tab.kind))) },
                        )
                    }
                }
            }
        }
        when {
            current == null -> item(key = "none") {
                EmptyState(Icons.Rounded.VideoLibrary, stringResource(R.string.channel_empty_title), stringResource(R.string.channel_empty_body), Modifier.padding(top = 32.dp))
            }
            current.loading -> item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
            }
            current.error != null && current.items.isEmpty() -> item(key = "error") {
                ErrorState(current.error!!, { state.retry(current) }, Modifier.padding(top = 16.dp))
            }
            current.items.isEmpty() -> item(key = "empty") {
                EmptyState(Icons.Rounded.VideoLibrary, stringResource(R.string.channel_tab_empty_title), stringResource(R.string.channel_tab_empty_body), Modifier.padding(top = 32.dp))
            }
            else -> {
                items(current.items, key = { "${selected}:${it.url}" }) { item -> ListItemRow(item, onClick = { onOpen(item) }) }
                if (current.loadingMore) {
                    item(key = "more") { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { LoadingIndicator() } }
                } else if (current.error != null) {
                    item(key = "more-error") {
                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                            TextButton(onClick = { state.retry(current) }) { Text(stringResource(R.string.load_more_failed)) }
                        }
                    }
                }
            }
        }
    }
}

/** Banner, avatar, name, subscribers, Subscribe button and description. */
@Composable
private fun Header(channel: Channel, subscriptions: Subscriptions) {
    val scope = rememberCoroutineScope()
    // For Undo, which can be tapped after this page has closed.
    val app = LocalContext.current.applicationContext as SiphonApplication
    val messenger = LocalMessenger.current
    val subscribedFlow = remember(channel.id) { if (channel.id.isNotEmpty()) subscriptions.observeIsSubscribed(channel.id) else flowOf(false) }
    val subscribed by subscribedFlow.collectAsState(initial = false)
    val unsubscribedText = stringResource(R.string.unsubscribed, channel.name)
    val undo = stringResource(R.string.undo)
    var expanded by rememberSaveable { mutableStateOf(false) }

    Column {
        if (channel.bannerUrl != null) {
            AsyncImage(
                model = channel.bannerUrl,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).aspectRatio(6f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Avatar(channel.avatarUrl, channel.name, Modifier.size(72.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        channel.name,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (channel.verified) {
                        Icon(
                            Icons.Rounded.Verified,
                            stringResource(R.string.verified),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 6.dp).size(18.dp),
                        )
                    }
                }
                subscribersText(channel.subscriberCount)?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            if (subscribed) {
                FilledTonalButton(
                    onClick = {
                        scope.launch {
                            val removed = subscriptions.unsubscribe(channel.id) ?: return@launch
                            messenger.show(unsubscribedText, undo) { app.appScope.launch { subscriptions.restore(removed) } }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Check, null, Modifier.size(18.dp))
                    Text(stringResource(R.string.subscribed), Modifier.padding(start = 8.dp))
                }
            } else {
                Button(
                    onClick = { scope.launch { subscriptions.subscribe(channel) } },
                    enabled = channel.id.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.subscribe)) }
            }
        }
        if (channel.description.isNotBlank()) {
            Text(
                channel.description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = if (expanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }
                    .padding(horizontal = 16.dp, vertical = 12.dp).animateContentSize(),
            )
        }
    }
}

/** The label for a tab kind. */
private fun tabLabel(kind: ChannelTabKind): Int = when (kind) {
    ChannelTabKind.Videos -> R.string.channel_tab_videos
    ChannelTabKind.Shorts -> R.string.channel_tab_shorts
    ChannelTabKind.Live -> R.string.channel_tab_live
    ChannelTabKind.Playlists -> R.string.channel_tab_playlists
    ChannelTabKind.Other -> R.string.channel_tab_other
}
