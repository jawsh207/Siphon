package app.tube.siphon.ui.feed

import app.tube.siphon.ui.components.WatchedBar
import app.tube.siphon.ui.components.LocalWatched
import app.tube.siphon.ui.components.rememberTopListState
import android.text.format.DateUtils
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.ChannelGroups
import app.tube.siphon.data.FeedDao
import app.tube.siphon.data.FeedPrefs
import app.tube.siphon.data.FeedRefresher
import app.tube.siphon.data.FeedResult
import app.tube.siphon.data.FeedSection
import app.tube.siphon.data.FeedVideo
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.data.formatDuration
import app.tube.siphon.data.groupFeed
import app.tube.siphon.data.toVideo
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.LocalOnTop
import app.tube.siphon.ui.components.Badge
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.Thumbnail
import app.tube.siphon.ui.components.viewsText
import app.tube.siphon.ui.subscriptions.GroupChips
import app.tube.siphon.ui.video.LocalVideoMenu
import app.tube.siphon.ui.video.VideoMenuTarget
import java.time.ZoneId
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** The feed refreshes by itself when opened if its last refresh is older than this. */
private const val STALE_AFTER_MS = 30 * 60 * 1000L

/** How many videos the feed shows at most; older ones stay saved until they age out. */
private const val FEED_LIMIT = 500

/**
 * The Feed tab: every subscribed channel's uploads from the last 90 days, newest first, under
 * Today, Yesterday, This week, This month and Older. Videos found since the feed was last looked
 * at are marked New. Pull down to refresh; it also refreshes by itself when opened (or come back to
 * from another app) if it hasn't
 * for half an hour (and in the background, see FeedWorker). Shorts are left out; they have their
 * own tab. With channel groups, chips across the top show one group's videos at a time. Each video
 * shows its channel, views and age; a long press opens its menu.
 */
