package app.tube.siphon.ui.home

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.tube.siphon.data.ListCache
import app.tube.siphon.data.CachedList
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

/** How many recently watched videos are looked at, for Continue watching and what to leave out of "For you". */
private const val HISTORY_LOOKED_AT = 50

/** "For you" is made again when Home opens if it's older than this (pulling down always does). */
private const val FRESH_FOR_MS = 3 * 60 * 60 * 1000L

/** A video's saved Up next list is used for "For you" for this long before being fetched again. */
private const val RELATED_FRESH_MS = 24 * 60 * 60 * 1000L

/** A public list is fetched again when shown if it's older than this (pulling down always does). */
private const val KIOSK_FRESH_MS = 30 * 60 * 1000L

/** How many videos' Up next lists are kept on the phone. */
private const val RELATED_KEPT = 40

/** One of YouTube's public lists as Home shows it: what's loaded, loading, and why it failed. */
@Stable
class KioskList(val kiosk: Kiosk) {
    /** Entries so far. */
    var items: List<ListItem> by mutableStateOf(emptyList())
        internal set

    /** The first part is being fetched, whether or not there are entries to show meanwhile. */
    var refreshing by mutableStateOf(false)
        internal set

    /** The first part is loading, with nothing to show yet. */
    var loading by mutableStateOf(false)
        internal set

    /** A further part is loading. */
    var loadingMore by mutableStateOf(false)
        internal set

    /** Why the last load failed, or null. */
    var error: SourceException? by mutableStateOf(null)
        internal set

    internal var next: NextPage? = null
    internal var loadedAt = 0L
}

/**
 * What Home shows, kept while the app runs so switching tabs doesn't load it again: videos to
 * continue, "For you" (made from the Up next lists of the last few videos watched; see
 * [mixSuggestions]), and YouTube's public lists, each loaded when it's chosen and
 * again once it's old.
 *
 * What was shown is also kept on the phone ([ListCache]), so on the next launch Home shows it at
 * once instead of an empty page: "For you" isn't made again for [FRESH_FOR_MS] (pull down to
 * make it now), the Up next lists it's made from are reused for a day, and a public list shows
 * its saved entries while the fresh ones load.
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
    private val cache = ListCache(app.cacheDir)
    private val restored = scope.launch(Dispatchers.IO) { restore() }

    /** Puts back what was saved last time, where nothing newer is shown yet. */
    private fun restore() {
        cache.read("for-you")?.let { saved ->
            if (forYou.isEmpty()) {
                forYou = saved.items.filterIsInstance<Video>()
                madeAt = saved.savedAt
            }
        }
        kiosks.values.forEach { list ->
            cache.read("kiosk-${list.kiosk.name}")?.let { saved -> if (list.items.isEmpty()) list.items = saved.items }
        }
        val now = System.currentTimeMillis()
        cache.readRelated().forEach { (url, saved) ->
            if (now - saved.savedAt < RELATED_FRESH_MS) app.relatedCache.putIfAbsent(url, saved.items)
        }
    }

    /** Keeps Continue watching in step with the history for as long as it's collected. */
    suspend fun followHistory() {
        app.database.history().observeRecent(HISTORY_LOOKED_AT).collect { history ->
            continuing = continueWatching(history)
            hasHistory = history.isNotEmpty()
        }
    }

    /**
     * Makes "For you", unless it's recent (or [force]). A video whose Up next list can't be fetched
     * now counts with the one from before, and if that leaves nothing, what's shown stays.
     */
    fun refreshForYou(force: Boolean = false) {
        if (loadingForYou) return
        scope.launch {
            restored.join()
            val history = app.database.history().recent(HISTORY_LOOKED_AT)
            if (loadingForYou || (!force && System.currentTimeMillis() - madeAt < FRESH_FOR_MS && forYou.isNotEmpty())) return@launch
            loadingForYou = true
            try {
                val gate = Semaphore(3)
                // Up next lists fetched now (pulling down fetches them all again), to keep.
                val fetched = java.util.concurrent.ConcurrentHashMap<String, List<ListItem>>()
                val failed = java.util.concurrent.atomic.AtomicBoolean(false)
                val lists = history.take(FROM_RECENT).map { entry ->
                    async {
                        gate.withPermit {
                            app.relatedCache[entry.url]?.takeIf { !force } ?: try {
                                app.source.video(entry.url).related.also {
                                    app.relatedCache[entry.url] = it
                                    fetched[entry.url] = it
                                }
                            } catch (_: SourceException) {
                                failed.set(true)
                                app.relatedCache[entry.url].orEmpty()
                            }
                        }
                    }
                }.awaitAll()
                val watched = history.filter { it.finished }.mapTo(HashSet()) { it.videoId }
                val hidden = app.notInterested.current()
                val made = mixSuggestions(lists.map { list -> list.filterIsInstance<Video>().filterNot(hidden::hides) }, watched)
                if (failed.get() && made.isEmpty()) return@launch
                forYou = made
                madeAt = System.currentTimeMillis()
                save(fetched)
            } finally {
                loadingForYou = false
            }
        }
    }

    /** Keeps "For you" and the Up next lists it came from ([fresh], by video) on the phone. */
    private suspend fun save(fresh: Map<String, List<ListItem>>) = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache.write("for-you", forYou)
        val kept = cache.readRelated().filterValues { now - it.savedAt < RELATED_FRESH_MS } +
            fresh.filterValues { it.isNotEmpty() }.mapValues { (_, items) -> CachedList(now, items) }
        cache.writeRelated(kept.entries.sortedByDescending { it.value.savedAt }.take(RELATED_KEPT).associate { it.key to it.value })
    }

    /**
     * Loads a public list's first part when it's shown, unless it's recent and didn't fail (or
     * [force]). The entries it already has, if any, show while it loads.
     */
    fun open(list: KioskList, force: Boolean = false) {
        if (list.refreshing) return
        if (!force && list.error == null && System.currentTimeMillis() - list.loadedAt < KIOSK_FRESH_MS) return
        list.refreshing = true
        list.error = null
        if (force) app.source.forget(list.kiosk)
        scope.launch {
            restored.join()
            list.loading = list.items.isEmpty()
            try {
                val part = app.source.kiosk(list.kiosk)
                list.items = part.items.distinctBy { it.url }
                list.next = part.next
                list.loadedAt = System.currentTimeMillis()
                withContext(Dispatchers.IO) { cache.write("kiosk-${list.kiosk.name}", list.items) }
            } catch (e: SourceException) {
                list.error = e
            } finally {
                list.loading = false
                list.refreshing = false
            }
        }
    }

    /** Tries a public list again after a failure: from the start if that's what failed, otherwise the next part. */
    fun retry(list: KioskList) {
        if (list.next == null) open(list) else loadMore(list)
    }

    /** Loads the next part of a public list. */
    fun loadMore(list: KioskList) {
        val page = list.next ?: return
        if (list.refreshing || list.loadingMore) return
        list.loadingMore = true
        list.error = null
        scope.launch {
            try {
                val part = app.source.kiosk(list.kiosk, page)
                // The list was fetched afresh meanwhile; this carries on the old one.
                if (list.next !== page) return@launch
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
