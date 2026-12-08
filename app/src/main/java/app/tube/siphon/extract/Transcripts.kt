package app.tube.siphon.extract

import java.io.IOException
import java.util.Base64
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper

/** The web client version used when YouTube's current one can't be found out. */
private const val FALLBACK_WEB_VERSION = "2.20261202.10.00"

/** How long the last line of a transcript shows, having no next line to end it. */
private const val LAST_LINE_MS = 5_000L

/**
 * Captions from the transcript panel on YouTube's website (the one "Show transcript" opens),
 * asked for the way the website asks: YouTube's internal API, as its web client, for the panel
 * "PAmodern_transcript_view". Used when YouTube's caption server won't answer an app (it wants a
 * token only the website can make); the panel doesn't ask for one. It gives the video's main
 * transcript (YouTube picks the language) as lines, each with the second it starts at.
 */
class TranscriptSource(private val client: OkHttpClient) {
    /** The transcript of the video [videoId]. */
    suspend fun fetch(videoId: String): CaptionFetch = withContext(Dispatchers.IO) {
        val version = runCatching { YoutubeParsingHelper.getClientVersion() }.getOrNull() ?: FALLBACK_WEB_VERSION
        val context = """{"client":{"clientName":"WEB","clientVersion":"$version","hl":"${Locale.getDefault().language}"}}"""
        val body = """{"context":$context,"panelId":"PAmodern_transcript_view","params":"${transcriptPanelParams(videoId)}"}"""
        val request = Request.Builder()
            .url("https://www.youtube.com/youtubei/v1/get_panel?prettyPrint=false")
            .post(body.toRequestBody("application/json".toMediaType()))
            .header("User-Agent", HttpDownloader.USER_AGENT)
            .header("X-YouTube-Client-Name", "1")
            .header("X-YouTube-Client-Version", version)
            .header("Origin", "https://www.youtube.com")
            .build()
        try {
            client.newCall(request).execute().use { reply ->
                if (!reply.isSuccessful) return@withContext CaptionFetch.Failed(reply.code)
                val cues = parseTranscriptPanel(reply.body.string())
                if (cues.isEmpty()) CaptionFetch.Empty else CaptionFetch.Loaded(cues, fromTranscript = true)
            }
        } catch (_: IOException) {
            CaptionFetch.Failed(0)
        }
    }
}

/**
 * The panel request's "params", as YouTube's website builds them: a small protocol buffer, field
 * 149 holding the video id (field 1) and a 1 (field 3), in base64.
 */
fun transcriptPanelParams(videoId: String): String {
    val id = videoId.toByteArray()
    val inner = byteArrayOf(0x0a, id.size.toByte()) + id + byteArrayOf(0x18, 0x01)
    // Field 149, length-delimited: (149 << 3) | 2 = 1194, written as the varint aa 09.
    return Base64.getEncoder().encodeToString(byteArrayOf(0xaa.toByte(), 0x09, inner.size.toByte()) + inner)
}

/**
 * Reads the transcript panel: each line is a "timelineItemViewModel" with a timestamp ("1:05",
 * "1:02:03") and its text in "transcriptSegmentViewModel"s. A line lasts until the next one
 * starts. Lines are found wherever they sit in the answer, since YouTube moves the wrappers
 * around them from time to time. Empty if there are none.
 */
fun parseTranscriptPanel(json: String): List<CaptionCue> = try {
    val lines = mutableListOf<Pair<Long, String>>()
    collectLines(Json.parseToJsonElement(json), lines)
    val ordered = lines.sortedBy { it.first }
    ordered.mapIndexed { i, (start, text) ->
        val next = ordered.getOrNull(i + 1)?.first
        CaptionCue(start, if (next != null && next > start) next else start + LAST_LINE_MS, text)
    }
} catch (_: Exception) {
    emptyList()
}

/** Adds every transcript line inside [element] to [into], as (start in ms, text). */
private fun collectLines(element: JsonElement, into: MutableList<Pair<Long, String>>) {
    when (element) {
        is JsonObject -> {
            val item = element["timelineItemViewModel"] as? JsonObject
            if (item != null) {
                val start = clockMillis(item["timestamp"]?.jsonPrimitive?.contentOrNull)
                val text = (item["contentItems"] as? JsonArray).orEmpty().mapNotNull { content ->
                    ((content as? JsonObject)?.get("transcriptSegmentViewModel") as? JsonObject)?.get("simpleText")?.jsonPrimitive?.contentOrNull
                }.joinToString(" ").trim()
                if (start != null && text.isNotEmpty()) into += start to text
            } else {
                element.values.forEach { collectLines(it, into) }
            }
        }
        is JsonArray -> element.forEach { collectLines(it, into) }
        else -> {}
    }
}

/** "1:05" or "1:02:03" as milliseconds, or null if it isn't a time. */
private fun clockMillis(text: String?): Long? {
    val parts = text?.split(':')?.map { it.trim().toLongOrNull() ?: return null } ?: return null
    if (parts.size !in 2..3) return null
    return parts.fold(0L) { total, part -> total * 60 + part } * 1000
}
