package app.tube.siphon

import android.app.Application
import app.tube.siphon.data.SiphonDatabase
import app.tube.siphon.data.FeedPrefs
import app.tube.siphon.data.FeedRefresher
import app.tube.siphon.data.FeedWorker
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.data.Playlists
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import app.tube.siphon.extract.NewPipeSource
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.VideoSource
import app.tube.siphon.extract.SponsorSource
import app.tube.siphon.extract.VoteSource
import okhttp3.OkHttpClient
import app.tube.siphon.player.PlayerPrefs
import java.util.Locale

/**
 * Holds the app's long-lived pieces, made the first time they're needed: the [database] of
 * subscriptions, feed, history and playlists, [subscriptions] on top of it, the [source]
 * that reads YouTube and the [feedRefresher]. Starting the app also schedules the background
 * feed refresh and offers the icon's shortcuts. Screens reach them through [Application], so there's one of each however
 * many screens are open.
 */
class SiphonApplication : Application() {
    /** Everything the user keeps: subscriptions, the feed, history, playlists and searches. */
    val database: SiphonDatabase by lazy { SiphonDatabase.open(this) }

    /** Subscribing, unsubscribing, importing and exporting; new channels' uploads are fetched at once. */
    val subscriptions: Subscriptions by lazy {
        Subscriptions(database.subscriptions(), database.feed()) { added -> appScope.launch { feedRefresher.refreshChannels(added) } }
    }

    /** The user's own playlists. */
    val playlists: Playlists by lazy { Playlists(database.playlists()) }

    /** What the user doesn't want suggested. */
    val notInterested: app.tube.siphon.data.NotInterested by lazy { app.tube.siphon.data.NotInterested(database.hidden(), appScope) }

    /** Groups of subscribed channels, for the feed and the Subs tab. */
    val channelGroups: app.tube.siphon.data.ChannelGroups by lazy { app.tube.siphon.data.ChannelGroups(database.groups()) }

    /** The feed's settings and bookkeeping. */
    val feedPrefs: FeedPrefs by lazy { FeedPrefs(this) }

    /** Fills the feed from subscribed channels' uploads. */
    val feedRefresher: FeedRefresher by lazy { FeedRefresher(source, database.subscriptions(), database.feed(), feedPrefs) }

    /**
     * Up next lists of videos opened recently, by video address: Home's "For you" is made from
     * them, and autoplay picks the next video from them, without fetching the page again.
     */
    val relatedCache: MutableMap<String, List<ListItem>> = java.util.concurrent.ConcurrentHashMap()

    /**
     * The last time playback moved to another video by itself or from the notification: from which
     * video address to which. The video page follows it when it was showing the first.
     */
    val autoplayed = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)

    /** The playlist being played through, if any (see [app.tube.siphon.player.PlayQueue]). */
    val queue = kotlinx.coroutines.flow.MutableStateFlow<app.tube.siphon.player.PlayQueue?>(null)

    /** Goes to the next or previous video, for autoplay and the notification's buttons. */
    val skipper: app.tube.siphon.player.VideoSkipper by lazy { app.tube.siphon.player.VideoSkipper(this) }

    /** The sleep timer, if one is set (see PlaybackCare). */
    val sleepTimer = kotlinx.coroutines.flow.MutableStateFlow<app.tube.siphon.player.SleepTimer?>(null)

    /** Work that should finish even if the screen that started it closes, such as fetching a new subscription's uploads. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        FeedWorker.schedule(this, feedPrefs.refreshHours)
        Shortcut.offer(this)
    }

    /** What went wrong while playing, for Settings → Playback log. */
    val playbackLog: app.tube.siphon.data.PlaybackLog by lazy { app.tube.siphon.data.PlaybackLog(filesDir) }

    /** The app's one HTTP client, shared by the extractor, the player and Return YouTube Dislike. */
    val httpClient: OkHttpClient by lazy { NewPipeSource.httpClient(cacheDir) }

    /**
     * YouTube, read through NewPipe Extractor in the phone's language and country, with recent
     * answers kept for a while (CachingVideoSource) so going back to something doesn't download it again.
     */
    val source: VideoSource by lazy { app.tube.siphon.extract.CachingVideoSource(NewPipeSource.start(httpClient, Locale.getDefault())) }

    /** The player's remembered choices (quality). */
    val playerPrefs: PlayerPrefs by lazy { PlayerPrefs(this) }

    /** Likes and dislikes from Return YouTube Dislike. */
    val votes: VoteSource by lazy { VoteSource(httpClient) }

    /** Caption files, fetched one track at a time when the user turns captions on. */
    val captionSource: app.tube.siphon.extract.CaptionSource by lazy { app.tube.siphon.extract.CaptionSource(this, httpClient) }

    /** Videos saved for watching offline. */
    val downloads: app.tube.siphon.data.Downloads by lazy { app.tube.siphon.data.Downloads(this, appScope) }

    /** Where to skip in videos, from SponsorBlock. */
    val sponsors: SponsorSource by lazy { SponsorSource(httpClient) }

    /**
     * The parts to skip in the video that's loaded, from SponsorBlock: the video's id and its
     * parts. Filled in by PlaybackCare when a video starts; the player marks them on its seek bar.
     */
    val skipSegments = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, List<app.tube.siphon.extract.SkipSegment>>?>(null)

    /** Different each time the app's process starts, so a page can tell it's been brought back from an earlier one. */
    val run: String = java.util.UUID.randomUUID().toString()

    /** Each marked part as it's skipped automatically, with its video's id, for the app's screens to offer Undo. */
    val skipped = kotlinx.coroutines.flow.MutableSharedFlow<Pair<String, app.tube.siphon.extract.SkipSegment>>(extraBufferCapacity = 1)

    /** Going to the next (true) or previous video came to nothing, for the app's screens to say so. */
    val skipFailed = kotlinx.coroutines.flow.MutableSharedFlow<Boolean>(extraBufferCapacity = 1)
}
