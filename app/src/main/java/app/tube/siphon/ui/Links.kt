package app.tube.siphon.ui

import app.tube.siphon.extract.playlistIdOf
import app.tube.siphon.extract.playlistUrlOf
import app.tube.siphon.extract.videoIdOf
import app.tube.siphon.extract.videoUrlOf
import java.net.URI

/**
 * The screen a YouTube link opens: a video's page (for watch, youtu.be, Shorts and live links;
 * a playlist position in the link is ignored), a playlist's page (for playlist links), or a
 * channel's page (for /channel/, /@handle, /c/ and /user/ links, which the extractor resolves).
 * [text] can be a bare link or something shared from another app with a link somewhere in it
 * ("Look at this https://youtu.be/…"). Null when it holds no YouTube link Siphon can open.
 */
fun screenForLink(text: String): Screen? {
    val link = Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', ')', '"', '\'') ?: text.trim()
    videoIdOf(link)?.let { return Screen.Video(videoUrlOf(it)) }
    val uri = runCatching { URI(link) }.getOrNull() ?: return null
    val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.")?.removePrefix("music.") ?: return null
    if (host != "youtube.com") return null
    val path = uri.path.orEmpty()
    if (path.trimEnd('/') == "/playlist") return playlistIdOf(link)?.let { Screen.Playlist(playlistUrlOf(it)) }
    val first = path.removePrefix("/").substringBefore('/')
    return when {
        first.startsWith("@") && first.length > 1 -> Screen.Channel("https://www.youtube.com/$first")
        first in setOf("channel", "c", "user") && path.split('/').getOrNull(2).orEmpty().isNotBlank() ->
            Screen.Channel("https://www.youtube.com/$first/${path.split('/')[2]}")
        else -> null
    }
}
