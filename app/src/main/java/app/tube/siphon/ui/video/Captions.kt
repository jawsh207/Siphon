package app.tube.siphon.ui.video

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.Caption
import app.tube.siphon.extract.CaptionCue
import app.tube.siphon.extract.CaptionFetch
import app.tube.siphon.extract.CaptionSource
import app.tube.siphon.extract.activeCues
import app.tube.siphon.player.defaultCaption
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The captions for the video on the page: which of its [tracks] is chosen ([selected], null for
 * off), and how fetching it went ([result], null while it loads). The app fetches and draws the
 * chosen track itself rather than handing every track to the player: only the one wanted is
 * downloaded (YouTube's caption server turns away bursts of requests), and when one can't be
 * shown the reason is known and can be told. A track that loaded is kept for the rest of the
 * visit, so switching back is instant; one that failed is tried again when chosen again.
 */
@Stable
class CaptionsState internal constructor(
    /** The video's caption tracks, as YouTube lists them. */
    val tracks: List<Caption>,
    private val source: CaptionSource,
    private val scope: CoroutineScope,
) {
    /** The track chosen, or null when captions are off. */
    var selected by mutableStateOf<Caption?>(null)
        private set

    /** How fetching [selected] went; null while it's loading or when captions are off. */
    var result by mutableStateOf<CaptionFetch?>(null)
        private set

    /** The captions to draw: [selected]'s, once loaded. */
    val cues: List<CaptionCue> get() = (result as? CaptionFetch.Loaded)?.cues.orEmpty()

    /** Whether [selected] is being fetched. */
    val loading: Boolean get() = selected != null && result == null

    private val loaded = HashMap<String, CaptionFetch.Loaded>()
    private var job: Job? = null

    /** Shows [track], or turns captions off for null. */
    fun choose(track: Caption?) {
        job?.cancel()
        selected = track
        result = null
        if (track == null) return
        loaded[track.url]?.let { result = it; return }
        job = scope.launch {
            val fetched = source.fetch(track.url)
            if (fetched is CaptionFetch.Loaded) loaded[track.url] = fetched
            if (selected == track) result = fetched
        }
    }

    /** The CC button: off if on; otherwise the track [defaultCaption] picks for the phone's language. */
    fun toggle() = choose(if (selected != null) null else defaultCaption(tracks, Locale.getDefault().language))
}

/**
 * Captions for the video at [videoUrl], starting on (with [defaultCaption]'s pick) or off as
 * Settings says. A choice made in the player lasts while this page shows this video.
 */
@Composable
fun rememberCaptions(videoUrl: String, tracks: List<Caption>, app: SiphonApplication): CaptionsState {
    val scope = rememberCoroutineScope()
    val state = remember(videoUrl, tracks) { CaptionsState(tracks, app.captionSource, scope) }
    LaunchedEffect(state) {
        if (app.playerPrefs.captionsOn) state.choose(defaultCaption(tracks, Locale.getDefault().language))
    }
    return state
}

/**
 * Draws [cues] over the video at the player's position, white on a dark box near the bottom,
 * the way YouTube does. Kept above the controls when they show ([raised]); smaller in
 * picture-in-picture ([compact]). The position is read ten times a second, often enough for
 * captions to change on time.
 */
@Composable
fun CaptionOverlay(player: Player, cues: List<CaptionCue>, raised: Boolean, compact: Boolean, modifier: Modifier = Modifier) {
    if (cues.isEmpty()) return
    var position by remember { mutableLongStateOf(player.currentPosition) }
    LaunchedEffect(player, cues) {
        while (true) {
            position = player.currentPosition
            delay(100)
        }
    }
    val bottom by animateDpAsState(if (raised) 64.dp else if (compact) 4.dp else 16.dp, label = "captionLift")
    val showing = activeCues(cues, position)
    Column(
        modifier.padding(start = 16.dp, end = 16.dp, bottom = bottom),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        showing.forEach { cue ->
            Text(
                cue.text,
                color = Color.White,
                style = if (compact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .background(Color.Black.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
            )
        }
    }
}
