package app.tube.siphon.extract

import java.io.IOException
import java.net.URLEncoder
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * The kinds of part SponsorBlock's users mark in videos, with SponsorBlock's own name for each
 * ([key]) and the colour its marks use on seek bars ([color], as 0xRRGGBB).
 */
enum class SegmentCategory(val key: String, val color: Long) {
    /** Paid promotion, paid referrals and direct advertisements. */
    Sponsor("sponsor", 0x00D400),

    /** Unpaid or self promotion: merchandise, donations, the creator's other channels. */
    SelfPromo("selfpromo", 0xFFFF00),

    /** Reminders to like, subscribe, follow or comment. */
    Interaction("interaction", 0xCC00FF),

    /** An intro animation or pause with no real content. */
    Intro("intro", 0x00FFFF),

    /** End cards and credits. */
    Outro("outro", 0x0202ED),

    /** A preview or recap of what's coming or what came before. */
    Preview("preview", 0x008FD6),

    /** Tangents and jokes that aren't needed for the main content. */
    Filler("filler", 0x7300FF),

    /** In music videos, the parts that aren't the music. */
    MusicOffTopic("music_offtopic", 0xFF9900),
    ;

    companion object {
        /** The category SponsorBlock calls [key], or null for one the app doesn't know. */
        fun of(key: String): SegmentCategory? = entries.firstOrNull { it.key == key }

        /** What's skipped until the user chooses otherwise: the parts that are clearly not the video. */
        val DEFAULT: Set<SegmentCategory> = setOf(Sponsor, SelfPromo, Interaction)
    }
}

/** A part of a video to skip: what kind it is and where it starts and ends, in milliseconds. */
data class SkipSegment(val category: SegmentCategory, val startMs: Long, val endMs: Long)

/**
 * Asks SponsorBlock (sponsor.ajay.app), a community database of sponsored and other skippable
 * parts of YouTube videos, where to skip in a video. For privacy it sends only the first four
 * characters of the video id's SHA-256 hash, as SponsorBlock recommends, gets back the parts for
 * every video sharing that prefix, and keeps the ones for this video. Returns an empty list when
 * nothing's marked or the service can't be reached, so playback just carries on.
 */
class SponsorSource(private val client: okhttp3.OkHttpClient) {
    /** The parts of [videoId] in [categories] to skip, in order. */
    suspend fun segments(videoId: String, categories: Set<SegmentCategory>): List<SkipSegment> {
        if (categories.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            try {
                val wanted = categories.joinToString(",", "[", "]") { "\"${it.key}\"" }
                val request = okhttp3.Request.Builder()
                    .url("https://sponsor.ajay.app/api/skipSegments/${hashPrefix(videoId)}?categories=${URLEncoder.encode(wanted, "UTF-8")}")
                    .header("User-Agent", HttpDownloader.USER_AGENT)
                    .build()
                client.newCall(request).execute().use { reply ->
                    // 404 means nothing is marked for any video with this prefix.
                    if (!reply.isSuccessful) return@withContext emptyList()
                    parseSegments(reply.body.string(), videoId)
                }
            } catch (_: IOException) {
                emptyList()
            }
        }
    }
}

/** The first four hex characters of [videoId]'s SHA-256 hash: all SponsorBlock is told. */
fun hashPrefix(videoId: String): String =
    MessageDigest.getInstance("SHA-256").digest(videoId.toByteArray())
        .joinToString("") { "%02x".format(it) }
        .take(4)

/**
 * Reads SponsorBlock's reply, a list of videos each with its marked parts, keeping [videoId]'s
 * parts that are meant to be skipped (not ones only marked to mute or to label the whole video),
 * in a category the app knows, and at least a second long. Empty if the reply isn't that.
 */
fun parseSegments(json: String, videoId: String): List<SkipSegment> = try {
    Json.parseToJsonElement(json).jsonArray
        .map { it.jsonObject }
        .filter { it["videoID"]?.jsonPrimitive?.contentOrNull == videoId }
        .flatMap { it["segments"]?.jsonArray.orEmpty() }
        .mapNotNull { element ->
            val segment = element.jsonObject
            if ((segment["actionType"]?.jsonPrimitive?.contentOrNull ?: "skip") != "skip") return@mapNotNull null
            val category = SegmentCategory.of(segment["category"]?.jsonPrimitive?.contentOrNull.orEmpty()) ?: return@mapNotNull null
            val times = segment["segment"]?.jsonArray ?: return@mapNotNull null
            val start = times.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            val end = times.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: return@mapNotNull null
            SkipSegment(category, (start * 1000).toLong(), (end * 1000).toLong())
                .takeIf { it.endMs - it.startMs >= 1_000 }
        }
        .sortedBy { it.startMs }
} catch (_: Exception) {
    emptyList()
}

/**
 * The part of [segments] playback is inside at [positionMs], if any: started, and with more than
 * half a second left (so a skip that lands just short of the end doesn't skip again).
 */
fun segmentAt(segments: List<SkipSegment>, positionMs: Long): SkipSegment? =
    segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - 500 }
