package app.tube.siphon.data

import app.tube.siphon.extract.videoIdOf
import java.net.URI

/**
 * If [url] is a link to a moment in the video [videoId] (as in descriptions' and comments'
 * timestamps: "…watch?v=ID&t=90", "&t=1m30s", "youtu.be/ID?t=1h2m3s"), the moment in seconds.
 * Null for links to other videos, or without a time.
 */
fun timestampSeconds(url: String, videoId: String): Long? {
    if (videoIdOf(url) != videoId) return null
    val query = runCatching { URI(url.trim()).rawQuery }.getOrNull() ?: return null
    val t = query.split('&').firstOrNull { it.startsWith("t=") || it.startsWith("start=") }?.substringAfter('=') ?: return null
    return parseTime(t)
}

/** "90", "90s", "1m30s" or "1h2m3s" as seconds; null if it's none of those. */
fun parseTime(text: String): Long? {
    text.toLongOrNull()?.let { return it.takeIf { s -> s >= 0 } }
    val match = Regex("^(?:(\\d+)h)?(?:(\\d+)m)?(?:(\\d+)s)?$").matchEntire(text) ?: return null
    if (match.value.isEmpty()) return null
    val (h, m, s) = match.destructured
    return (h.toLongOrNull() ?: 0) * 3600 + (m.toLongOrNull() ?: 0) * 60 + (s.toLongOrNull() ?: 0)
}
