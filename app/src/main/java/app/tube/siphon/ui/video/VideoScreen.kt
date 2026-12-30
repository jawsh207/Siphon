package app.tube.siphon.ui.video

import app.tube.siphon.player.mediaItemForDownload
import app.tube.siphon.ui.LocalScreenPull
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import app.tube.siphon.extract.CaptionFetch
import app.tube.siphon.extract.chapterIndexAt
import app.tube.siphon.extract.Chapter
import androidx.compose.material3.ButtonDefaults
import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.text.format.DateUtils
import android.util.Rational
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import app.tube.siphon.LocalInPictureInPicture
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.DownloadedVideo
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.data.Playlists
import app.tube.siphon.extract.PlaylistSummary
import app.tube.siphon.extract.playlistIdOf
import app.tube.siphon.player.PlayQueue
import app.tube.siphon.ui.playlist.SaveToPlaylistSheet
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.WatchLater
import androidx.compose.material3.FilterChip
import app.tube.siphon.data.WATCH_LATER
import app.tube.siphon.data.resumePositionMs
import app.tube.siphon.data.timestampSeconds
import app.tube.siphon.extract.Comment
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.VideoDetails
import app.tube.siphon.extract.availableHeights
import app.tube.siphon.extract.AudioKind
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.StreamOption
import app.tube.siphon.extract.Video
import app.tube.siphon.extract.audioTrackKey
import app.tube.siphon.extract.audioTracks
import app.tube.siphon.extract.channelIdOf
import app.tube.siphon.extract.choosePlayback
import app.tube.siphon.extract.videoIdOf
import app.tube.siphon.player.LocalPlayer
import app.tube.siphon.player.isDownload
import app.tube.siphon.player.mediaItemFor
import app.tube.siphon.player.nowPlaying
import app.tube.siphon.player.rememberPlaybackState
import app.tube.siphon.player.sameVideo
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.rememberBroughtBack
import app.tube.siphon.ui.components.Avatar
import app.tube.siphon.ui.components.ErrorState
import app.tube.siphon.ui.components.ListItemRow
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.compactCount
import app.tube.siphon.ui.components.currentLocale
import app.tube.siphon.ui.components.subscribersText
import java.text.NumberFormat
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** What the area under the video shows. */
private sealed interface Panel {
    /** The video's details, description, top comment and up next. */
    data object Details : Panel

    /** All comments. */
    data object Comments : Panel

    /** One comment's replies. */
    data class Replies(val comment: Comment) : Panel
}

/**
 * A video's page. The video stays pinned at the top while everything under it scrolls: title,
 * views, likes and dislikes, the date, the channel with a Subscribe button, the description
 * (timestamps seek, YouTube links open in the app), the top comment and "Up next". Comments and
 * their replies open in place of the details, still under the video.
 *
 * Playback runs in [app.tube.siphon.player.PlaybackService], so it continues with the screen off
 * and in the background, and keeps going when this page closes: Back (or the arrow on the video)
 * shrinks it to the mini player. Leaving the app while a video plays here shrinks it to a
 * picture-in-picture window; closing that window stops it (SiphonApp). Turning the phone sideways
 * (or the full-screen button) shows the video alone. Quality, speed and audio track are in the player's
 * settings. Saving to the history, recovering stuck playback and autoplay happen app-wide
 * (PlaybackCare); when autoplay moves on from this video, [onFollow] opens the next one in its
 * place. [videoOnTop] says whether the page in front is a video's, asked as this one closes.
 */
