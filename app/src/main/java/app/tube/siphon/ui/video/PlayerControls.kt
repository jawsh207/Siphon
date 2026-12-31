package app.tube.siphon.ui.video

import androidx.compose.runtime.produceState
import androidx.compose.runtime.collectAsState
import app.tube.siphon.player.minutesLeft
import app.tube.siphon.player.SleepTimer
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.CaptionFetch
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import app.tube.siphon.ui.LocalScreenPull
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.Animatable
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material3.FilledTonalButton
import app.tube.siphon.extract.segmentAt
import app.tube.siphon.extract.SkipSegment
import androidx.compose.runtime.SideEffect
import androidx.compose.material3.SliderState
import app.tube.siphon.extract.chapterIndexAt
import app.tube.siphon.extract.Chapter
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.animation.Crossfade
import android.view.ViewGroup
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import app.tube.siphon.R
import app.tube.siphon.data.formatDuration
import app.tube.siphon.player.PlaybackState
import app.tube.siphon.player.playOrPause
import app.tube.siphon.player.PlayerPrefs
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.ClosedCaptionDisabled
import kotlinx.coroutines.delay

/** The speeds offered in the settings sheet. */
private val SPEEDS = listOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)

/** An audio track the user can pick: its key (see audioTrackKey) and what to call it. */
data class AudioChoice(val key: String, val label: String)

/**
 * What the settings sheet offers and what's chosen: the video's heights ([height] 0 means audio
 * only), its audio tracks (shown only when there's more than one), and what happens on picking.
 * Captions come from the player's own tracks, and a choice there is for the current video only.
 */
class PlayerSettings(
    val prefs: PlayerPrefs,
    val heights: List<Int>,
    val height: Int,
    val onHeight: (Int) -> Unit,
    val audioTracks: List<AudioChoice>,
    val audioTrack: String?,
    val onAudioTrack: (String) -> Unit,
)

/**
 * Just the video picture, without controls: the screen surface the player draws on, fitted to
 * the space with black bars as needed. Releases the surface when it leaves the screen, so the
 * mini player and the video page can each take it in turn. The phone's screen stays on only while
 * [playing], so a paused video lets it turn off as usual.
 */
@Composable
fun VideoSurface(player: Player, playing: Boolean, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                useController = false
                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                setShutterBackgroundColor(android.graphics.Color.BLACK)
            }
        },
        update = {
            it.player = player
            it.keepScreenOn = playing
        },
        onRelease = { it.player = null },
        modifier = modifier,
    )
}

/**
 * The video with the app's own controls over it. A tap shows or hides them (they hide by
 * themselves after a few seconds of playing); a double tap on the left or right half jumps back
 * or ahead 10 seconds. Shown: a button to shrink the video to the mini player (or leave full
 * screen), back 10 / play-pause / ahead 10 (a spinner while waiting for data), the time and the
 * chapter playing (tap for [onOpenChapters]), a seek bar split at [chapters], CC (when the video
 * has captions), settings (quality, speed, captions, audio track) and full screen. When playback
 * is inside one of SponsorBlock's [segments] and [autoSkip] is off, a Skip button shows (even with
 * the other controls hidden) that jumps to its end. In
 * picture-in-picture only the picture (and captions) shows. Swiping down on the video does what
 * the top-left chevron does; in full screen, swiping up and down on the left third sets the
 * brightness and on the right third the volume ([SwipeLevels]). Until the page's own video is
 * [loaded], only the top-left button and swiping down are there.
 */
