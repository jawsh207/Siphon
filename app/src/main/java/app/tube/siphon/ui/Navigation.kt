package app.tube.siphon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import java.net.URLDecoder
import java.net.URLEncoder

/** The app's screens. Home holds the bottom tabs; the others cover them. */
sealed interface Screen {
    /** The three tabs with the search bar above them. */
    data object Home : Screen

    /** Searching YouTube. */
    data object Search : Screen

    /** The app's settings. */
    data object Settings : Screen

    /** A channel's page, by its YouTube address. */
    data class Channel(val url: String) : Screen

    /** A video's page and player, by its YouTube address. */
    data class Video(val url: String) : Screen

    /** A YouTube playlist's page, by its address. */
    data class Playlist(val url: String) : Screen

    /** One of the user's own playlists, by its id. */
    data class MyPlaylist(val id: Long) : Screen

    /** Full-screen Shorts, swiping through [ids] (video ids), starting at [index]. */
    data class Shorts(val ids: List<String>, val index: Int) : Screen
}

/** [Screen] as text, for saving the back stack. */
fun Screen.encode(): String = when (this) {
    Screen.Home -> "home"
    Screen.Search -> "search"
    Screen.Settings -> "settings"
    // Encoded, so an address can't contain the "|" that separates the parts.
    is Screen.Channel -> "channel|" + URLEncoder.encode(url, "UTF-8")
    is Screen.Video -> "video|" + URLEncoder.encode(url, "UTF-8")
    is Screen.Playlist -> "playlist|" + URLEncoder.encode(url, "UTF-8")
    is Screen.MyPlaylist -> "myplaylist|$id"
    is Screen.Shorts -> "shorts|${ids.joinToString(",")}|$index"
}

/** The [Screen] [text] was saved as (see [Screen.encode]), or null if it can't be read. */
fun decodeScreen(text: String): Screen? {
    val parts = text.split('|')
    return when (parts[0]) {
        "home" -> Screen.Home
        "search" -> Screen.Search
        "settings" -> Screen.Settings
        "channel" -> parts.getOrNull(1)?.let { Screen.Channel(URLDecoder.decode(it, "UTF-8")) }
        "video" -> parts.getOrNull(1)?.let { Screen.Video(URLDecoder.decode(it, "UTF-8")) }
        "playlist" -> parts.getOrNull(1)?.let { Screen.Playlist(URLDecoder.decode(it, "UTF-8")) }
        "myplaylist" -> parts.getOrNull(1)?.toLongOrNull()?.let { Screen.MyPlaylist(it) }
        "shorts" -> parts.getOrNull(1)?.split(',')?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() }
            ?.let { Screen.Shorts(it, parts.getOrNull(2)?.toIntOrNull() ?: 0) }
        else -> null
    }
}

/**
 * True (until set false) on a page that Android closed the app under and that's now brought back:
 * its video is made ready but not started, since nobody just asked for it.
 */
@Composable
fun rememberBroughtBack(run: String): MutableState<Boolean> {
    var openedIn by rememberSaveable { mutableStateOf(run) }
    val broughtBack = remember { mutableStateOf(openedIn != run) }
    LaunchedEffect(Unit) { openedIn = run }
    return broughtBack
}

/** The back stack, kept across process death. Always starts with Home. */
@Composable
fun rememberBackStack(): SnapshotStateList<Screen> = rememberSaveable(
    saver = listSaver(
        save = { stack -> stack.map { it.encode() } },
        restore = { saved -> saved.mapNotNull(::decodeScreen).ifEmpty { listOf(Screen.Home) }.toMutableStateList() },
    ),
) { listOf<Screen>(Screen.Home).toMutableStateList() }
