package app.tube.siphon.extract

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Asks Return YouTube Dislike (returnyoutubedislikeapi.com) for a video's likes and dislikes.
 * YouTube stopped publishing dislikes in 2021; this community service estimates them from its
 * archive and its users' votes. Only the video's id is sent. Returns null when the service
 * can't be reached or doesn't know the video, so the page just shows likes alone.
 */
class VoteSource(private val client: OkHttpClient) {
    // Counts already fetched this run (they change slowly), so reopening a video doesn't ask again.
    private val known = java.util.concurrent.ConcurrentHashMap<String, VoteCounts>()

    /** The counts for [videoId], or null. */
    suspend fun votes(videoId: String): VoteCounts? = known[videoId] ?: fetch(videoId)?.also { known[videoId] = it }

    /** Asks the service for [videoId]'s counts. */
    private suspend fun fetch(videoId: String): VoteCounts? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url("https://returnyoutubedislikeapi.com/votes?videoId=$videoId")
                .header("User-Agent", HttpDownloader.USER_AGENT)
                .build()
            client.newCall(request).execute().use { reply ->
                if (!reply.isSuccessful) return@withContext null
                parseVotes(reply.body.string())
            }
        } catch (_: IOException) {
            null
        }
    }
}

/** Reads the service's reply: {"likes": …, "dislikes": …, …}. Null if it isn't that. */
fun parseVotes(json: String): VoteCounts? = try {
    val root = Json.parseToJsonElement(json).jsonObject
    val likes = root["likes"]?.jsonPrimitive?.longOrNull
    val dislikes = root["dislikes"]?.jsonPrimitive?.longOrNull
    if (likes == null && dislikes == null) null else VoteCounts(likes ?: -1, dislikes ?: -1)
} catch (_: Exception) {
    null
}
