package app.tube.siphon.extract

import java.time.Instant

/*
 * The app's own picture of YouTube: plain Kotlin types the screens and the database use.
 * NewPipe Extractor's types stay inside this package (CI checks nothing outside it imports
 * them), so when an extractor release changes its API, only this package needs fixing.
 */

/** Something that can appear in a list of results: a video, a channel or a playlist. */
sealed interface ListItem {
    /** The item's YouTube address, which also identifies it. */
    val url: String
}

/**
 * A video as it appears in a list (search results, a channel, the feed, related videos).
 * Numbers YouTube didn't give are -1; [uploadedAt] is null when only [uploadedText] is known,
 * and approximate when it was worked out from words like "3 days ago".
 */
data class Video(
    override val url: String,
    val id: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val viewCount: Long,
    val uploadedAt: Instant?,
    val uploadedText: String?,
    val isShort: Boolean,
    val isLive: Boolean,
) : ListItem

/** A channel as it appears in search results. */
data class ChannelSummary(
    override val url: String,
    val name: String,
    val avatarUrl: String?,
    val subscriberCount: Long,
    val verified: Boolean,
) : ListItem

/** A playlist as it appears in search results or on a channel's Playlists tab. */
data class PlaylistSummary(
    override val url: String,
    val name: String,
    val thumbnailUrl: String?,
    val channelName: String?,
    val videoCount: Long,
) : ListItem

/**
 * Where to carry on a list from. Opaque to the screens: they only hand it back to the
 * [VideoSource] call that gave it out, to load the next part.
 */
class NextPage internal constructor(internal val value: Any)

/** One part of a long list, and where the next part starts (null at the end). */
data class Results<T>(val items: List<T>, val next: NextPage?)

/** The kinds of channel tab the app shows; [Other] covers anything YouTube adds later. */
enum class ChannelTabKind { Videos, Shorts, Live, Playlists, Other }

/** One tab of a channel. [handle] is the extractor's address for it, kept opaque. */
class ChannelTab internal constructor(val kind: ChannelTabKind, val name: String, internal val handle: Any)

/** A channel's page: its header and the tabs it has. */
data class Channel(
    val url: String,
    val id: String,
    val name: String,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val description: String,
    val subscriberCount: Long,
    val verified: Boolean,
    val tabs: List<ChannelTab>,
)

/**
 * A YouTube playlist's page: its name, who made it, its picture and size, and the first part of
 * its videos ([first].next carries on).
 */
data class PlaylistPage(
    val url: String,
    val name: String,
    val channelName: String?,
    val channelUrl: String?,
    val thumbnailUrl: String?,
    val videoCount: Long,
    val first: Results<Video>,
)

/** YouTube's public lists that need no account: what's trending in a few areas, and live now. */
enum class Kiosk { Music, Gaming, Podcasts, Movies, Live }

/** What sort of search to run, matching YouTube's own search filters. */
enum class SearchFilter { All, Videos, Channels, Playlists }

/** What an audio track is: the video's own sound, a dub in another language, or a described version. */
enum class AudioKind { Original, Dubbed, Descriptive, Other }

/**
 * One way to play a video. [height] is 0 for audio. Video-only and audio-only streams are
 * combined by the player; [isVideoOnly] marks the former. For audio, [audioKind] and
 * [audioLanguage] tell a video's own sound from dubs (null when YouTube gives one track only).
 * [dashManifest] describes the file as a DASH stream, which is how the player fetches YouTube's
 * separate video and audio files: in small pieces, as YouTube's servers require.
 */
data class StreamOption(
    val url: String,
    val mimeType: String?,
    val height: Int,
    val fps: Int,
    val bitrate: Int,
    val codec: String?,
    val isVideoOnly: Boolean,
    val isAudioOnly: Boolean,
    val label: String,
    val audioKind: AudioKind? = null,
    val audioLanguage: String? = null,
    val dashManifest: String? = null,
    val width: Int = 0,
) {
    /**
     * The quality as people name it ("1080p"): the shorter side, so an upright video such as a
     * Short counts as 1080p rather than 1920p. Just [height] when the width isn't known.
     */
    val quality: Int get() = if (width > 0 && height > 0) minOf(width, height) else height
}

/**
 * Everything needed to play a video. YouTube offers adaptive manifests ([dashMpdUrl] for
 * ordinary videos, [hlsUrl] for live ones) as well as separate streams.
 */
data class Streams(
    val dashMpdUrl: String?,
    val hlsUrl: String?,
    val muxed: List<StreamOption>,
    val videoOnly: List<StreamOption>,
    val audio: List<StreamOption>,
)

/**
 * A caption track: where to fetch it (in YouTube's json3 form), its language tag ("en", "pt-BR"), the name
 * YouTube gives it, and whether YouTube's speech recognition made it.
 */
data class Caption(val url: String, val language: String, val label: String, val autoGenerated: Boolean)

/** A chapter of a video: its title, where it starts, and a still from it when YouTube gives one. */
data class Chapter(val title: String, val startSeconds: Int, val thumbnailUrl: String? = null)

/**
 * A video's own page: details, ways to play it, chapters and related videos. [likeCount] is -1
 * when the uploader hides it. YouTube no longer gives dislikes; see [VoteCounts].
 */
data class VideoDetails(
    val video: Video,
    val description: String,
    val descriptionIsHtml: Boolean,
    val likeCount: Long,
    val channelAvatarUrl: String?,
    val channelSubscriberCount: Long,
    val streams: Streams,
    val chapters: List<Chapter>,
    val captions: List<Caption>,
    val related: List<ListItem>,
    val startPositionSeconds: Long,
)

/** A comment, or a reply to one. [replies] is null when there are none to load. */
data class Comment(
    val id: String,
    val author: String,
    val authorUrl: String?,
    val authorAvatarUrl: String?,
    val text: String,
    val textIsHtml: Boolean,
    val likeCount: Int,
    val publishedText: String?,
    val pinned: Boolean,
    val heartedByCreator: Boolean,
    val byChannelOwner: Boolean,
    val replyCount: Int,
    val replies: NextPage?,
)

/**
 * Likes and dislikes for a video from Return YouTube Dislike, a community service: YouTube stopped
 * showing dislikes in 2021, so these are estimates from its archive and its users' votes. -1 when
 * not known.
 */
data class VoteCounts(val likes: Long, val dislikes: Long)
