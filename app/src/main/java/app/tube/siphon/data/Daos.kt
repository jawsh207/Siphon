package app.tube.siphon.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Subscribing, unsubscribing and listing channels. */
@Dao
interface SubscriptionDao {
    /** Every subscription, by name, updating as they change. */
    @Query("SELECT * FROM subscriptions ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<Subscription>>

    /** Every subscription, once; the feed refresher walks this list. */
    @Query("SELECT * FROM subscriptions")
    suspend fun all(): List<Subscription>

    /** Whether the user subscribes to [channelId], updating as that changes. */
    @Query("SELECT EXISTS(SELECT 1 FROM subscriptions WHERE channelId = :channelId)")
    fun observeIsSubscribed(channelId: String): Flow<Boolean>

    /** Adds subscriptions, or updates their name and avatar if already there. */
    @Upsert
    suspend fun upsert(subscriptions: List<Subscription>)

    /**
     * Adds subscriptions that aren't there yet and leaves existing ones alone (keeping their
     * avatar and when they were subscribed to). Returns -1 for each one that was already there.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNew(subscriptions: List<Subscription>): List<Long>

    /** One subscription, or null if the user doesn't subscribe to [channelId]. */
    @Query("SELECT * FROM subscriptions WHERE channelId = :channelId")
    suspend fun get(channelId: String): Subscription?

    /** Refreshes a subscribed channel's name, address and avatar after visiting its page. */
    @Query("UPDATE subscriptions SET name = :name, url = :url, avatarUrl = :avatarUrl WHERE channelId = :channelId")
    suspend fun updateDetails(channelId: String, name: String, url: String, avatarUrl: String?)

    /** Unsubscribes; the channel's feed videos go with it. */
    @Query("DELETE FROM subscriptions WHERE channelId = :channelId")
    suspend fun delete(channelId: String)

    /** Records that [channelId]'s uploads were fetched at [at]. */
    @Query("UPDATE subscriptions SET lastCheckedAt = :at WHERE channelId = :channelId")
    suspend fun markChecked(channelId: String, at: Long)
}

/** The subscription feed. */
@Dao
interface FeedDao {
    /** The feed without its Shorts, newest first, updating as it changes. */
    @Query("SELECT * FROM feed WHERE NOT isShort ORDER BY uploadedAt DESC LIMIT :limit")
    fun observe(limit: Int): Flow<List<FeedVideo>>

    /** The feed of just [channelIds] (a group's), without Shorts, newest first, updating as it changes. */
    @Query("SELECT * FROM feed WHERE NOT isShort AND channelId IN (:channelIds) ORDER BY uploadedAt DESC LIMIT :limit")
    fun observeOf(channelIds: List<String>, limit: Int): Flow<List<FeedVideo>>

    /** Subscribed channels' Shorts, newest first, for the Shorts tab. */
    @Query("SELECT * FROM feed WHERE isShort ORDER BY uploadedAt DESC LIMIT :limit")
    suspend fun shorts(limit: Int): List<FeedVideo>

    /** One channel's videos in the feed, for merging with freshly fetched ones. */
    @Query("SELECT * FROM feed WHERE channelId = :channelId")
    suspend fun forChannel(channelId: String): List<FeedVideo>

    /** Adds or updates feed videos. */
    @Upsert
    suspend fun upsert(videos: List<FeedVideo>)

    /** Videos first found after [since]: for announcing new uploads. */
    @Query("SELECT * FROM feed WHERE firstSeenAt > :since")
    suspend fun foundSince(since: Long): List<FeedVideo>

    /** Drops videos uploaded before [cutoff], so the feed doesn't grow forever. */
    @Query("DELETE FROM feed WHERE uploadedAt < :cutoff")
    suspend fun deleteOlderThan(cutoff: Long)
}

/** Watch history and resume positions. */
@Dao
interface HistoryDao {
    /** Watched videos, most recent first, updating as they change. */
    @Query("SELECT * FROM history ORDER BY lastWatchedAt DESC")
    fun observe(): Flow<List<WatchEntry>>

    /** The most recently watched videos, newest first. */
    @Query("SELECT * FROM history ORDER BY lastWatchedAt DESC LIMIT :limit")
    suspend fun recent(limit: Int): List<WatchEntry>

    /** The most recently watched videos, newest first, updating as they change. */
    @Query("SELECT * FROM history ORDER BY lastWatchedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<WatchEntry>>

    /** How far every watched video got, updating as that changes. */
    @Query("SELECT videoId, durationSeconds, positionMs, finished FROM history")
    fun observeProgress(): Flow<List<WatchProgressRow>>

    /** The history entry for [videoId], to resume from, or null if never watched. */
    @Query("SELECT * FROM history WHERE videoId = :videoId")
    suspend fun get(videoId: String): WatchEntry?

    /** Resume positions for the given videos, for progress bars on thumbnails. */
    @Query("SELECT * FROM history WHERE videoId IN (:videoIds)")
    fun observeFor(videoIds: List<String>): Flow<List<WatchEntry>>

    /** Records watching a video, or updates where it was left. */
    @Upsert
    suspend fun upsert(entry: WatchEntry)

    /** Removes one video from the history. */
    @Query("DELETE FROM history WHERE videoId = :videoId")
    suspend fun delete(videoId: String)

    /** Clears the whole history. */
    @Query("DELETE FROM history")
    suspend fun clear()
}

/** The user's own playlists. */
@Dao
interface PlaylistDao {
    /** Every playlist with its size and cover, most recently changed first. */
    @Query(
        """
        SELECT p.id, p.name, p.updatedAt,
               (SELECT COUNT(*) FROM playlist_videos v WHERE v.playlistId = p.id) AS videoCount,
               (SELECT v.thumbnailUrl FROM playlist_videos v WHERE v.playlistId = p.id ORDER BY v.position LIMIT 1) AS thumbnailUrl
        FROM playlists p ORDER BY p.updatedAt DESC
        """,
    )
    fun observeSummaries(): Flow<List<PlaylistSummaryRow>>

