package app.tube.siphon.data

import app.tube.siphon.extract.ChannelSummary
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.PlaylistSummary
import app.tube.siphon.extract.Video
import java.io.File
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** A list kept on the phone, and when it was fetched (milliseconds since 1970). */
data class CachedList(val savedAt: Long, val items: List<ListItem>)

/**
 * Lists from YouTube kept in the app's cache folder between launches, so Home shows what it
 * showed last time straight away while fresh lists load, and so lists that are still fresh
 * aren't downloaded again. Each list is one small JSON file under `lists/`; Android may clear the
 * cache folder when space runs low, which just means one slower start.
 */
class ListCache(cacheDir: File) {
    private val dir = File(cacheDir, "lists")

    /** The list saved as [name], or null if there isn't one (or it can't be read). */
    fun read(name: String): CachedList? = runCatching { decodeList(File(dir, "$name.json").readText()) }.getOrNull()

    /** Saves [items] as [name], fetched now. */
    fun write(name: String, items: List<ListItem>) {
        runCatching {
            dir.mkdirs()
            val file = File(dir, "$name.json")
            val temp = File(dir, "$name.json.tmp")
            temp.writeText(encodeList(CachedList(System.currentTimeMillis(), items)))
            temp.renameTo(file)
        }
    }

    /** The related-video lists kept for "For you", by video address. */
    fun readRelated(): Map<String, CachedList> = runCatching {
        Json.parseToJsonElement(File(dir, "related.json").readText()).jsonObject
            .mapValues { (_, value) -> decodeList(value.toString()) }
    }.getOrDefault(emptyMap())

    /** Saves the related-video lists for "For you". */
    fun writeRelated(lists: Map<String, CachedList>) {
        runCatching {
            dir.mkdirs()
            val json = buildJsonObject { lists.forEach { (url, list) -> put(url, Json.parseToJsonElement(encodeList(list))) } }
            val temp = File(dir, "related.json.tmp")
            temp.writeText(json.toString())
            temp.renameTo(File(dir, "related.json"))
        }
    }
}

/** [list] as JSON text. */
fun encodeList(list: CachedList): String = buildJsonObject {
    put("savedAt", list.savedAt)
    put("items", buildJsonArray { list.items.forEach { add(encodeItem(it)) } })
}.toString()

/** A list written by [encodeList]; entries it can't read are skipped. */
fun decodeList(text: String): CachedList {
    val root = Json.parseToJsonElement(text).jsonObject
    val items = root["items"]?.jsonArray.orEmpty().mapNotNull { runCatching { decodeItem(it.jsonObject) }.getOrNull() }
    return CachedList(root["savedAt"]?.jsonPrimitive?.longOrNull ?: 0, items)
}

/** One entry as JSON, with a "kind" saying which sort it is. */
private fun encodeItem(item: ListItem): JsonObject = buildJsonObject {
    put("url", item.url)
    when (item) {
        is Video -> {
            put("kind", "video")
            put("id", item.id)
            put("title", item.title)
            put("channelName", item.channelName)
            put("channelUrl", item.channelUrl)
            put("thumbnailUrl", item.thumbnailUrl)
            put("durationSeconds", item.durationSeconds)
            put("viewCount", item.viewCount)
            put("uploadedAt", item.uploadedAt?.toEpochMilli())
            put("uploadedText", item.uploadedText)
            put("isShort", item.isShort)
            put("isLive", item.isLive)
        }
        is ChannelSummary -> {
            put("kind", "channel")
            put("name", item.name)
            put("avatarUrl", item.avatarUrl)
            put("subscriberCount", item.subscriberCount)
            put("verified", item.verified)
        }
        is PlaylistSummary -> {
            put("kind", "playlist")
            put("name", item.name)
            put("thumbnailUrl", item.thumbnailUrl)
            put("channelName", item.channelName)
            put("videoCount", item.videoCount)
        }
    }
}

/** An entry written by [encodeItem]. */
private fun decodeItem(json: JsonObject): ListItem {
    fun text(key: String) = (json[key] as? JsonPrimitive)?.contentOrNull
    fun number(key: String) = (json[key] as? JsonPrimitive)?.longOrNull ?: -1
    fun flag(key: String) = (json[key] as? JsonPrimitive)?.booleanOrNull ?: false
    val url = text("url") ?: error("no url")
    return when (text("kind")) {
        "video" -> Video(
            url = url,
            id = text("id") ?: error("no id"),
            title = text("title").orEmpty(),
            channelName = text("channelName").orEmpty(),
            channelUrl = text("channelUrl"),
            thumbnailUrl = text("thumbnailUrl"),
            durationSeconds = number("durationSeconds"),
            viewCount = number("viewCount"),
            uploadedAt = (json["uploadedAt"] as? JsonPrimitive)?.longOrNull?.let(Instant::ofEpochMilli),
            uploadedText = text("uploadedText"),
            isShort = flag("isShort"),
            isLive = flag("isLive"),
        )
        "channel" -> ChannelSummary(url, text("name").orEmpty(), text("avatarUrl"), number("subscriberCount"), flag("verified"))
        "playlist" -> PlaylistSummary(url, text("name").orEmpty(), text("thumbnailUrl"), text("channelName"), number("videoCount"))
        else -> error("unknown kind")
    }
}