@Composable
fun FeedTab(
    feed: FeedDao,
    refresher: FeedRefresher,
    prefs: FeedPrefs,
    subscriptions: Subscriptions,
    channelGroups: ChannelGroups,
    onOpen: (FeedVideo) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val messenger = LocalMessenger.current
    val resources = LocalContext.current.resources
    val groups by remember { channelGroups.observeAll() }.collectAsState(initial = emptyList())
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    // A group deleted while chosen counts as All.
    val group = groups.firstOrNull { it.id == groupId }
    val videosFlow = remember(group?.channelIds) { group?.let { feed.observeOf(it.channelIds.toList(), FEED_LIMIT) } ?: feed.observe(FEED_LIMIT) }
    val videos by videosFlow.collectAsState(initial = null)
    val subscriptionCount by remember { subscriptions.observeAll().map { it.size } }.collectAsState(initial = null)
    val progress by refresher.progress.collectAsState()
    // What counts as New is fixed while the tab is open; leaving it marks everything as seen.
    val seenBefore = remember { prefs.seenUntil }
    DisposableEffect(Unit) { onDispose { prefs.seenUntil = System.currentTimeMillis() } }

    fun report(result: FeedResult?) {
        result ?: return
        when {
            result.offline -> messenger.show(resources.getString(R.string.feed_offline))
            result.failed > 0 -> messenger.show(resources.getQuantityString(R.plurals.feed_failed, result.failed, result.failed))
        }
    }
    // Each time the app comes back with this tab open, too; what "today" is may have changed since.
    var cameBack by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        cameBack++
        scope.launch { report(refresher.refreshAllIfOlderThan(STALE_AFTER_MS)) }
    }

    val list = videos
    // What's been on screen here isn't news any more, so it isn't announced later. Not under a
    // video's page (in picture-in-picture too), where the feed is drawn but can't be seen.
    val onTop = LocalOnTop.current
    LaunchedEffect(list, onTop) { if (list != null && onTop) prefs.notifiedUntil = System.currentTimeMillis() }
    when {
        subscriptionCount == 0 -> EmptyState(
            Icons.Rounded.Subscriptions,
            stringResource(R.string.feed_no_subscriptions_title),
            stringResource(R.string.feed_no_subscriptions_body),
            modifier,
            action = { Button(onClick = onImport) { Text(stringResource(R.string.import_newpipe)) } },
        )
        list == null || subscriptionCount == null -> Box(modifier.fillMaxSize())
        else -> Column(modifier.fillMaxSize()) {
            if (groups.isNotEmpty()) GroupChips(groups, group, onSelect = { groupId = it?.id })
            PullToRefreshBox(
                isRefreshing = progress != null,
                onRefresh = { scope.launch { report(refresher.refreshAll()) } },
                modifier = Modifier.fillMaxSize(),
            ) {
                val now = remember(list, cameBack) { System.currentTimeMillis() }
                val zone = remember { ZoneId.systemDefault() }
                val sections = remember(list, now) { groupFeed(list, now, zone) { it.uploadedAt } }
                LazyColumn(Modifier.fillMaxSize(), state = rememberTopListState(), contentPadding = PaddingValues(bottom = 16.dp)) {
                    item(key = "top") {
                        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                            progress?.let { p ->
                                Text(
                                    stringResource(R.string.feed_checking, p.done, p.total),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                LinearWavyProgressIndicator(
                                    progress = { if (p.total == 0) 0f else p.done.toFloat() / p.total },
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                    if (list.isEmpty()) {
                        item(key = "empty") {
                            if (progress != null) {
                                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { LoadingIndicator() }
                            } else {
                                EmptyState(
                                    Icons.Rounded.VideoLibrary,
                                    stringResource(R.string.feed_empty_title),
                                    stringResource(if (group == null) R.string.feed_empty_body else R.string.feed_empty_group),
                                    Modifier.fillParentMaxHeight(),
                                )
                            }
                        }
                    }
                    sections.forEach { (section, items) ->
                        item(key = "section:${section.name}") { SectionHeader(stringResource(sectionLabel(section))) }
                        items(items, key = { it.videoId }) { video ->
                            FeedCard(video, isNew = video.firstSeenAt > seenBefore && seenBefore > 0, now = now, onClick = { onOpen(video) }, modifier = Modifier.animateItem())
                        }
                    }
                }
            }
        }
    }
}

/**
 * One video in the feed: a full-width thumbnail (with its length when known), then the
 * title, and "channel · 3 hours ago", with a New label for videos found since the feed was last
 * looked at.
 */
@Composable
private fun FeedCard(video: FeedVideo, isNew: Boolean, now: Long, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val menu = LocalVideoMenu.current
    val age = DateUtils.getRelativeTimeSpanString(video.uploadedAt, now, DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE)
    Column(
        modifier.fillMaxWidth().combinedClickable(
            onLongClickLabel = stringResource(R.string.more),
            onLongClick = { menu(VideoMenuTarget(video.toVideo(), suggested = false)) },
            onClick = onClick,
        ).padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f)) {
            Thumbnail(video.thumbnailUrl)
            val badge = when {
                video.isLive -> stringResource(R.string.live)
                else -> formatDuration(video.durationSeconds).ifEmpty { null }
            }
            if (badge != null) Badge(badge, live = video.isLive, modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp))
            WatchedBar(LocalWatched.current[video.videoId] ?: 0f, Modifier.align(Alignment.BottomCenter))
        }
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(video.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(video.channelName, viewsText(video.viewCount), age.toString()).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (isNew) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        stringResource(R.string.feed_new),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}

/** The heading for a date group. */
private fun sectionLabel(section: FeedSection): Int = when (section) {
    FeedSection.Today -> R.string.feed_today
    FeedSection.Yesterday -> R.string.feed_yesterday
    FeedSection.ThisWeek -> R.string.feed_this_week
    FeedSection.ThisMonth -> R.string.feed_this_month
    FeedSection.Older -> R.string.feed_older
}
