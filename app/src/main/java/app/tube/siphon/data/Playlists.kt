package app.tube.siphon.data

import kotlinx.coroutines.flow.Flow

/** A video as a playlist keeps it: enough to list and play it without going online. */
data class PlaylistEntry(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
)

/**
 * The id of the Watch later playlist, which is one of the user's playlists made the first time
 * something is saved to it. Room numbers the others from 1.
 */
const val WATCH_LATER = -1L

/**
 * The user's own playlists, kept on the phone: making, renaming and deleting them, and adding,
 * removing and reordering their videos. Changing a playlist moves it to the top of the list.
 */
class Playlists(private val dao: PlaylistDao) {
    /** Every playlist with its size and cover, most recently changed first. */
    fun observeAll(): Flow<List<PlaylistSummaryRow>> = dao.observeSummaries()

    /** One playlist (null once deleted). */
    fun observe(id: Long): Flow<Playlist?> = dao.observe(id)

    /** One playlist's videos in order. */
    fun observeVideos(id: Long): Flow<List<PlaylistVideo>> = dao.observeVideos(id)

    /** The playlists that hold a video. */
    fun observeContaining(videoId: String): Flow<List<Long>> = dao.observeContaining(videoId)

    /** Makes a playlist called [name] and returns its id. */
    suspend fun create(name: String): Long {
        val now = System.currentTimeMillis()
        return dao.insert(Playlist(name = name.trim(), createdAt = now, updatedAt = now))
    }

    /** Renames a playlist. */
    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim(), System.currentTimeMillis())

    /** Deletes a playlist and its list of videos (not the videos themselves, which are YouTube's). */
    suspend fun delete(id: Long) = dao.delete(id)

    /** Adds a video to the end of a playlist. */
    suspend fun add(playlistId: Long, entry: PlaylistEntry) {
        dao.append(
            PlaylistVideo(
                playlistId = playlistId,
                position = 0,
                videoId = entry.videoId,
                url = entry.url,
                title = entry.title,
                channelName = entry.channelName,
                thumbnailUrl = entry.thumbnailUrl,
                durationSeconds = entry.durationSeconds,
                addedAt = System.currentTimeMillis(),
            ),
        )
    }

    /** Makes the Watch later playlist, called [name], if it isn't there yet. */
    suspend fun ensureWatchLater(name: String) {
        val now = System.currentTimeMillis()
        dao.insertIfMissing(Playlist(id = WATCH_LATER, name = name, createdAt = now, updatedAt = now))
    }

    /** Saves a video to Watch later (called [name]), once however often it's asked. */
    suspend fun addToWatchLater(name: String, entry: PlaylistEntry) {
        ensureWatchLater(name)
        dao.removeFrom(WATCH_LATER, entry.videoId)
        add(WATCH_LATER, entry)
    }

    /** Takes a video out of a playlist. */
    suspend fun remove(playlistId: Long, videoId: String) {
        dao.removeFrom(playlistId, videoId)
        dao.touch(playlistId, System.currentTimeMillis())
    }

    /** Takes one row out of a playlist (when the same video is in it more than once). */
    suspend fun removeRow(playlistId: Long, rowId: Long) {
        dao.removeVideo(rowId)
        dao.touch(playlistId, System.currentTimeMillis())
    }

    /** Saves a new order: the rows' ids from first to last. */
    suspend fun reorder(playlistId: Long, rowIds: List<Long>) = dao.reorder(playlistId, rowIds, System.currentTimeMillis())
}

/** [rows] with the one at [from] moved to [to], for reordering a playlist. */
fun <T> moved(rows: List<T>, from: Int, to: Int): List<T> {
    if (from !in rows.indices || to !in rows.indices || from == to) return rows
    val list = rows.toMutableList()
    list.add(to, list.removeAt(from))
    return list
}