@Composable
fun VideoScreen(
    url: String,
    app: SiphonApplication,
    onBack: () -> Unit,
    onFollow: (String) -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenVideo: (String) -> Unit,
    videoOnTop: () -> Boolean,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val player = LocalPlayer.current
    val playback = rememberPlaybackState(player)
    val uriHandler = LocalUriHandler.current
    val inPip = LocalInPictureInPicture.current
    val locale = currentLocale()
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val state = remember(url) { VideoState(url, app.source, app.votes.takeIf { app.playerPrefs.showDislikes }, scope) }
    LaunchedEffect(state) { state.load() }
    val details = state.details
    LaunchedEffect(details) { details?.let { app.relatedCache[it.video.url] = it.related } }
    // When autoplay moves on from this video, the page moves on with it.
    val autoplayed by app.autoplayed.collectAsState()
    LaunchedEffect(autoplayed) {
        val (from, to) = autoplayed ?: return@LaunchedEffect
        if (sameVideo(from, url)) {
            app.autoplayed.value = null
            onFollow(to)
        }
    }
    // Coming back to the video that's playing keeps its sound-only and audio track choices.
    val playingThis = player?.currentMediaItem?.takeIf { sameVideo(it.mediaId, url) }?.nowPlaying()
    var panel by remember { mutableStateOf<Panel>(Panel.Details) }
    var showChapters by remember { mutableStateOf(false) }
    var showQueue by remember { mutableStateOf(false) }
    val skips by app.skipSegments.collectAsState()
    val captions = rememberCaptions(url, details?.captions.orEmpty(), app)
    // When captions can't be shown, say why rather than showing nothing.
    val messenger = LocalMessenger.current
    val captionProblem = when (val result = captions.result) {
        CaptionFetch.Empty -> stringResource(R.string.captions_empty)
        CaptionFetch.NeedsToken -> stringResource(R.string.captions_token)
        is CaptionFetch.Failed -> if (result.code == 0) stringResource(R.string.captions_offline) else stringResource(R.string.captions_failed, result.code)
        is CaptionFetch.Loaded -> if (result.fromTranscript) stringResource(R.string.captions_transcript, captions.selected?.label.orEmpty()) else null
        else -> null
    }
    LaunchedEffect(captions.result) { captionProblem?.let { messenger.show(it) } }
    var maxHeight by remember { mutableStateOf(app.playerPrefs.maxHeight) }
    var audioOnly by rememberSaveable { mutableStateOf(playingThis?.audioOnly ?: false) }
    var audioTrack by rememberSaveable { mutableStateOf(playingThis?.audioTrack) }
    var playError by remember { mutableStateOf<String?>(null) }
    var pipAllowed by remember { mutableStateOf(true) }

    BackHandler(enabled = panel != Panel.Details) {
        panel = if (panel is Panel.Replies) Panel.Comments else Panel.Details
    }
    // Sideways shows the video alone; Back returns to upright first.
    BackHandler(enabled = landscape) { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT }
    val toggleFullScreen = {
        activity?.requestedOrientation = if (landscape) {
            ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
    }

    // The notification needs Android 13's permission; asked once, the first time a video plays.
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (!app.playerPrefs.askedForNotifications &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            app.playerPrefs.askedForNotifications = true
            askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // The time in the link this page was opened with. Used once: coming back to the page later
    // carries on from where the video was left.
    var linkTime by rememberSaveable { mutableStateOf(videoIdOf(url)?.let { timestampSeconds(url, it) }) }
    fun takeLinkTime(): Long? = linkTime?.let { seconds ->
        linkTime = null
        seconds * 1000
    }

    // A downloaded video plays from the phone (unless sound alone was saved, the picture is wanted
    // and YouTube can be asked for it).
    fun saved(): DownloadedVideo? =
        videoIdOf(url)?.let(app.downloads::find)?.takeIf { !it.audioOnly || audioOnly || state.error is SourceException.Offline }

    fun playSaved(p: Player, video: DownloadedVideo, startAtMs: Long?, start: Boolean = true) {
        playError = null
        scope.launch {
            val from = startAtMs ?: takeLinkTime() ?: resumePositionMs(app.database.history().get(video.videoId))
            p.setMediaItem(mediaItemForDownload(video, audioOnly), from)
            p.prepare()
            if (start) p.play()
        }
    }

    // Whether to start playing by itself: always, but for a page Android closed the app under.
    var broughtBack by rememberBroughtBack(app.run)
    fun startsByItself(): Boolean = !broughtBack.also { broughtBack = false }

    fun isLoaded(p: Player) = p.currentMediaItem?.mediaId?.let { sameVideo(it, url) } == true && p.playbackState != Player.STATE_IDLE

    // How far this video had got when it's still the player's, even after a failure.
    fun placeIn(p: Player): Long? = p.currentPosition.takeIf { at -> at > 0 && p.currentMediaItem?.mediaId?.let { sameVideo(it, url) } == true }

    // Starts (or restarts, after a quality or track change) playback once the details and the
    // player are ready: from the phone if it's downloaded, unless something the download doesn't
    // have was asked for ([stream]). Without [start], a paused video stays paused.
    fun play(details: VideoDetails, startAtMs: Long?, stream: Boolean = false, start: Boolean = true) {
        val p = player ?: return
        if (!stream) saved()?.let { return playSaved(p, it, startAtMs, start) }
        val plan = choosePlayback(details.streams, details.video.isLive, maxHeight, audioOnly, audioTrack)
        if (plan == null) {
            playError = context.getString(R.string.play_no_streams)
            return
        }
        playError = null
        scope.launch {
            // A live stream is joined as it is now, not from the oldest part still offered.
            val from = when {
                details.video.isLive -> C.TIME_UNSET
                else -> startAtMs ?: takeLinkTime() ?: resumePositionMs(app.database.history().get(details.video.id))
            }
            p.setMediaItem(mediaItemFor(details, plan, audioTrack), from)
            p.prepare()
            if (start) p.play()
        }
    }

    // After a choice in the settings sheet: the same video from the same place.
    fun replay(stream: Boolean) {
        val d = details ?: return
        val p = player ?: return
        play(d, placeIn(p), stream, start = !isLoaded(p) || p.playWhenReady)
    }
    // A link with a time in it, to the video that's already in the player, goes there.
    LaunchedEffect(player) {
        val p = player ?: return@LaunchedEffect
        if (!isLoaded(p)) return@LaunchedEffect
        val time = takeLinkTime() ?: return@LaunchedEffect
        p.seekTo(time)
        p.play()
    }
    LaunchedEffect(details, player) {
        val d = details ?: return@LaunchedEffect
        val p = player ?: return@LaunchedEffect
        // Already playing this video (opened again from the mini player, say): leave it be.
        if (isLoaded(p) || saved() != null) return@LaunchedEffect
        // Trying again after a failure carries on from where it stopped.
        play(d, placeIn(p), start = startsByItself())
    }
    // A downloaded one starts without waiting for its page, which may never come offline.
    LaunchedEffect(player, state.error) {
        val p = player ?: return@LaunchedEffect
        val video = saved() ?: return@LaunchedEffect
        if (!isLoaded(p)) playSaved(p, video, null, startsByItself())
    }
    // A playlist's video that can't be watched (deleted, private) gives way to the next one.
    LaunchedEffect(state.error) {
        if (state.error !is SourceException.Unavailable || saved() != null) return@LaunchedEffect
        val queue = app.queue.value?.takeIf { it.isCurrent(url) } ?: return@LaunchedEffect
        val next = queue.next ?: return@LaunchedEffect
        app.queue.value = queue.advanced()
        onFollow(next.url)
    }

    // Failures, with the server's status (403, 404…), which says more than the error's category.
    val failed = stringResource(R.string.play_failed)
    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                if (p.currentMediaItem?.mediaId?.let { sameVideo(it, url) } != true) return
                val http = generateSequence(error as Throwable) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                // Which server said no tells YouTube's video servers apart from its other ones.
                playError = "$failed (${http?.let { "HTTP ${it.responseCode}, ${it.dataSpec.uri.host}" } ?: error.errorCodeName})"
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) playError = null
            }
        }
        p.addListener(listener)
        onDispose { p.removeListener(listener) }
    }

    DisposableEffect(Unit) {
        onDispose {
            // Another video's page taking this one's place (autoplay) keeps full screen as it is.
            if (videoOnTop()) return@onDispose
            activity?.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Leaving the app while a video plays here turns it into a picture-in-picture window.
    LifecycleResumeEffect(Unit) {
        pipAllowed = true
        onPauseOrDispose {}
    }
    LaunchedEffect(playback.isPlaying, pipAllowed, audioOnly) {
        activity?.setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAutoEnterEnabled(playback.isPlaying && pipAllowed && !audioOnly && app.playerPrefs.pictureInPicture)
                .setAspectRatio(Rational(16, 9))
                .build(),
        )
    }

    // Sideways: the system bars hide so the video fills the screen.
    DisposableEffect(landscape, activity) {
        val window = activity?.window
        val insets = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (landscape) {
            insets?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            insets?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            insets?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (!videoOnTop()) insets?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Links in the description and comments: a time in this video seeks to it, another video, a
    // channel or a playlist opens in the app, anything else in the browser.
    val onLink: (String) -> Unit = { link ->
        val id = details?.video?.id
        val seconds = id?.let { timestampSeconds(link, it) }
        when {
            seconds != null -> player?.seekTo(seconds * 1000)
            videoIdOf(link) != null -> onOpenVideo(link)
            channelIdOf(link) != null -> onOpenChannel(link)
            playlistIdOf(link) != null -> onOpenItem(PlaylistSummary(link, "", null, null, -1))
            else -> runCatching { uriHandler.openUri(link) }
        }
    }

    // The playlist being played through, shown above the details while this is its current video.
    val queue by app.queue.collectAsState()

    val kindWords = mapOf(
        AudioKind.Original to stringResource(R.string.audio_original),
        AudioKind.Dubbed to stringResource(R.string.audio_dubbed),
        AudioKind.Descriptive to stringResource(R.string.audio_described),
    )
    // A download plays at the quality it was saved in.
    val savedQuality = playback.item?.takeIf { it.isDownload() && sameVideo(it.mediaId, url) }?.let { saved()?.quality }?.takeIf { it > 0 }
    val settings = remember(details, player, maxHeight, audioOnly, audioTrack, locale, savedQuality) {
        val streams = details?.streams
        PlayerSettings(
            prefs = app.playerPrefs,
            heights = streams?.let(::availableHeights).orEmpty(),
            height = if (audioOnly) 0 else savedQuality ?: streams?.let { s -> availableHeights(s).firstOrNull { it <= maxHeight } } ?: maxHeight,
            onHeight = { height ->
                audioOnly = height == 0
                if (height > 0) {
                    maxHeight = height
                    app.playerPrefs.maxHeight = height
                }
                replay(stream = height > 0 && saved()?.quality != height)
            },
            audioTracks = streams?.let { audioTracks(it.audio) }.orEmpty().map { AudioChoice(audioTrackKey(it), audioTrackLabel(it, locale, kindWords)) },
            audioTrack = audioTrack,
            onAudioTrack = { key ->
                audioTrack = key
                replay(stream = true)
            },
        )
    }

    // Until this page's video is in the player, what's there is another one: its picture and
    // controls don't belong here.
    val loaded = playback.item?.mediaId?.let { sameVideo(it, url) } == true

    val fullScreen = landscape || inPip
    // A Surface, so text on the page takes the theme's colours.
    val pageColor = if (fullScreen) Color.Black else MaterialTheme.colorScheme.background
    val pull = LocalScreenPull.current
    Column(Modifier.fillMaxSize()) {
    if (!fullScreen) {
        // The strip behind the status bar fades out as the page is dragged down, so what moves
        // is the video and what's under it, with the screen below showing above.
        Box(
            Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars)
                .graphicsLayer { alpha = 1f - ((pull?.offset ?: 0f) / 32.dp.toPx()).coerceIn(0f, 1f) }
                .background(pageColor),
        )
    }
    Surface(color = pageColor, modifier = Modifier.fillMaxWidth().weight(1f)) {
        Column(Modifier.fillMaxSize()) {
            Box(
                if (fullScreen) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (player != null) {
                    VideoPlayer(
                        player = player,
                        state = playback,
                        settings = settings,
                        fullScreen = landscape,
                        inPip = inPip,
                        onToggleFullScreen = toggleFullScreen,
                        onMinimize = onBack,
                        modifier = Modifier.fillMaxSize(),
                        chapters = details?.chapters.orEmpty(),
                        onOpenChapters = { showChapters = true },
                        segments = skips?.takeIf { it.first == details?.video?.id }?.second.orEmpty(),
                        autoSkip = app.playerPrefs.sponsorAutoSkip,
                        captions = captions,
                        staysOpen = videoOnTop,
                        loaded = loaded,
                    )
                }
                val error = playError
                if (error != null && !inPip) {
                    Column(Modifier.background(Color.Black.copy(alpha = 0.8f)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { state.load(fresh = true) }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.try_again)) }
                    }
                } else if (player == null || (state.error == null && !loaded)) {
                    LoadingIndicator()
                }
            }
            val playing = queue?.takeIf { it.isCurrent(url) }
            // Sheets wait while this is a picture-in-picture window, which they'd cover.
            if (showQueue && playing != null && !inPip) {
                QueueSheet(
                    queue = playing,
                    onChange = { app.queue.value = it },
                    onPlay = { index ->
                        showQueue = false
                        app.queue.value = playing.copy(index = index)
                        onOpenVideo(playing.videos[index].url)
                    },
                    onDismiss = { showQueue = false },
                )
            }
            val chapters = details?.chapters.orEmpty()
            if (showChapters && chapters.isNotEmpty() && !inPip) {
                ChaptersSheet(
                    chapters,
                    current = chapterIndexAt(chapters, playback.positionMs / 1000),
                    onSeek = { player?.seekTo(it.startSeconds * 1000L) },
                    onDismiss = { showChapters = false },
                )
            }
            // Playing again after fresh stream addresses arrive from Try again.
            LaunchedEffect(details) {
                if (playError != null && details != null) play(details, player?.currentPosition)
            }

            if (!fullScreen) {
                val loadError = state.error
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        details == null && loadError != null -> ErrorState(loadError, { state.load(fresh = true) })
                        details == null -> {}
                        else -> when (val shown = panel) {
                            Panel.Details -> Details(
                                details = details,
                                state = state,
                                subscriptions = app.subscriptions,
                                onBackground = {
                                    // Keep playing with the app out of sight, without picture-in-picture.
                                    pipAllowed = false
                                    activity?.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
                                    activity?.moveTaskToBack(true)
                                },
                                playlists = app.playlists,
                                queue = queue?.takeIf { it.isCurrent(url) },
                                onSkip = {
                                    // If it isn't loaded there's nothing to leave: go to the next one's page.
                                    if (player?.let { isLoaded(it) && app.skipper.next(it) } != true) {
                                        app.queue.value?.takeIf { it.isCurrent(url) && it.next != null }?.let { q ->
                                            app.queue.value = q.advanced()
                                            onFollow(q.next!!.url)
                                        }
                                    }
                                },
                                onOpenQueue = { showQueue = true },
                                onShare = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_SUBJECT, details.video.title)
                                        .putExtra(Intent.EXTRA_TEXT, details.video.url)
                                    context.startActivity(Intent.createChooser(send, null))
                                },
                                onOpenChannel = onOpenChannel,
                                onOpenComments = { panel = Panel.Comments },
                                chapterPlaying = if (loaded) chapterIndexAt(details.chapters, playback.positionMs / 1000) else -1,
                                onSeekChapter = { player?.seekTo(it.startSeconds * 1000L) },
                                onOpenChapters = { showChapters = true },
                                onOpenItem = onOpenItem,
                                onLink = onLink,
                            )
                            Panel.Comments -> CommentsPanel(
                                title = stringResource(R.string.comments),
                                list = state.comments,
                                onClose = { panel = Panel.Details },
                                closeIsBack = false,
                                onOpenReplies = { panel = Panel.Replies(it) },
                                onLink = onLink,
                            )
                            is Panel.Replies -> {
                                val replies = remember(shown.comment) { state.replies(shown.comment) }
                                if (replies != null) {
                                    CommentsPanel(
                                        title = stringResource(R.string.replies_title),
                                        list = replies,
                                        onClose = { panel = Panel.Comments },
                                        closeIsBack = true,
                                        onOpenReplies = {},
                                        onLink = onLink,
                                        replyingTo = shown.comment,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
}

/**
 * What to call an audio track: its language in the phone's language, and whether it's the
 * original, a dub or a described version ([kinds] gives those words).
 */
private fun audioTrackLabel(option: StreamOption, locale: java.util.Locale, kinds: Map<AudioKind, String>): String {
    val language = option.audioLanguage?.let { java.util.Locale.forLanguageTag(it).getDisplayName(locale) }?.ifBlank { null }
    val kind = option.audioKind?.let(kinds::get)
    return listOfNotNull(language, kind?.let { "($it)" }).joinToString(" ").ifBlank { option.label }
}

/** The scrolling details under the video. */
@Composable
private fun Details(
    details: VideoDetails,
    state: VideoState,
    subscriptions: Subscriptions,
    playlists: Playlists,
    queue: PlayQueue?,
    onSkip: () -> Unit,
    onOpenQueue: () -> Unit,
    onBackground: () -> Unit,
    onShare: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenComments: () -> Unit,
    chapterPlaying: Int,
    onSeekChapter: (Chapter) -> Unit,
    onOpenChapters: () -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onLink: (String) -> Unit,
) {
    val video = details.video
    val locale = currentLocale()
    val votes = state.voteCounts
    val likes = if (details.likeCount >= 0) details.likeCount else votes?.likes ?: -1
    val dislikes = votes?.dislikes ?: -1
    var expanded by rememberSaveable(video.url) { mutableStateOf(false) }
    val description = rememberRichText(details.description, details.descriptionIsHtml, onLink)
    val date = video.uploadedAt?.atZone(ZoneId.systemDefault())?.let { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale).format(it) }

    val app = LocalContext.current.applicationContext as SiphonApplication
    val scope = rememberCoroutineScope()
    var saving by remember { mutableStateOf(false) }
    if (saving) SaveToPlaylistSheet(playlists, video.toPlaylistEntry(), onDismiss = { saving = false })
    val containing by remember(video.id) { playlists.observeContaining(video.id) }.collectAsState(initial = emptyList())
    val later = WATCH_LATER in containing
    val watchLater = stringResource(R.string.watch_later)
    val hidden by app.notInterested.hidden.collectAsState()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
        if (queue != null) item(key = "queue") { QueueBanner(queue, onSkip, onOpenQueue) }
        item(key = "title") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(video.title, style = MaterialTheme.typography.titleLarge)
                val line = listOfNotNull(
                    if (video.viewCount >= 0) pluralStringResource(R.plurals.views, video.viewCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), compactCount(video.viewCount, locale)) else null,
                    // "1 hr. ago" from the exact time when it's known; YouTube's own wording otherwise.
                    video.uploadedAt?.let {
                        DateUtils.getRelativeTimeSpanString(it.toEpochMilli(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS, DateUtils.FORMAT_ABBREV_RELATIVE).toString()
                    } ?: video.uploadedText,
                )
                if (line.isNotEmpty()) {
                    Text(line.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AssistChip(
                    onClick = {},
                    label = { Text(if (likes >= 0) compactCount(likes, locale) else stringResource(R.string.likes)) },
                    leadingIcon = { Icon(Icons.Rounded.ThumbUp, stringResource(R.string.likes), Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = {},
                    label = { Text(if (dislikes >= 0) compactCount(dislikes, locale) else "–") },
                    leadingIcon = { Icon(Icons.Rounded.ThumbDown, stringResource(R.string.dislikes), Modifier.size(18.dp)) },
                )
                FilterChip(
                    selected = later,
                    onClick = { scope.launch { if (later) playlists.remove(WATCH_LATER, video.id) else playlists.addToWatchLater(watchLater, video.toPlaylistEntry()) } },
                    label = { Text(watchLater) },
                    leadingIcon = { Icon(if (later) Icons.Rounded.Check else Icons.Rounded.WatchLater, null, Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = { saving = true },
                    label = { Text(stringResource(R.string.save)) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null, Modifier.size(18.dp)) },
                )
                // A live stream has no end to save up to.
                if (!video.isLive) DownloadChip(details, app.downloads)
                AssistChip(
                    onClick = onBackground,
                    label = { Text(stringResource(R.string.play_in_background)) },
                    leadingIcon = { Icon(Icons.Rounded.Headphones, null, Modifier.size(18.dp)) },
                )
                AssistChip(
                    onClick = onShare,
                    label = { Text(stringResource(R.string.share)) },
                    leadingIcon = { Icon(Icons.Rounded.Share, null, Modifier.size(18.dp)) },
                )
            }
        }
        item(key = "channel") { ChannelLine(details, subscriptions, onOpenChannel) }
        item(key = "description") {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Column(Modifier.clickable { expanded = !expanded }.padding(12.dp).animateContentSize()) {
                    val exact = listOfNotNull(
                        if (video.viewCount >= 0) pluralStringResource(R.plurals.views, video.viewCount.coerceAtMost(Int.MAX_VALUE.toLong()).toInt(), NumberFormat.getIntegerInstance(locale).format(video.viewCount)) else null,
                        date,
                    )
                    if (exact.isNotEmpty()) Text(exact.joinToString(" · "), style = MaterialTheme.typography.labelLarge)
                    if (details.description.isNotBlank()) {
                        Text(
                            description,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (votes != null) {
                        Text(
                            stringResource(R.string.votes_source),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        if (details.chapters.size > 1) {
            item(key = "chapters") { ChaptersCard(details.chapters, chapterPlaying, onSeekChapter, onOpenChapters) }
        }
        item(key = "comments") { CommentsCard(state, onOpenComments, onLink) }
        val related = details.related.filterNot { it is Video && hidden.hides(it) }
        if (related.isNotEmpty()) {
            item(key = "upnext") { SectionHeader(stringResource(R.string.up_next)) }
            items(related, key = { "related:${it.url}" }) { item -> ListItemRow(item, onClick = { onOpenItem(item) }, suggested = true) }
        }
    }
}

/** The channel: picture, name and subscribers (tap to open its page), and Subscribe. */
@Composable
private fun ChannelLine(details: VideoDetails, subscriptions: Subscriptions, onOpenChannel: (String) -> Unit) {
    val video = details.video
    val channelUrl = video.channelUrl
    val channelId = channelUrl?.let(::channelIdOf)
    val scope = rememberCoroutineScope()
    // For Undo, which can be tapped after this page has closed.
    val app = LocalContext.current.applicationContext as SiphonApplication
    val messenger = LocalMessenger.current
    val subscribedFlow = remember(channelId) { channelId?.let(subscriptions::observeIsSubscribed) ?: flowOf(false) }
    val subscribed by subscribedFlow.collectAsState(initial = false)
    val unsubscribedText = stringResource(R.string.unsubscribed, video.channelName)
    val undo = stringResource(R.string.undo)
    Row(
        Modifier.fillMaxWidth().clickable(enabled = channelUrl != null) { channelUrl?.let(onOpenChannel) }.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Avatar(details.channelAvatarUrl, video.channelName, Modifier.size(40.dp))
        Column(Modifier.weight(1f)) {
            Text(video.channelName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subscribersText(details.channelSubscriberCount)?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (channelId != null && channelUrl != null) {
            if (subscribed) {
                FilledTonalButton(shapes = ButtonDefaults.shapes(), onClick = {
                    scope.launch {
                        val removed = subscriptions.unsubscribe(channelId) ?: return@launch
                        messenger.show(unsubscribedText, undo) { app.appScope.launch { subscriptions.restore(removed) } }
                    }
                }) { Text(stringResource(R.string.subscribed)) }
            } else {
                Button(shapes = ButtonDefaults.shapes(), onClick = {
                    scope.launch { subscriptions.subscribe(channelId, channelUrl, video.channelName, details.channelAvatarUrl) }
                }) { Text(stringResource(R.string.subscribe)) }
            }
        }
    }
}

/**
 * Shown while a playlist plays through: its name, where in it this video is, and what's next,
 * with a button to skip to it.
 */
@Composable
private fun QueueBanner(queue: PlayQueue, onSkip: () -> Unit, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.queue_position, queue.title, queue.index + 1, queue.videos.size),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    queue.next?.let { stringResource(R.string.queue_next, it.title) } ?: stringResource(R.string.queue_last),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (queue.next != null) {
                IconButton(onClick = onSkip) { Icon(Icons.Rounded.SkipNext, stringResource(R.string.queue_skip)) }
            }
        }
    }
}

/** A card with the first comment, opening all comments when tapped. */
@Composable
private fun CommentsCard(state: VideoState, onOpen: () -> Unit, onLink: (String) -> Unit) {
    val comments = state.comments
    val first = comments.items.firstOrNull()
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(stringResource(R.string.comments), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 12.dp))
            when {
                first != null -> Box(Modifier.padding(end = 0.dp)) { CommentRow(first, onOpenReplies = null, onLink = onLink) }
                comments.loading || !comments.started -> Text(
                    stringResource(R.string.comments_loading),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
                else -> Text(
                    stringResource(if (comments.error != null) R.string.comments_failed else R.string.comments_none_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
            }
        }
    }
}

/** The activity a context belongs to, for picture-in-picture and screen orientation. */
internal tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