@Composable
fun VideoPlayer(
    player: Player,
    state: PlaybackState,
    settings: PlayerSettings,
    fullScreen: Boolean,
    inPip: Boolean,
    onToggleFullScreen: () -> Unit,
    onMinimize: () -> Unit,
    modifier: Modifier = Modifier,
    chapters: List<Chapter> = emptyList(),
    onOpenChapters: () -> Unit = {},
    segments: List<SkipSegment> = emptyList(),
    autoSkip: Boolean = true,
    captions: CaptionsState? = null,
    staysOpen: () -> Boolean = { false },
    loaded: Boolean = true,
) {
    var visible by remember { mutableStateOf(true) }
    var touched by remember { mutableIntStateOf(0) }
    var showSettings by remember { mutableStateOf(false) }
    // Hide the controls a few seconds after the last touch, while playing.
    LaunchedEffect(visible, touched, state.isPlaying) {
        if (visible && state.isPlaying) {
            delay(3_500)
            visible = false
        }
    }

    // Swiping down on the video does what the chevron does. On the page, the whole page follows
    // the finger, showing the screen it was opened from underneath (LocalScreenPull), and closes
    // if pulled far enough. In full screen, or where there's no screen underneath, the picture
    // alone follows the finger and leaving full screen (or the page) happens past the same point.
    val pagePull = LocalScreenPull.current.takeIf { !fullScreen }
    val dismiss = if (fullScreen) onToggleFullScreen else onMinimize
    val currentDismiss by rememberUpdatedState(dismiss)
    val pull = remember { Animatable(0f) }
    val pullScope = rememberCoroutineScope()
    val isLoaded by rememberUpdatedState(loaded)
    // In full screen, swiping up and down on the left third sets the brightness and on the right
    // third the volume; the middle still leaves full screen. Brightness goes back to the phone's
    // own setting when full screen ends, not when autoplay's next video takes over ([staysOpen]).
    val context = LocalContext.current
    val levels = remember(context) { SwipeLevels(context) }
    LaunchedEffect(fullScreen) { if (!fullScreen) levels.reset() }
    DisposableEffect(Unit) { onDispose { if (!staysOpen()) levels.reset() } }
    var zone by remember { mutableStateOf(SwipeZone.Middle) }
    Box(
        modifier.background(Color.Black)
            .graphicsLayer { translationY = pull.value }
            .pointerInput(inPip, pagePull, fullScreen) {
                if (inPip) return@pointerInput
                val far = 96.dp.toPx()
                // Whether the page is being dragged, to put it back if this is cut off part way
                // (another video taking the page's place, the phone turned).
                var held = false
                try {
                    detectVerticalDragGestures(
                        onDragStart = { start ->
                            zone = if (fullScreen) swipeZone(start.x, size.width.toFloat()) else SwipeZone.Middle
                            if (zone != SwipeZone.Middle) levels.start(zone)
                            held = true
                        },
                        onDragEnd = {
                            held = false
                            if (zone != SwipeZone.Middle) {
                                levels.end()
                            } else if (pagePull != null) {
                                pagePull.release(far) { currentDismiss() }
                            } else {
                                val gone = pull.value > far
                                pullScope.launch {
                                    if (gone) currentDismiss()
                                    pull.animateTo(0f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
                                }
                            }
                        },
                        onDragCancel = {
                            held = false
                            if (zone != SwipeZone.Middle) {
                                levels.end()
                            } else if (pagePull != null) {
                                pagePull.expand()
                            } else {
                                pullScope.launch { pull.animateTo(0f, spring()) }
                            }
                        },
                        onVerticalDrag = { change, amount ->
                            change.consume()
                            if (zone != SwipeZone.Middle) {
                                levels.drag(amount, size.height.toFloat())
                                touched++
                            } else if (pagePull != null) {
                                pagePull.drag(amount)
                            } else {
                                // Down only, with some resistance so it feels attached.
                                pullScope.launch { pull.snapTo((pull.value + amount * 0.6f).coerceAtLeast(0f)) }
                            }
                        },
                    )
                } finally {
                    if (held) pagePull?.expand()
                }
            }
            .pointerInput(player) {
            detectTapGestures(
                onTap = {
                    visible = !visible
                    touched++
                },
                onDoubleTap = onDoubleTap@{ offset ->
                    if (!isLoaded) return@onDoubleTap
                    val step = if (offset.x < size.width / 2) -10_000L else 10_000L
                    player.seekTo((player.currentPosition + step).coerceAtLeast(0))
                    touched++
                },
            )
        },
    ) {
        if (loaded) VideoSurface(player, state.isActive, Modifier.fillMaxSize())
        captions?.takeIf { loaded }?.let {
            CaptionOverlay(player, it.cues, raised = !inPip && (visible || !state.playWhenReady), compact = inPip, modifier = Modifier.align(Alignment.BottomCenter))
        }
        // At the top middle, clear of play/pause and the seek bar when the controls show.
        SwipeLevelBadge(levels, Modifier.align(Alignment.TopCenter).padding(top = 16.dp))
        if (inPip) return@Box
        AnimatedVisibility(visible || !loaded || !state.playWhenReady, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f))) {
                IconButton(
                    onClick = {
                        // The arrow shrinks the page into the mini player, as pulling it down does.
                        when {
                            fullScreen -> onToggleFullScreen()
                            pagePull != null -> pagePull.collapse(onMinimize)
                            else -> onMinimize()
                        }
                    },
                    modifier = Modifier.align(Alignment.TopStart),
                ) {
                    Icon(Icons.Rounded.KeyboardArrowDown, stringResource(if (fullScreen) R.string.exit_full_screen else R.string.minimize), tint = Color.White)
                }
                if (loaded) Row(Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    IconButton(onClick = { player.seekTo((player.currentPosition - 10_000).coerceAtLeast(0)); touched++ }) {
                        Icon(Icons.Rounded.Replay10, stringResource(R.string.back_10), tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                        if (state.isBuffering && state.playWhenReady) {
                            LoadingIndicator(color = Color.White)
                        } else {
                            FilledIconButton(
                                onClick = {
                                    player.playOrPause()
                                    touched++
                                },
                                colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color.White.copy(alpha = 0.2f), contentColor = Color.White),
                                // Squares up while pressed, and the play and pause icons cross-fade.
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(64.dp),
                            ) {
                                Crossfade(state.playWhenReady, label = "playPause") { playing ->
                                    Icon(
                                        if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        stringResource(if (playing) R.string.pause else R.string.play),
                                        modifier = Modifier.size(36.dp),
                                    )
                                }
                            }
                        }
                    }
                    IconButton(onClick = { player.seekTo(player.currentPosition + 10_000); touched++ }) {
                        Icon(Icons.Rounded.Forward10, stringResource(R.string.ahead_10), tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                }
                if (loaded) Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 12.dp)) {
                    SeekBar(player, state, chapters, segments) { touched++ }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${formatDuration(state.positionMs / 1000)} / ${formatDuration(state.durationMs / 1000)}",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        // The chapter playing, after the time; tapping it lists them all.
                        val chapter = chapters.getOrNull(chapterIndexAt(chapters, state.positionMs / 1000))
                        Box(Modifier.weight(1f)) {
                            if (chapter != null) {
                                Row(
                                    Modifier.clip(RoundedCornerShape(8.dp)).clickable { onOpenChapters(); touched++ }.padding(horizontal = 6.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "· ${chapter.title}",
                                        color = Color.White,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.chapters_all), tint = Color.White, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                        if (captions != null && captions.tracks.isNotEmpty()) {
                            val on = captions.selected != null
                            IconButton(onClick = { captions.toggle(); touched++ }) {
                                Icon(
                                    if (on) Icons.Rounded.ClosedCaption else Icons.Rounded.ClosedCaptionDisabled,
                                    stringResource(if (on) R.string.captions_off else R.string.captions_on),
                                    tint = Color.White,
                                )
                            }
                        }
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Rounded.Settings, stringResource(R.string.player_settings), tint = Color.White)
                        }
                        IconButton(onClick = onToggleFullScreen) {
                            Icon(
                                if (fullScreen) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                                stringResource(if (fullScreen) R.string.exit_full_screen else R.string.full_screen),
                                tint = Color.White,
                            )
                        }
                    }
                }
            }
        }
        // Offered rather than done when automatic skipping is off: up above the seek bar, shown
        // whether or not the other controls are.
        val skip = if (autoSkip || !loaded) null else segmentAt(segments, state.positionMs)
        AnimatedVisibility(
            skip != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 72.dp),
        ) {
            var shown by remember { mutableStateOf(skip) }
            if (skip != null) shown = skip
            val segment = shown ?: return@AnimatedVisibility
            FilledTonalButton(onClick = { player.seekTo(segment.endMs); touched++ }, shapes = ButtonDefaults.shapes()) {
                Text("${stringResource(R.string.sponsor_skip)} · ${stringResource(categoryLabel(segment.category))}", maxLines = 1)
                Icon(Icons.Rounded.FastForward, null, Modifier.padding(start = 8.dp).size(18.dp))
            }
        }
    }

    if (showSettings && !inPip) {
        SettingsSheet(player, state, settings, captions, onDismiss = { showSettings = false })
    }
}

