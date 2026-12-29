package app.tube.siphon.ui.shorts

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.ListCache
import app.tube.siphon.data.ShortsChannel
import app.tube.siphon.data.mixShorts
import app.tube.siphon.data.shortsChannels
import app.tube.siphon.data.toVideo
import app.tube.siphon.extract.Kiosk
import app.tube.siphon.extract.SearchFilter
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.Video
import app.tube.siphon.ui.home.HomeState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** The tab is made again when opened if it's older than this (pulling down always does). */
private const val FRESH_FOR_MS = 3 * 60 * 60 * 1000L

/** How many Shorts from subscriptions the tab draws on at most. */
private const val OWN_LIMIT = 300

/** How many Shorts from subscriptions go into each part of the list. */
private const val OWN_PER_PART = 12

/** How many other channels are asked at once for each part of the list. */
private const val CHANNELS_PER_PART = 4

/** How many of a channel's newest Shorts are used. */
private const val PER_CHANNEL = 6

/** A part of the list is made of at least this many Shorts, if there are that many left. */
private const val PART_MIN = 12

/** How many watched videos are looked at, for their channels and to leave out Shorts already seen. */
private const val HISTORY_LOOKED_AT = 200

/** How many Shorts are kept on the phone for the next launch. */
private const val KEPT = 60

/**
 * What the Shorts tab and its viewer show, kept while the app runs: Shorts from subscribed
 * channels (from the feed), mixed with Shorts from channels the user doesn't subscribe to
 * ([mixShorts]). YouTube gives no Shorts recommendations without an account, so those channels
 * are the ones behind recently watched videos and Home's suggestions; once they're used up (or
 * nothing has been watched yet), channels from a search for "#shorts" and YouTube's public lists.
 *
 * The first Shorts are also kept on the phone ([ListCache]), so the next launch shows them at once.
 */
@Stable
class ShortsState(private val app: SiphonApplication, private val home: HomeState, private val scope: CoroutineScope) {
    /** The Shorts so far. */
    var items: List<Video> by mutableStateOf(emptyList())
        private set

    /** The list is being made (again). */
    var loading by mutableStateOf(false)
        private set

    /** A further part is loading. */
    var loadingMore by mutableStateOf(false)
        private set

    /** Why the last load failed, or null. */
    var error: SourceException? by mutableStateOf(null)
        private set

    /** Nothing more to load until the list is made again. */
    var ended by mutableStateOf(false)
        private set

    private var madeAt = 0L
    private var supply: Supply? = null
    private val working = Mutex()
    private val cache = ListCache(app.cacheDir)
    private val restored = scope.launch(Dispatchers.IO) {
        cache.read("shorts")?.let { saved ->
            items = saved.items.filterIsInstance<Video>()
            madeAt = saved.savedAt
        }
    }

    /** What the rest of the list is made from. */
    private class Supply(
        val own: ArrayDeque<Video>,
        val channels: ArrayDeque<ShortsChannel>,
        /** Channels used or waiting, and subscribed ones: not to be added again. */
        val known: MutableSet<String>,
        /** Shorts already watched, or hidden. */
        val watched: Set<String>,
    ) {
        /** The channels to fall back on have been added. */
        var startersAdded = false
    }

    /**
     * Makes the list, unless it's recent and the feed hasn't refreshed since (or [force]). If
     * YouTube can't be reached, a list that's already there stays.
     */
    fun refresh(force: Boolean = false) {
        scope.launch {
            restored.join()
            val now = System.currentTimeMillis()
            val fresh = now - madeAt < FRESH_FOR_MS && app.feedPrefs.lastRefreshedAt <= madeAt
            if (!force && fresh && items.isNotEmpty()) return@launch
            if (!working.tryLock()) return@launch
            try {
                loading = true
                error = null
                val made = newSupply()
                val (part, failure) = nextPart(made, emptySet())
                if (failure != null && items.isNotEmpty()) return@launch
                items = part
                supply = made
                error = failure
                ended = failure == null && made.isUsedUp()
                if (failure == null) {
                    madeAt = now
                    withContext(Dispatchers.IO) { cache.write("shorts", part.take(KEPT)) }
                }
            } finally {
                loading = false
                working.unlock()
            }
        }
    }