    /** One playlist, updating as it changes (null once deleted). */
    @Query("SELECT * FROM playlists WHERE id = :id")
    fun observe(id: Long): Flow<Playlist?>

    /** The playlists that hold [videoId], for ticks in the Save sheet. */
    @Query("SELECT DISTINCT playlistId FROM playlist_videos WHERE videoId = :videoId")
    fun observeContaining(videoId: String): Flow<List<Long>>

    /** Takes every copy of [videoId] out of a playlist. */
    @Query("DELETE FROM playlist_videos WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeFrom(playlistId: Long, videoId: String)

    /** One playlist's videos in order, updating as they change. */
    @Query("SELECT * FROM playlist_videos WHERE playlistId = :playlistId ORDER BY position")
    fun observeVideos(playlistId: Long): Flow<List<PlaylistVideo>>

    /** Makes a playlist and returns its id. */
    @Insert
    suspend fun insert(playlist: Playlist): Long

    /** Makes a playlist with a given id, unless there is one already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(playlist: Playlist): Long

    /** Renames a playlist. */
    @Query("UPDATE playlists SET name = :name, updatedAt = :at WHERE id = :id")
    suspend fun rename(id: Long, name: String, at: Long)

    /** Deletes a playlist and its videos. */
    @Query("DELETE FROM playlists WHERE id = :id")
    suspend fun delete(id: Long)

    /** The position after the last video, where a new one goes. */
    @Query("SELECT COALESCE(MAX(position) + 1, 0) FROM playlist_videos WHERE playlistId = :playlistId")
    suspend fun nextPosition(playlistId: Long): Int

    /** Inserts a playlist row as given. */
    @Insert
    suspend fun insertVideo(video: PlaylistVideo): Long

    /** Marks a playlist as changed, so it moves to the top of the list. */
    @Query("UPDATE playlists SET updatedAt = :at WHERE id = :id")
    suspend fun touch(id: Long, at: Long)

    /** Adds a video to the end of a playlist. */
    @Transaction
    suspend fun append(video: PlaylistVideo) {
        insertVideo(video.copy(id = 0, position = nextPosition(video.playlistId)))
        touch(video.playlistId, video.addedAt)
    }

    /** Takes one entry out of a playlist. Positions keep their gaps; order is all they're for. */
    @Query("DELETE FROM playlist_videos WHERE id = :rowId")
    suspend fun removeVideo(rowId: Long)

    /** Sets one entry's position, for reordering. */
    @Query("UPDATE playlist_videos SET position = :position WHERE id = :rowId")
    suspend fun setPosition(rowId: Long, position: Int)

    /** Saves a new order for a playlist: [rowIds] from first to last. */
    @Transaction
    suspend fun reorder(playlistId: Long, rowIds: List<Long>, at: Long) {
        rowIds.forEachIndexed { index, rowId -> setPosition(rowId, index) }
        touch(playlistId, at)
    }
}

/** What the user doesn't want suggested. */
@Dao
interface HiddenDao {
    /** Everything hidden, latest first, updating as it changes. */
    @Query("SELECT * FROM hidden ORDER BY hiddenAt DESC")
    fun observe(): Flow<List<HiddenItem>>

    /** Everything hidden, once. */
    @Query("SELECT * FROM hidden")
    suspend fun all(): List<HiddenItem>

    /** Hides something. */
    @Upsert
    suspend fun upsert(item: HiddenItem)

    /** Stops hiding one thing. */
    @Query("DELETE FROM hidden WHERE `key` = :key")
    suspend fun delete(key: String)

    /** Stops hiding everything. */
    @Query("DELETE FROM hidden")
    suspend fun clear()
}

/** Groups of subscribed channels. */
@Dao
interface GroupDao {
    /** Every group, updating as they change. */
    @Query("SELECT * FROM channel_groups")
    fun observeGroups(): Flow<List<GroupRow>>

    /** Which channels are in which groups, updating as that changes. */
    @Query("SELECT * FROM group_channels")
    fun observeMembers(): Flow<List<GroupMember>>

    /** Makes a group and returns its id. */
    @Insert
    suspend fun insert(group: GroupRow): Long

    /** Renames a group. */
    @Query("UPDATE channel_groups SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    /** Deletes a group. */
    @Query("DELETE FROM channel_groups WHERE id = :id")
    suspend fun delete(id: Long)

    /** Puts a channel in a group. */
    @Upsert
    suspend fun add(member: GroupMember)

    /** Takes a channel out of a group. */
    @Query("DELETE FROM group_channels WHERE groupId = :groupId AND channelId = :channelId")
    suspend fun remove(groupId: Long, channelId: String)
}

/** Past searches. */
@Dao
interface SearchDao {
    /** Recent searches starting with [prefix] (all of them for ""), newest first. Compared as plain text: LIKE would give % and _ a meaning. */
    @Query("SELECT * FROM searches WHERE substr(`query`, 1, length(:prefix)) = :prefix COLLATE NOCASE ORDER BY searchedAt DESC LIMIT :limit")
    fun observeMatching(prefix: String, limit: Int): Flow<List<PastSearch>>

    /** Records a search, or moves it back to the top. */
    @Upsert
    suspend fun upsert(search: PastSearch)

    /** Forgets one search. */
    @Query("DELETE FROM searches WHERE `query` = :query")
    suspend fun delete(query: String)

    /** Forgets every search. */
    @Query("DELETE FROM searches")
    suspend fun clear()
}