/**
 * The seek bar: follows playback, and while dragged shows where it will jump to. With chapters,
 * the track is split at each one and the chapter under the finger is named above it while dragging;
 * SponsorBlock's marked parts show on it in colour.
 */
@Composable
private fun SeekBar(player: Player, state: PlaybackState, chapters: List<Chapter>, segments: List<SkipSegment>, onTouch: () -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val duration = state.durationMs.coerceAtLeast(1)
    val value = if (dragging) dragValue else state.positionMs.toFloat() / duration
    val colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White, inactiveTrackColor = Color.White.copy(alpha = 0.3f))
    val interaction = remember { MutableInteractionSource() }
    val enabled = state.durationMs > 0
    val durationMs = state.durationMs
    Column {
        if (dragging && chapters.isNotEmpty()) {
            chapters.getOrNull(chapterIndexAt(chapters, (dragValue * duration / 1000).toLong()))?.let {
                Text(
                    it.title,
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
            }
        }
        // A SliderState (rather than a plain value) so the track can be drawn here, split at chapters.
        val slider = remember { SliderState() }
        SideEffect { slider.value = value.coerceIn(0f, 1f) }
        Slider(
            state = slider,
            onValueChange = {
                dragging = true
                dragValue = it
                slider.value = it
                onTouch()
            },
            onValueChangeFinished = {
                player.seekTo((dragValue * duration).toLong())
                dragging = false
            },
            enabled = enabled,
            colors = colors,
            interactionSource = interaction,
            thumb = { SliderDefaults.Thumb(interaction, colors = colors, enabled = enabled) },
            track = { state ->
                if ((chapters.size > 1 || segments.isNotEmpty()) && durationMs > 0) {
                    SeekTrack(chapters, segments, durationMs, state.value, Color.White, Color.White.copy(alpha = 0.3f))
                } else {
                    SliderDefaults.Track(state, colors = colors, enabled = enabled)
                }
            },
        )
    }
}

