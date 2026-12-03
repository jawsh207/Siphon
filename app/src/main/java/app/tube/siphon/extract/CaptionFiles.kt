package app.tube.siphon.extract

import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** One caption: its text (lines split by \n) and when it shows, in milliseconds. */
data class CaptionCue(val startMs: Long, val endMs: Long, val text: String)

/** What fetching a caption track came to. */
sealed interface CaptionFetch {
    /** The captions, in order. */
    data class Loaded(val cues: List<CaptionCue>) : CaptionFetch

    /** YouTube answered, but with no captions in it. */
    data object Empty : CaptionFetch

    /**
     * YouTube wants a proof-of-origin token for this video's captions, which only its own web
     * player can make; asking without one gets an empty answer.
     */
    data object NeedsToken : CaptionFetch

    /** The request failed: HTTP [code], or 0 when YouTube couldn't be reached. */
    data class Failed(val code: Int) : CaptionFetch
}

/**
 * Fetches a video's caption track from YouTube's caption server (the [Caption.url] the extractor
 * gave, in YouTube's "json3" form) when the user turns it on, one track at a time. That server
 * often answers apps with HTTP 429 ("too many requests"), so a 429 is tried again twice, after 2
 * and then 5 seconds, before giving up. The answer says plainly what happened, so the player can
 * tell the user why nothing shows.
 */
class CaptionSource(private val client: OkHttpClient) {
    /** The captions at [url]. */
    suspend fun fetch(url: String): CaptionFetch = withContext(Dispatchers.IO) {
        var result: CaptionFetch = CaptionFetch.Failed(0)
        for (wait in listOf(0L, 2_000L, 5_000L)) {
            delay(wait)
            result = try {
                val request = Request.Builder().url(url).header("User-Agent", HttpDownloader.USER_AGENT).build()
                client.newCall(request).execute().use { reply ->
                    if (!reply.isSuccessful) {
                        CaptionFetch.Failed(reply.code)
                    } else {
                        val cues = parseJson3(reply.body.string())
                        when {
                            cues.isNotEmpty() -> CaptionFetch.Loaded(cues)
                            needsToken(url) -> CaptionFetch.NeedsToken
                            else -> CaptionFetch.Empty
                        }
                    }
                }
            } catch (_: IOException) {
                CaptionFetch.Failed(0)
            }
            if (result !is CaptionFetch.Failed || result.code != 429) break
        }
        result
    }
}

/** Whether YouTube marked a caption address as needing a proof-of-origin token ("exp=xpe"). */
fun needsToken(url: String): Boolean = Regex("""[?&]exp=xp[ev](&|$)""").containsMatchIn(url)

/** [url] asking for YouTube's json3 caption form instead of whatever it asked for. */
fun asJson3(url: String): String =
    if (Regex("""[?&]fmt=""").containsMatchIn(url)) url.replace(Regex("""([?&])fmt=[^&]*"""), "$1fmt=json3") else "$url&fmt=json3"

/**
 * Reads YouTube's json3 captions: a list of events, each with a start, a length and pieces of
 * text. Pieces are joined; events with no visible text (auto captions use some only to break
 * lines) are left out. An event without a length lasts until the next one starts. Empty if the
 * text isn't json3.
 */
fun parseJson3(json: String): List<CaptionCue> = try {
    val events = Json.parseToJsonElement(json).jsonObject["events"]?.jsonArray.orEmpty()
    val raw = events.mapNotNull { element ->
        val event = element.jsonObject
        val start = event["tStartMs"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val length = event["dDurationMs"]?.jsonPrimitive?.longOrNull
        val text = event["segs"]?.jsonArray.orEmpty()
            .joinToString("") { it.jsonObject["utf8"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            .trim('\n', ' ')
        // aAppend events only add a line break to the one before.
        if (text.isBlank() || event["aAppend"]?.jsonPrimitive?.intOrNull == 1) return@mapNotNull null
        Triple(start, length, text)
    }
    raw.mapIndexed { i, (start, length, text) ->
        val end = if (length != null && length > 0) start + length else raw.getOrNull(i + 1)?.first ?: start + 3_000
        CaptionCue(start, end, text)
    }.sortedBy { it.startMs }
} catch (_: Exception) {
    emptyList()
}

/**
 * The captions to show at [positionMs]: those under way, at most the last two (auto captions
 * overlap as each new line rolls in under the last), oldest first.
 */
fun activeCues(cues: List<CaptionCue>, positionMs: Long): List<CaptionCue> =
    cues.filter { positionMs >= it.startMs && positionMs < it.endMs }.takeLast(2)
