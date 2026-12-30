package app.tube.siphon.extract

/**
 * Everything the app asks of YouTube. The screens and the feed refresher only use this, never
 * NewPipe Extractor directly, so the extractor can be updated (or a different one used for
 * part of the job) without touching them. Every call runs off the main thread and throws a
 * [SourceException] when it fails.
 */
interface VideoSource {
    /** Search results for [query], first part. */
    suspend fun search(query: String, filter: SearchFilter): Results<ListItem>

    /** The next part of a search started with [search]. */
    suspend fun moreSearch(query: String, filter: SearchFilter, page: NextPage): Results<ListItem>

    /** YouTube's completions for what's been typed so far. */
    suspend fun suggestions(query: String): List<String>

    /** A channel's header and tabs. */
    suspend fun channel(url: String): Channel

    /** The contents of one channel tab; pass [page] to carry on. */
    suspend fun channelTab(tab: ChannelTab, page: NextPage? = null): Results<ListItem>

    /**
     * A channel's latest uploads from its RSS feed: about the newest 15, quick to fetch and
     * rarely affected by YouTube's changes, so the subscription feed uses this. RSS doesn't
     * give durations, so [Video.durationSeconds] is -1.
     */
    suspend fun latestUploads(channelUrl: String): List<Video>

    /**
     * The newest videos on a channel's Videos tab (about 30, Shorts and live streams not
     * included), by the channel's "UC…" id, in one request. Unlike [latestUploads], these come
     * with their lengths, so the feed uses this to fill them in.
     */
    suspend fun channelVideos(channelId: String): List<Video>

    /** The newest Shorts on a channel's Shorts tab, by its "UC…" id, in one request. */
    suspend fun channelShorts(channelId: String): List<Video>

    /** One of YouTube's public lists ([Kiosk]); pass [page] to carry on. */
    suspend fun kiosk(kiosk: Kiosk, page: NextPage? = null): Results<ListItem>

    /** A YouTube playlist's page, with the first part of its videos. */
    suspend fun playlist(url: String): PlaylistPage

    /** A later part of a playlist's videos. */
    suspend fun morePlaylist(url: String, page: NextPage): Results<Video>

    /** A video's details and ways to play it. */
    suspend fun video(url: String): VideoDetails

    /** A video's comments; pass [page] to carry on. */
    suspend fun comments(videoUrl: String, page: NextPage? = null): Results<Comment>

    /** Replies to a comment, from its [Comment.replies] (or a later part of them). */
    suspend fun replies(videoUrl: String, page: NextPage): Results<Comment>

    /**
     * Forgets anything kept about the video at [url] (see [CachingVideoSource]), so the next
     * [video] asks YouTube again: for fresh stream addresses. Nothing to do where nothing is kept.
     */
    fun forget(url: String) {}

    /** Forgets anything kept of a public list, so the next [kiosk] asks YouTube again. */
    fun forget(kiosk: Kiosk) {}
}

/** Why a [VideoSource] call failed, in terms a screen can explain to the user. */
sealed class SourceException(message: String, cause: Throwable?) : Exception(message, cause) {
    /** No connection, or the connection dropped. Trying again later may work. */
    class Offline(cause: Throwable) : SourceException("No connection", cause)

    /** YouTube wants to check the user is a person (a captcha, or "confirm you're not a bot"). */
    class Blocked(cause: Throwable) : SourceException("YouTube is blocking requests for now", cause)

    /** The video or channel exists but can't be watched: private, age-restricted, region-locked, paid or removed. */
    class Unavailable(val reason: String, cause: Throwable) : SourceException(reason, cause)

    /** The page couldn't be read, usually because YouTube changed it; an extractor update fixes this. */
    class Broken(cause: Throwable) : SourceException("Couldn't read YouTube's page", cause)
}
