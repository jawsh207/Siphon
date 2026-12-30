package app.tube.siphon.data

import app.tube.siphon.extract.channelIdOf
import app.tube.siphon.extract.channelUrlOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/*
 * Subscription files in NewPipe's format, so subscriptions move between NewPipe and Siphon
 * either way: {"app_version": "…", "app_version_int": …, "subscriptions": [{"service_id": 0,
 * "url": "https://www.youtube.com/channel/UC…", "name": "…"}]}. Service 0 is YouTube; NewPipe
 * also exports other sites (SoundCloud, PeerTube…), which Siphon skips.
 */

/** NewPipe's number for YouTube in its files. */
private const val YOUTUBE_SERVICE = 0

/** A channel read from a subscription file. */
data class ImportedChannel(val channelId: String, val url: String, val name: String)

/** What a subscription file held: the YouTube channels, and how many entries were skipped. */
data class ImportedFile(val channels: List<ImportedChannel>, val skipped: Int)

/** The file isn't a subscription export Siphon can read. */
class NotASubscriptionFile(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Reads a NewPipe (or Siphon) subscription export. Entries for other sites, without a
 * /channel/ address, or repeated, count as skipped. Throws [NotASubscriptionFile] if [text] isn't
 * JSON with a "subscriptions" list, such as NewPipe's full backup (a .zip) picked by mistake.
 */
fun readSubscriptionFile(text: String): ImportedFile {
    val root = try {
        Json.parseToJsonElement(text).jsonObject
    } catch (e: Exception) {
        throw NotASubscriptionFile("Not a JSON file", e)
    }
    val entries = (root["subscriptions"] as? JsonArray) ?: throw NotASubscriptionFile("No \"subscriptions\" list")
    val seen = HashSet<String>()
    val channels = ArrayList<ImportedChannel>()
    var skipped = 0
    for (entry in entries) {
        val item = entry as? JsonObject
        // Anything that isn't plain text or a number where one belongs counts as missing.
        fun field(key: String) = item?.get(key) as? JsonPrimitive
        val service = field("service_id")?.intOrNull ?: YOUTUBE_SERVICE
        val url = field("url")?.contentOrNull
        val name = field("name")?.contentOrNull.orEmpty()
        val id = url?.let(::channelIdOf)
        if (service != YOUTUBE_SERVICE || id == null || !seen.add(id)) {
            skipped++
            continue
        }
        channels += ImportedChannel(id, channelUrlOf(id), name.ifBlank { id })
    }
    return ImportedFile(channels, skipped)
}

/**
 * Writes [subscriptions] as a NewPipe-format export, which NewPipe and Siphon can both import.
 * Only the fields NewPipe expects are written, since NewPipe rejects files with extra ones.
 */
fun writeSubscriptionFile(subscriptions: List<Subscription>, versionName: String, versionCode: Int): String {
    val root = buildJsonObject {
        put("app_version", versionName)
        put("app_version_int", versionCode)
        putJsonArray("subscriptions") {
            subscriptions.sortedBy { it.name.lowercase() }.forEach { sub ->
                addJsonObject {
                    put("service_id", YOUTUBE_SERVICE)
                    put("url", sub.url)
                    put("name", sub.name)
                }
            }
        }
    }
    return PRETTY.encodeToString(JsonObject.serializer(), root)
}

/** Indented output, so an export is readable if someone opens it. */
private val PRETTY = Json { prettyPrint = true }
