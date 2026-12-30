package app.tube.siphon.data

import android.database.sqlite.SQLiteConstraintException
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.videoIdOf
import app.tube.siphon.extract.VideoSource
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

/** How far a refresh has got: [done] of [total] channels checked. */
data class FeedProgress(val done: Int, val total: Int)

/**
 * How a refresh went. [failed] channels couldn't be fetched; [offline] means every failure was
 * the phone having no connection, so there's nothing to report but that.
 */
data class FeedResult(val checked: Int, val failed: Int, val newVideos: Int, val offline: Boolean)

/** How many channels are fetched at once: quick, without looking like a flood to YouTube. */
private const val PARALLEL = 4

/**
 * Fills the feed from each subscribed channel's RSS feed (see [VideoSource.latestUploads]),
 * merging with what's saved ([mergeFeed]), with lengths from the channel's Videos tab and Shorts
 * recognised from its Shorts tab when RSS leaves them unknown, and dropping videos older than [FEED_KEEP_DAYS]. One
 * refresh runs at a time; asking for a full one while one runs waits for it instead of starting another.
 * Used by pull-to-refresh, by opening the app, by the background job (FeedWorker) and after
 * subscribing.
 */
class FeedRefresher(
    private val source: VideoSource,
    private val subscriptions: SubscriptionDao,
    private val feed: FeedDao,
    private val prefs: FeedPrefs,
) {
    private val lock = Mutex()
    private val avatarLock = Mutex()
    private val _progress = MutableStateFlow<FeedProgress?>(null)

    // How many full refreshes have finished, and how the last one went, for those who waited for it.
    @Volatile private var finished = 0
    private var lastResult: FeedResult? = null

    /** The refresh under way, or null when none is. */
    val progress: StateFlow<FeedProgress?> = _progress.asStateFlow()

    /**
     * Refreshes every subscribed channel, then fetches any missing channel pictures. If a full
     * refresh is already under way, waits for it and gives its result. One that got nowhere for
     * want of a connection doesn't count as the last refresh, so the feed tries again when next
     * opened.
     */
    suspend fun refreshAll(): FeedResult {
        val before = finished
        val result = lock.withLock {
            if (finished != before) lastResult?.let { return it }
            val result = refresh(subscriptions.all())
            if (!result.offline || result.failed < result.checked) prefs.lastRefreshedAt = System.currentTimeMillis()
            feed.deleteOlderThan(feedCutoff(System.currentTimeMillis()))
            lastResult = result
            finished++
            result
        }
        fillMissingAvatars(subscriptions.all())
        return result
    }

    /** Refreshes everything if the last full refresh is older than [maxAgeMillis]; otherwise nothing. */
    suspend fun refreshAllIfOlderThan(maxAgeMillis: Long): FeedResult? =
        if (System.currentTimeMillis() - prefs.lastRefreshedAt >= maxAgeMillis) refreshAll() else null

    /** Refreshes just these channels, such as ones just subscribed to or imported, then their pictures. */
    suspend fun refreshChannels(channels: List<Subscription>): FeedResult {
        val result = lock.withLock { refresh(channels) }
        fillMissingAvatars(channels)
        return result
    }

    /**
     * Fetches the picture of each of these channels that has none yet (imported channels arrive
     * without one; the RSS feed doesn't carry it), from the channel's page, a few at a time.
     * Channels that can't be fetched are left for next time. One fill runs at a time.
     */
    private suspend fun fillMissingAvatars(channels: List<Subscription>) = avatarLock.withLock {
        val missing = channels.filter { it.avatarUrl == null }.mapNotNull { subscriptions.get(it.channelId) }.filter { it.avatarUrl == null }
        if (missing.isEmpty()) return@withLock
        val gate = Semaphore(PARALLEL)
        coroutineScope {
            missing.forEach { sub ->
                launch {
                    gate.withPermit {
                        try {
                            val channel = source.channel(sub.url)
                            subscriptions.updateDetails(sub.channelId, channel.name.ifBlank { sub.name }, sub.url, channel.avatarUrl)
                        } catch (_: SourceException) {
                            // Tried again at the next refresh.
                        }
                    }
                }
            }
        }
    }

    private suspend fun refresh(channels: List<Subscription>): FeedResult {
        if (channels.isEmpty()) return FeedResult(0, 0, 0, offline = false)
        val gate = Semaphore(PARALLEL)
        val done = AtomicInteger(0)
        _progress.value = FeedProgress(0, channels.size)
        try {
            val outcomes = coroutineScope {
                channels.map { sub ->
                    async {
                        gate.withPermit {
                            val outcome = refreshOne(sub)
                            _progress.value = FeedProgress(done.incrementAndGet(), channels.size)
                            outcome
                        }
                    }
                }.awaitAll()
            }
            val failures = outcomes.filterIsInstance<Outcome.Failed>()
            return FeedResult(
                checked = channels.size,
                failed = failures.size,
                newVideos = outcomes.filterIsInstance<Outcome.Fetched>().sumOf { it.newVideos },
                offline = failures.isNotEmpty() && failures.all { it.error is SourceException.Offline },
            )
        } finally {
            _progress.value = null
        }
    }

    /** What happened to one channel. */
    private sealed interface Outcome {
        /** Fetched, with this many videos the feed didn't have. */
        data class Fetched(val newVideos: Int) : Outcome

        /** Couldn't be fetched. */
        data class Failed(val error: SourceException) : Outcome
    }

    private suspend fun refreshOne(sub: Subscription): Outcome = try {
        val now = System.currentTimeMillis()
        val fresh = source.latestUploads(sub.url)
        val existing = feed.forChannel(sub.channelId)
        val rows = mergeFeed(sub.channelId, existing, fresh, now)
        val known = existing.mapTo(HashSet()) { it.videoId }
        // RSS gives no lengths; one more request (the Videos tab) fills them in, only when
        // there's a video without one that isn't a Short (Shorts aren't on that tab).
        val withLengths = if (rows.any { it.durationSeconds < 0 && !it.isShort && !it.isLive }) {
            val tab = try {
                source.channelVideos(sub.channelId)
            } catch (_: SourceException) {
                emptyList()
            }
            fillDurations(rows, tab)
        } else {
            emptyList()
        }
        val changed = withLengths.associateBy { it.videoId }
        var merged = rows.map { changed[it.videoId] ?: it }
        // Uploads still without a length aren't on the Videos tab: usually Shorts, which RSS
        // doesn't mark. The Shorts tab (one more request) says which.
        if (merged.any { it.durationSeconds < 0 && !it.isShort && !it.isLive }) {
            val shorts = try {
                source.channelShorts(sub.channelId).mapNotNullTo(HashSet()) { videoIdOf(it.url) }
            } catch (_: SourceException) {
                emptySet()
            }
            merged = markShorts(merged, shorts)
        }
        feed.upsert(merged)
        subscriptions.markChecked(sub.channelId, now)
        Outcome.Fetched(rows.count { it.videoId !in known })
    } catch (e: SourceException) {
        Outcome.Failed(e)
    } catch (_: SQLiteConstraintException) {
        // Unsubscribed while its uploads were being fetched; its videos aren't wanted any more.
        Outcome.Fetched(0)
    }
}
