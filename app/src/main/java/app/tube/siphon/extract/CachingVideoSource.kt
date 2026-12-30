package app.tube.siphon.extract

import org.schabi.newpipe.extractor.linkhandler.ListLinkHandler

/**
 * A [VideoSource] that remembers recent answers for a while, so going back to something seen a
 * moment ago (reopening a video from the mini player, returning to a channel or a search) shows it
 * at once instead of downloading it all again. Kept in memory while the app runs, up to
 * [MAX_ENTRIES] answers, the least recently used going first.
 *
 * Only first parts are kept: later parts are asked for with a [NextPage] and are only wanted
 * once. How long an answer stays fresh depends on how fast it changes: a video's page (whose
 * stream addresses work for some hours) 30 minutes, comments 15, searches 10, channels,
 * playlists and public lists 30. The subscription feed's calls ([latestUploads],
 * [channelVideos], [channelShorts]) always go to YouTube, since they exist to find what's new.
 * [forget] drops a video's page, for when its stream addresses have stopped working.
 */
class CachingVideoSource(private val source: VideoSource, private val clock: () -> Long = System::currentTimeMillis) : VideoSource by source {
    private class Entry(val value: Any, val until: Long)

    private val entries = object : LinkedHashMap<String, Entry>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Entry>?) = size > MAX_ENTRIES
    }

    /** The answer kept under [key] if still fresh; otherwise [load]'s, kept for [freshFor] ms. */
    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> kept(key: String, freshFor: Long, load: suspend () -> T): T {
        synchronized(entries) { entries[key] }?.let { if (it.until > clock()) return it.value as T }
        val value = load()
        synchronized(entries) { entries[key] = Entry(value, clock() + freshFor) }
        return value
    }

    override suspend fun search(query: String, filter: SearchFilter) = kept("search:$filter:$query", 10 * MINUTE) { source.search(query, filter) }

    override suspend fun suggestions(query: String) = kept("suggest:$query", 10 * MINUTE) { source.suggestions(query) }

    override suspend fun channel(url: String) = kept("channel:$url", 30 * MINUTE) { source.channel(url) }

    override suspend fun channelTab(tab: ChannelTab, page: NextPage?) =
        if (page != null) source.channelTab(tab, page) else kept("tab:${tab.name}:${(tab.handle as? ListLinkHandler)?.url ?: System.identityHashCode(tab.handle)}", 30 * MINUTE) { source.channelTab(tab) }

    override suspend fun kiosk(kiosk: Kiosk, page: NextPage?) =
        if (page != null) source.kiosk(kiosk, page) else kept("kiosk:$kiosk", 30 * MINUTE) { source.kiosk(kiosk) }

    override suspend fun playlist(url: String) = kept("playlist:$url", 30 * MINUTE) { source.playlist(url) }

    override suspend fun video(url: String) = kept("video:$url", 30 * MINUTE) { source.video(url) }

    override suspend fun comments(videoUrl: String, page: NextPage?) =
        if (page != null) source.comments(videoUrl, page) else kept("comments:$videoUrl", 15 * MINUTE) { source.comments(videoUrl) }

    /** Drops what's kept for the video at [url], so the next [video] call asks YouTube again. */
    override fun forget(url: String) {
        synchronized(entries) {
            entries.remove("video:$url")
            entries.remove("comments:$url")
        }
    }

    /** Drops what's kept of [kiosk], so the next call for it asks YouTube again. */
    override fun forget(kiosk: Kiosk) {
        synchronized(entries) { entries.remove("kiosk:$kiosk") }
    }

    private companion object {
        const val MINUTE = 60_000L
        const val MAX_ENTRIES = 150
    }
}