/** Quality, speed, captions, the sleep timer and (when the video has several) audio track, as rows of chips in a sheet that scrolls: a video can have dozens of caption languages. */
@Composable
private fun SettingsSheet(player: Player, state: PlaybackState, settings: PlayerSettings, captions: CaptionsState?, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SheetSection(stringResource(R.string.quality)) {
                settings.heights.forEach { height ->
                    FilterChip(selected = settings.height == height, onClick = { settings.onHeight(height) }, label = { Text("${height}p") })
                }
                FilterChip(selected = settings.height == 0, onClick = { settings.onHeight(0) }, label = { Text(stringResource(R.string.audio_only)) })
            }
            SheetSection(stringResource(R.string.speed)) {
                SPEEDS.forEach { speed ->
                    FilterChip(
                        selected = state.speed == speed,
                        onClick = { player.setPlaybackSpeed(speed) },
                        label = { Text(if (speed == 1f) stringResource(R.string.speed_normal) else "${speed}×") },
                    )
                }
            }
            if (captions != null && captions.tracks.isNotEmpty()) {
                SheetSection(stringResource(R.string.captions)) {
                    FilterChip(
                        selected = captions.selected == null,
                        onClick = { captions.choose(null) },
                        label = { Text(stringResource(R.string.captions_none)) },
                    )
                    captions.tracks.forEach { track ->
                        val name = if (track.autoGenerated) stringResource(R.string.captions_auto, track.label) else track.label
                        val chosen = captions.selected == track
                        FilterChip(
                            selected = chosen,
                            onClick = { captions.choose(track) },
                            label = {
                                val fromTranscript = chosen && (captions.result as? CaptionFetch.Loaded)?.fromTranscript == true
                                Text(
                                    when {
                                        chosen && captions.loading -> "$name…"
                                        fromTranscript -> stringResource(R.string.captions_transcript_chip, name)
                                        else -> name
                                    },
                                )
                            },
                        )
                    }
                }
            }
            // Sleep timer: stop after a while, or at the end of this video.
            val app = LocalContext.current.applicationContext as SiphonApplication
            val timer by app.sleepTimer.collectAsState()
            val now by produceState(System.currentTimeMillis()) { while (true) { value = System.currentTimeMillis(); delay(10_000) } }
            val left = minutesLeft(timer, now)
            SheetSection(if (left != null) stringResource(R.string.sleep_timer_left, left) else stringResource(R.string.sleep_timer)) {
                FilterChip(selected = timer == null, onClick = { app.sleepTimer.value = null }, label = { Text(stringResource(R.string.sleep_off)) })
                listOf(15, 30, 45, 60).forEach { minutes ->
                    FilterChip(
                        selected = false,
                        onClick = { app.sleepTimer.value = SleepTimer.At(System.currentTimeMillis() + minutes * 60_000L) },
                        label = { Text(stringResource(R.string.sleep_minutes, minutes)) },
                    )
                }
                FilterChip(
                    selected = timer == SleepTimer.EndOfVideo,
                    onClick = { app.sleepTimer.value = SleepTimer.EndOfVideo },
                    label = { Text(stringResource(R.string.sleep_end_of_video)) },
                )
            }
            if (settings.audioTracks.size > 1) {
                SheetSection(stringResource(R.string.audio_track)) {
                    settings.audioTracks.forEach { track ->
                        val selected = settings.audioTrack == track.key || (settings.audioTrack == null && track == settings.audioTracks.first())
                        FilterChip(selected = selected, onClick = { settings.onAudioTrack(track.key) }, label = { Text(track.label) })
                    }
                }
            }
        }
    }
}

/** A titled group of chips in the settings sheet, wrapping onto more lines as needed. */
@Composable
private fun SheetSection(title: String, chips: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 8.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { chips() }
}
