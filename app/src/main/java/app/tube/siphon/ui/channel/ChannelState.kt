package app.tube.siphon.ui.channel

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.extract.Channel
import app.tube.siphon.extract.ChannelTab
import app.tube.siphon.extract.ChannelTabKind
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.NextPage
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.VideoSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The tab kinds the channel page shows, in this order; anything else YouTube offers is left out. */
val SHOWN_TABS = listOf(ChannelTabKind.Videos, ChannelTabKind.Shorts, ChannelTabKind.Live, ChannelTabKind.Playlists)

/** One tab's list: what's loaded so far, whether more is loading, and why the last load failed. */
@Stable
class TabList(val tab: ChannelTab) {
    /** Entries so far, without repeats. */
    var items: List<ListItem> by mutableStateOf(emptyList())
        internal set

    /** The first part is loading. */
    var loading by mutableStateOf(false)
        internal set

    /** A further part is loading. */
    var loadingMore by mutableStateOf(false)
        internal set

    /** Why the last load failed, or null. */
    var error: SourceException? by mutableStateOf(null)
        internal set

    /** Whether the first part has been asked for (so switching tabs doesn't reload it). */
    var started = false
        internal set

    internal var next: NextPage? = null

    /** Whether there's more to load. */
    val hasMore: Boolean get() = next != null
}

/**
 * Loads a channel's page and its tabs' lists, each tab only once it's first shown. When the
 * user subscribes to the channel, its saved name and avatar are refreshed from the page.
 */
@Stable
class ChannelState(
    private val url: String,
    private val source: VideoSource,
    private val subscriptions: Subscriptions,
    private val scope: CoroutineScope,
) {
    /** The channel's header and tabs, once loaded. */
    var channel: Channel? by mutableStateOf(null)
        private set

    /** The page itself is loading. */
    var loading by mutableStateOf(false)
        private set

    /** Why the page failed to load, or null. */
    var error: SourceException? by mutableStateOf(null)
        private set

    /** The tabs shown, in [SHOWN_TABS] order. */
    var tabs: List<TabList> by mutableStateOf(emptyList())
        private set

    /** Loads (or reloads) the page, then the first tab. */
    fun load() {
        if (loading) return
        loading = true
        error = null
        scope.launch {
            try {
                val loaded = source.channel(url)
                channel = loaded
                tabs = SHOWN_TABS.mapNotNull { kind -> loaded.tabs.firstOrNull { it.kind == kind } }.map(::TabList)
                tabs.firstOrNull()?.let(::open)
                subscriptions.refreshDetails(loaded)
            } catch (e: SourceException) {
                error = e
            } finally {
                loading = false
            }
        }
    }

    /** Loads a tab's first part the first time it's shown. */
    fun open(list: TabList) {
        if (list.started) return
        list.started = true
        loadFirst(list)
    }

    /** Loads the next part of a tab's list, if there is one and nothing is loading. */
    fun loadMore(list: TabList) {
        val page = list.next ?: return
        if (list.loading || list.loadingMore) return
        list.loadingMore = true
        list.error = null
        scope.launch {
            try {
                val part = source.channelTab(list.tab, page)
                val seen = list.items.mapTo(HashSet()) { it.url }
                list.items = list.items + part.items.filter { seen.add(it.url) }
                list.next = part.next
            } catch (e: SourceException) {
                list.error = e
            } finally {
                list.loadingMore = false
            }
        }
    }

    /** Tries a tab again after a failure: from the start if nothing loaded, otherwise the next part. */
    fun retry(list: TabList) {
        if (list.items.isEmpty()) loadFirst(list) else loadMore(list)
    }

    private fun loadFirst(list: TabList) {
        list.loading = true
        list.error = null
        scope.launch {
            try {
                val part = source.channelTab(list.tab)
                list.items = part.items.distinctBy { it.url }
                list.next = part.next
            } catch (e: SourceException) {
                list.error = e
            } finally {
                list.loading = false
            }
        }
    }
}
