package app.tube.siphon.ui.home

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.continueWatching
import app.tube.siphon.data.mixSuggestions
import app.tube.siphon.extract.Kiosk
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.NextPage
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.Video
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/** How many recently watched videos "For you" is built from. */
private const val FROM_RECENT = 5

/** "For you" is made again when opened if it's older than this. */
private const val FRESH_FOR_MS = 30 * 60 * 1000L

/** One of YouTube's public lists as Home shows it: what's loaded, loading, and why it failed. */
@Stable
class KioskList(val kiosk: Kiosk) {
    /** Entries so far. */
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

    internal var next: NextPage? = null
    internal var started = false
}

/**
 * What Home shows, kept while the app runs so switching tabs doesn't load it again: videos to
 * continue, "For you" (made from the Up next lists of the last few videos watched; see
 * [mixSuggestions]), and YouTube's public lists, each loaded the first time it's chosen.
 */
@Stable
class HomeState(private val app: SiphonApplication, private val scope: CoroutineScope) {
    /** Started but unfinished videos, most recent first. */
    var continuing: List<WatchEntry> by mutableStateOf(emptyList())
        private set

    /** "For you" suggestions. */
    var forYou: List<Video> by mutableStateOf(emptyList())
        private set

    /** "For you" is being made. */
    var loadingForYou by mutableStateOf(false)
        private set

    /** Whether there's any history to make "For you" from. */
    var hasHistory by mutableStateOf(true)
        private set

    /** The public lists, one per [Kiosk]. */
    val kiosks: Map<Kiosk, KioskList> = Kiosk.entries.associateWith(::KioskList)

    private var madeAt = 0L

    /** Makes "For you" and Continue watching, unless they're recent (or [force]). */
    fun refreshForYou(force: Boolean = false) {
        if (loadingForYou || (!force && System.currentTimeMillis() - madeAt < FRESH_FOR_MS)) return
        loadingForYou = true
        scope.launch {
            try {
                val history = app.database.history().recent(50)
                continuing = continueWatching(history)
                hasHistory = history.isNotEmpty()
                val gate = Semaphore(3)
                val lists = history.take(FROM_RECENT).map { entry ->
                    async {
                        gate.withPermit {
                            app.relatedCache[entry.url] ?: try {
                                app.source.video(entry.url).related.also { app.relatedCache[entry.url] = it }
                            } catch (_: SourceException) {
                                emptyList()
                            }
                        }
                    }
                }.awaitAll()
                val watched = history.filter { it.finished }.mapTo(HashSet()) { it.videoId }
                forYou = mixSuggestions(lists.map { it.filterIsInstance<Video>() }, watched)
                madeAt = System.currentTimeMillis()
            } finally {
                loadingForYou = false
            }
        }
    }

    /** Loads a public list's first part the first time it's shown (or again after a failure). */
    fun open(list: KioskList) {
        if (list.started && list.error == null) return
        list.started = true
        list.loading = true
        list.error = null
        scope.launch {
            try {
                val part = app.source.kiosk(list.kiosk)
                list.items = part.items.distinctBy { it.url }
                list.next = part.next
            } catch (e: SourceException) {
                list.error = e
            } finally {
                list.loading = false
            }
        }
    }

    /** Loads the next part of a public list. */
    fun loadMore(list: KioskList) {
        val page = list.next ?: return
        if (list.loading || list.loadingMore) return
        list.loadingMore = true
        scope.launch {
            try {
                val part = app.source.kiosk(list.kiosk, page)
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
}
