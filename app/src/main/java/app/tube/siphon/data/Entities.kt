package app.tube.siphon.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * The database's tables. Times are milliseconds since 1970 (UTC). Videos are keyed by their
 * 11-character id and channels by their "UC…" id, since both have many address forms. Each row
 * copies the title and thumbnail it needs, so lists show without going online.
 */

/** A channel the user subscribes to. [lastCheckedAt] is when its uploads were last fetched. */
@Entity(tableName = "subscriptions")
data class Subscription(
    @PrimaryKey val channelId: String,
    val url: String,
    val name: String,
    val avatarUrl: String?,
    val subscribedAt: Long,
    val lastCheckedAt: Long? = null,
)

/**
 * A video in the subscription feed. Removed with its channel when the user unsubscribes.
 * [durationSeconds] is -1 until known (the RSS feed doesn't give it); [viewCount] -1 likewise. [firstSeenAt] is when the
 * app first found it, which marks videos as new.
 */
@Entity(tableName = "feed", foreignKeys = [ForeignKey(Subscription::class, ["channelId"], ["channelId"], onDelete = ForeignKey.CASCADE)], indices = [Index("channelId"), Index("uploadedAt")])
data class FeedVideo(
    @PrimaryKey val videoId: String,
    val channelId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val uploadedAt: Long,
    val isShort: Boolean,
    val isLive: Boolean,
    val firstSeenAt: Long,
    @ColumnInfo(defaultValue = "-1") val viewCount: Long = -1,
)

/**
 * A watched video, one row per video however often it's watched. [positionMs] is where to
 * resume; [finished] marks videos watched to (nearly) the end, which start over instead.
 */
@Entity(tableName = "history", indices = [Index("lastWatchedAt")])
data class WatchEntry(
    @PrimaryKey val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val positionMs: Long,
    val finished: Boolean,
    val lastWatchedAt: Long,
)

/** How far one video was watched: the little of [WatchEntry] the bars on thumbnails need. */
data class WatchProgressRow(val videoId: String, val durationSeconds: Long, val positionMs: Long, val finished: Boolean)

/** A playlist the user made in the app (not a YouTube playlist). */
@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
)

/**
 * A video in one of the user's playlists, at [position] (0 first). The same video can be in a
 * playlist more than once, so rows have their own [id]. Removed with the playlist.
 */
@Entity(tableName = "playlist_videos", foreignKeys = [ForeignKey(Playlist::class, ["id"], ["playlistId"], onDelete = ForeignKey.CASCADE)], indices = [Index(value = ["playlistId", "position"])])
data class PlaylistVideo(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: Long,
    val position: Int,
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val addedAt: Long,
)

/** Something the user searched for, offered again under the search bar. */
@Entity(tableName = "searches", indices = [Index("searchedAt")])
data class PastSearch(
    @PrimaryKey val query: String,
    val searchedAt: Long,
)

/**
 * Something the user doesn't want suggested ([NotInterested]): a video, by its id, or a channel, by
 * [channelKeyOf]. [name] is its title or name, to list it in Settings.
 */
@Entity(tableName = "hidden")
data class HiddenItem(
    @PrimaryKey val key: String,
    val kind: String,
    val name: String,
    val hiddenAt: Long,
) {
    /** The kinds of thing hidden. */
    companion object {
        const val VIDEO = "video"
        const val CHANNEL = "channel"
    }
}

/** A group the user sorts subscribed channels into ([ChannelGroups]). */
@Entity(tableName = "channel_groups")
data class GroupRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

/** A channel in a group. Removed with the group, but kept when the channel is unsubscribed from. */
@Entity(tableName = "group_channels", primaryKeys = ["groupId", "channelId"], foreignKeys = [ForeignKey(GroupRow::class, ["id"], ["groupId"], onDelete = ForeignKey.CASCADE)])
data class GroupMember(val groupId: Long, val channelId: String)

/** A playlist with how many videos it holds and the first one's thumbnail, for the Library list. */
data class PlaylistSummaryRow(
    val id: Long,
    val name: String,
    val updatedAt: Long,
    val videoCount: Int,
    val thumbnailUrl: String?,
)
