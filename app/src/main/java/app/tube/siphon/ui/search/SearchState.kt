package app.tube.siphon.ui.search

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tube.siphon.data.PastSearch
import app.tube.siphon.data.SearchDao
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.NextPage
import app.tube.siphon.extract.SearchFilter
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.VideoSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * The results side of the search screen: runs a search, loads more as the list is scrolled,
 * and remembers the search in the user's history. Lives as long as the search screen; a new
 * search cancels one still loading, so results never arrive out of order.
 */
@Stable
class SearchState(
    private val source: VideoSource,
    private val history: SearchDao,
    private val scope: CoroutineScope,
) {
    /** The search the results are for, or null before the first one. */
    var current: Pair<String, SearchFilter>? by mutableStateOf(null)
        private set

    /** Results so far, in YouTube's order, without repeats. */
    var results: List<ListItem> by mutableStateOf(emptyList())
        private set

    /** The first part of the results is loading. */
    var loading by mutableStateOf(false)
        private set

    /** A further part is loading, at the end of the list. */
    var loadingMore by mutableStateOf(false)
        private set

    /** Why the last load failed, or null. A failure loading more keeps the results already shown. */
    var error: SourceException? by mutableStateOf(null)
        private set

    private var next: NextPage? = null
    private var job: Job? = null

    // Counts searches, so one that's been replaced doesn't report the new one as finished.
    private var turn = 0

    /** Whether there are more results to load. */
    val hasMore: Boolean get() = next != null

    /** Searches for [query] with [filter], replacing any results, and saves it to the history. */
    fun search(query: String, filter: SearchFilter) {
        val text = query.trim()
        if (text.isEmpty()) return
        job?.cancel()
        current = text to filter
        results = emptyList()
        next = null
        error = null
        loading = true
        loadingMore = false
        val mine = ++turn
        job = scope.launch {
            history.upsert(PastSearch(text, System.currentTimeMillis()))
            try {
                val part = source.search(text, filter)
                results = part.items.distinctBy { it.url }
                next = part.next
            } catch (e: SourceException) {
                error = e
            } finally {
                if (mine == turn) loading = false
            }
        }
    }

    /** Loads the next part of the results, if there is one and nothing is loading. */
    fun loadMore() {
        val (text, filter) = current ?: return
        val page = next ?: return
        if (loading || loadingMore) return
        loadingMore = true
        error = null
        val mine = turn
        job = scope.launch {
            try {
                val part = source.moreSearch(text, filter, page)
                val seen = results.mapTo(HashSet()) { it.url }
                results = results + part.items.filter { seen.add(it.url) }
                next = part.next
            } catch (e: SourceException) {
                error = e
            } finally {
                if (mine == turn) loadingMore = false
            }
        }
    }

    /** Tries again after a failure: the whole search if nothing loaded, otherwise the next part. */
    fun retry() {
        val (text, filter) = current ?: return
        if (results.isEmpty()) search(text, filter) else loadMore()
    }
}
