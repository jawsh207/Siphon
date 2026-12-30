package app.tube.siphon.ui.video

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tube.siphon.extract.Comment
import app.tube.siphon.extract.NextPage
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.VideoDetails
import app.tube.siphon.extract.VideoSource
import app.tube.siphon.extract.VoteCounts
import app.tube.siphon.extract.VoteSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * A list of comments (a video's, or one comment's replies) that loads in parts: what's loaded,
 * whether more is loading, and why the last load failed.
 */
@Stable
class CommentList(private val scope: CoroutineScope, private val load: suspend (NextPage?) -> Pair<List<Comment>, NextPage?>) {
    /** Comments so far. */
    var items: List<Comment> by mutableStateOf(emptyList())
        private set

    /** The first part is loading. */
    var loading by mutableStateOf(false)
        private set

    /** A further part is loading. */
    var loadingMore by mutableStateOf(false)
        private set

    /** Why the last load failed, or null. */
    var error: SourceException? by mutableStateOf(null)
        private set

    /** Whether the first part has been asked for. */
    var started by mutableStateOf(false)
        private set

    private var next: NextPage? = null

    /** Whether there are more to load. */
    val hasMore: Boolean get() = next != null

    /** Loads the first part, once. */
    fun start() {
        if (started) return
        started = true
        loading = true
        error = null
        scope.launch {
            try {
                val (part, nextPage) = load(null)
                items = part.distinctBy { it.id.ifEmpty { it } }
                next = nextPage
            } catch (e: SourceException) {
                error = e
            } finally {
                loading = false
            }
        }
    }

    /** Loads the next part, if there is one and nothing is loading. */
    fun loadMore() {
        val page = next ?: return
        if (loading || loadingMore) return
        loadingMore = true
        error = null
        scope.launch {
            try {
                val (part, nextPage) = load(page)
                val seen = items.mapTo(HashSet()) { it.id }
                items = items + part.filter { it.id.isEmpty() || seen.add(it.id) }
                next = nextPage
            } catch (e: SourceException) {
                error = e
            } finally {
                loadingMore = false
            }
        }
    }

    /** Tries again after a failure. */
    fun retry() {
        if (items.isEmpty()) {
            started = false
            start()
        } else {
            loadMore()
        }
    }
}

/**
 * Everything on a video's page apart from the player: its details (with ways to play it), likes
 * and dislikes from Return YouTube Dislike (null [votes] when turned off in Settings), and its
 * comments, which start loading with the page so
 * the first one can be shown under the description.
 */
@Stable
class VideoState(
    val url: String,
    private val source: VideoSource,
    private val votes: VoteSource?,
    private val scope: CoroutineScope,
) {
    /** The video's details, once loaded. */
    var details: VideoDetails? by mutableStateOf(null)
        private set

    /** Why the details failed to load, or null. */
    var error: SourceException? by mutableStateOf(null)
        private set

    /** Likes and dislikes, if Return YouTube Dislike knows the video. */
    var voteCounts: VoteCounts? by mutableStateOf(null)
        private set

    /** The video's comments. */
    val comments = CommentList(scope) { page ->
        val part = source.comments(url, page)
        part.items to part.next
    }

    /**
     * Loads the details, then the votes and comments; with [fresh], asks YouTube again rather
     * than using what was kept from a moment ago (for fresh stream addresses).
     */
    fun load(fresh: Boolean = false) {
        error = null
        if (fresh) source.forget(url)
        scope.launch {
            try {
                val loaded = source.video(url)
                details = loaded
                comments.start()
                voteCounts = votes?.votes(loaded.video.id)
            } catch (e: SourceException) {
                error = e
            }
        }
    }

    /** The replies to [comment], loaded when shown. */
    fun replies(comment: Comment): CommentList? {
        val first = comment.replies ?: return null
        return CommentList(scope) { page ->
            val part = source.replies(url, page ?: first)
            part.items to part.next
        }
    }
}
