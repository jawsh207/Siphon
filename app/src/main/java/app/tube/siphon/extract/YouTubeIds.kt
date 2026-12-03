package app.tube.siphon.extract

import java.net.URI

/**
 * Works out the video id from any of YouTube's video addresses: watch?v=, youtu.be/, /shorts/,
 * /live/, /embed/ and /v/, on the www, m and music hosts. Null when [url] isn't a video address.
 * The id is what the database keys videos by, since the same video has many addresses.
 */
fun videoIdOf(url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
    val path = uri.path.orEmpty().trimEnd('/')
    val id = when {
        host == "youtu.be" -> path.removePrefix("/").substringBefore('/')
        host != "youtube.com" && host != "youtube-nocookie.com" -> null
        path == "/watch" -> queryParameter(uri.rawQuery, "v")
        else -> listOf("/shorts/", "/live/", "/embed/", "/v/")
            .firstOrNull { path.startsWith(it) }?.let { path.removePrefix(it).substringBefore('/') }
    }
    return id?.takeIf { VIDEO_ID.matches(it) }
}

/**
 * The channel id (starting "UC") in a /channel/ address, or null for any other address. The
 * channel URLs the extractor hands back always use this form; @handles and custom names have
 * to be looked up first.
 */
fun channelIdOf(url: String): String? {
    val path = runCatching { URI(url.trim()).path }.getOrNull() ?: return null
    if (!path.startsWith("/channel/")) return null
    return path.removePrefix("/channel/").substringBefore('/').takeIf { CHANNEL_ID.matches(it) }
}

/** The canonical address for a video id, used when saving videos so each is stored one way. */
fun videoUrlOf(id: String): String = "https://www.youtube.com/watch?v=$id"

/** The canonical address for a channel id. */
fun channelUrlOf(id: String): String = "https://www.youtube.com/channel/$id"

private val VIDEO_ID = Regex("[A-Za-z0-9_-]{11}")
private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")

private fun queryParameter(rawQuery: String?, name: String): String? =
    rawQuery?.split('&')?.firstOrNull { it.substringBefore('=') == name }?.substringAfter('=', "")

/**
 * The playlist id in a playlist address ("…/playlist?list=PL…", or a watch address with
 * "&list="), or null. Mixes YouTube makes on the fly ("RD…") count too.
 */
fun playlistIdOf(url: String): String? {
    val uri = runCatching { URI(url.trim()) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
    if (host != "youtube.com") return null
    return queryParameter(uri.rawQuery, "list")?.takeIf { it.isNotBlank() && it.all { c -> c.isLetterOrDigit() || c == '_' || c == '-' } }
}

/** The address of a playlist's own page, from its id. */
fun playlistUrlOf(id: String): String = "https://www.youtube.com/playlist?list=$id"
