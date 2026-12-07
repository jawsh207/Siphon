package app.tube.siphon.ui.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember

/**
 * How many times the tab showing this content has been tapped again in the bottom bar while
 * already open. Each tap asks the tab's lists to go back to the top, as in most apps.
 */
val LocalScrollToTop = compositionLocalOf { 0 }

/** Runs [scroll] each time the tab is tapped again (not when first shown). */
@Composable
fun ScrollToTopEffect(scroll: suspend () -> Unit) {
    val taps = LocalScrollToTop.current
    val shownAt = remember { taps }
    LaunchedEffect(taps) { if (taps != shownAt) scroll() }
}

/** A list's scroll state that goes back to the top when its tab is tapped again. */
@Composable
fun rememberTopListState(): LazyListState {
    val state = rememberLazyListState()
    ScrollToTopEffect { state.toTop() }
    return state
}

/** A grid's scroll state that goes back to the top when its tab is tapped again. */
@Composable
fun rememberTopGridState(): LazyGridState {
    val state = rememberLazyGridState()
    ScrollToTopEffect {
        // From far down, jump most of the way first so the glide up stays short.
        if (state.firstVisibleItemIndex > 30) state.scrollToItem(12)
        state.animateScrollToItem(0)
    }
    return state
}

/** Glides [this] list back to its first item, jumping most of the way first from far down. */
suspend fun LazyListState.toTop() {
    if (firstVisibleItemIndex > 15) scrollToItem(6)
    animateScrollToItem(0)
}
