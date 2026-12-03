package app.tube.siphon.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList

/** The app's screens. Home holds the bottom tabs; the others cover them. */
sealed interface Screen {
    /** The three tabs with the search bar above them. */
    data object Home : Screen

    /** Searching YouTube. */
    data object Search : Screen
}

/** [Screen] as text, for saving the back stack. */
fun Screen.encode(): String = when (this) {
    Screen.Home -> "home"
    Screen.Search -> "search"
}

/** The [Screen] [text] was saved as (see [Screen.encode]), or null if it can't be read. */
fun decodeScreen(text: String): Screen? = when (text) {
    "home" -> Screen.Home
    "search" -> Screen.Search
    else -> null
}

/** The back stack, kept across process death. Always starts with Home. */
@Composable
fun rememberBackStack(): SnapshotStateList<Screen> = rememberSaveable(
    saver = listSaver(
        save = { stack -> stack.map { it.encode() } },
        restore = { saved -> saved.mapNotNull(::decodeScreen).ifEmpty { listOf(Screen.Home) }.toMutableStateList() },
    ),
) { listOf<Screen>(Screen.Home).toMutableStateList() }