    /** Adds the next part of the list. */
    fun loadMore() {
        if (ended) return
        scope.launch {
            restored.join()
            if (items.isEmpty() || !working.tryLock()) return@launch
            try {
                loadingMore = true
                error = null
                // None yet when the list came from the last launch.
                val from = supply ?: newSupply().also { supply = it }
                val (part, failure) = nextPart(from, items.mapTo(HashSet()) { it.id })
                items = items + part
                error = failure
                ended = failure == null && from.isUsedUp()
            } finally {
                loadingMore = false
                working.unlock()
            }
        }
    }

    private fun Supply.isUsedUp() = own.isEmpty() && channels.isEmpty() && startersAdded

    /** Everything the list can be made from, as things are now; the channels in a new order each time. */
    private suspend fun newSupply(): Supply {
        val history = app.database.history().recent(HISTORY_LOOKED_AT)
        val hidden = app.notInterested.current()
        val known = app.database.subscriptions().all().mapTo(HashSet()) { it.channelId }
        known += hidden.channels
        val suggested = home.forYou + app.relatedCache.values.flatten().filterIsInstance<Video>()
        val channels = shortsChannels(history, suggested, known).shuffled()
        channels.forEach { known += it.id }
        return Supply(
            own = ArrayDeque(app.database.feed().shorts(OWN_LIMIT).map { it.toVideo() }.filterNot(hidden::hides)),
            channels = ArrayDeque(channels),
            known = known,
            watched = history.mapTo(HashSet(hidden.videos)) { it.videoId },
        )
    }

    /**
     * Takes the next part of the list out of [from], leaving out [shown], and why YouTube
     * couldn't be asked, if it couldn't: then the channels wait in [from] for another try, and
     * the part holds what there was from subscriptions.
     */
    private suspend fun nextPart(from: Supply, shown: Set<String>): Pair<List<Video>, SourceException?> {
        val own = ArrayList<Video>()
        while (own.size < OWN_PER_PART) {
            val short = from.own.removeFirstOrNull() ?: break
            if (short.id !in shown) own += short
        }
        val others = ArrayList<List<Video>>()
        var failure: SourceException? = null
        // Many channels have no Shorts, so keep asking until there's a screenful.
        while (failure == null && others.sumOf { it.size } < PART_MIN) {
            if (from.channels.isEmpty()) {
                if (from.startersAdded) break
                failure = addStarters(from)
                continue
            }
            val asked = List(minOf(CHANNELS_PER_PART, from.channels.size)) { from.channels.removeFirst() }
            val replies = coroutineScope { asked.map { async { shortsOf(it) } }.awaitAll() }
            if (replies.all { it.isFailure }) {
                asked.asReversed().forEach(from.channels::addFirst)
                failure = replies.first().exceptionOrNull() as SourceException
            } else {
                replies.forEach { reply ->
                    val new = reply.getOrDefault(emptyList()).filter { it.id !in shown && it.id !in from.watched }
                    if (new.isNotEmpty()) others += new.take(PER_CHANNEL)
                }
            }
        }
        return mixShorts(own, others, shown) to failure
    }

    /** A channel's newest Shorts. One that can't be read (removed, say) counts as having none. */
    private suspend fun shortsOf(channel: ShortsChannel): Result<List<Video>> = try {
        Result.success(
            app.source.channelShorts(channel.id).map { if (it.channelName.isEmpty()) it.copy(channelName = channel.name) else it },
        )
    } catch (_: SourceException.Unavailable) {
        Result.success(emptyList())
    } catch (_: SourceException.Broken) {
        Result.success(emptyList())
    } catch (e: SourceException) {
        Result.failure(e)
    }

    /**
     * Adds channels that don't depend on what's been watched: those behind a search for
     * "#shorts", and the gaming and podcast lists. Returns why, if none could be fetched.
     */
    private suspend fun addStarters(to: Supply): SourceException? {
        var failure: SourceException? = null
        var worked = false
        val found = ArrayList<Video>()
        val sources: List<suspend () -> List<Any>> = listOf(
            { app.source.search("#shorts", SearchFilter.Videos).items },
            { app.source.kiosk(Kiosk.Gaming).items },
            { app.source.kiosk(Kiosk.Podcasts).items },
        )
        for (load in sources) {
            try {
                found += load().filterIsInstance<Video>()
                worked = true
            } catch (e: SourceException) {
                failure = e
            }
        }
        if (!worked) return failure
        to.startersAdded = true
        val channels = shortsChannels(emptyList(), found, to.known)
        channels.forEach { to.known += it.id }
        to.channels.addAll(channels)
        return null
    }
}
