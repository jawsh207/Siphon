package app.tube.siphon.ui.video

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
import android.view.ViewGroup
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
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.ThumbDown
import androidx.compose.material.icons.rounded.ThumbUp
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.HttpDataSource
import androidx.media3.ui.PlayerView
import app.tube.siphon.LocalInPictureInPicture
import app.tube.siphon.MainActivity
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.data.WatchEntry
import app.tube.siphon.data.isFinished
import app.tube.siphon.data.resumePositionMs
import app.tube.siphon.data.timestampSeconds
import app.tube.siphon.extract.Comment
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.VideoDetails
import app.tube.siphon.extract.availableHeights
import app.tube.siphon.extract.channelIdOf
import app.tube.siphon.extract.choosePlayback
import app.tube.siphon.extract.videoIdOf
import app.tube.siphon.player.LocalPlayer
import app.tube.siphon.player.mediaItemFor
import app.tube.siphon.ui.LocalMessenger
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
import kotlinx.coroutines.delay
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
 * and in the background. Leaving the app while a video plays shrinks it to a picture-in-picture
 * window; closing that window pauses it. Turning the phone sideways (or the full-screen button)
 * shows the video alone. Playback resumes where it was left, and the position is saved to the
 * history every few seconds; leaving the page stops it.
 */
@Composable
fun VideoScreen(
    url: String,
    app: SiphonApplication,
    onBack: () -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenVideo: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val player = LocalPlayer.current
    val messenger = LocalMessenger.current
    val uriHandler = LocalUriHandler.current
    val inPip = LocalInPictureInPicture.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val state = remember(url) { VideoState(url, app.source, app.votes, scope) }
    LaunchedEffect(state) { state.load() }
    val details = state.details
    var panel by remember { mutableStateOf<Panel>(Panel.Details) }
    var maxHeight by remember { mutableStateOf(app.playerPrefs.maxHeight) }
    var audioOnly by rememberSaveable { mutableStateOf(false) }
    var playError by remember { mutableStateOf<String?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var pipAllowed by remember { mutableStateOf(true) }
    // The player as it is now, for code that runs later (saving on leaving, closing the window).
    val currentPlayer by rememberUpdatedState(player)

    BackHandler(enabled = panel != Panel.Details) {
        panel = if (panel is Panel.Replies) Panel.Comments else Panel.Details
    }
    // Sideways shows the video alone; Back returns to upright first.
    BackHandler(enabled = landscape) { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT }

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

    // Starts (or switches quality of) playback once both the details and the player are ready.
    fun play(details: VideoDetails, startAtMs: Long?) {
        val p = player ?: return
        val plan = choosePlayback(details.streams, details.video.isLive, maxHeight, audioOnly)
        if (plan == null) {
            playError = context.getString(R.string.play_no_streams)
            return
        }
        playError = null
        scope.launch {
            val start = startAtMs ?: when {
                details.startPositionSeconds > 0 -> details.startPositionSeconds * 1000
                else -> resumePositionMs(app.database.history().get(details.video.id))
            }
            p.setMediaItem(mediaItemFor(details, plan), start)
            p.prepare()
            p.play()
        }
    }
    LaunchedEffect(details, player) {
        val d = details ?: return@LaunchedEffect
        val p = player ?: return@LaunchedEffect
        // Already playing this video (coming back from another app, say): leave it be.
        if (p.currentMediaItem?.mediaId == d.video.url && p.playbackState != Player.STATE_IDLE) return@LaunchedEffect
        play(d, null)
    }

    // Player events: whether it's playing (for picture-in-picture), and failures.
    val failed = stringResource(R.string.play_failed)
    DisposableEffect(player) {
        val p = player ?: return@DisposableEffect onDispose {}
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlayerError(error: PlaybackException) {
                // The server's status (403, 404…) says much more than the error's category.
                val http = generateSequence(error as Throwable) { it.cause }
                    .filterIsInstance<HttpDataSource.InvalidResponseCodeException>().firstOrNull()
                playError = "$failed (${http?.let { "HTTP ${it.responseCode}" } ?: error.errorCodeName})"
            }
        }
        p.addListener(listener)
        isPlaying = p.isPlaying
        onDispose { p.removeListener(listener) }
    }

    // History: recorded when playback starts, and where it is every few seconds and on leaving.
    fun saveProgress() {
        val d = state.details ?: return
        val p = currentPlayer ?: return
        if (p.currentMediaItem?.mediaId != d.video.url) return
        val position = p.currentPosition
        val duration = if (p.duration > 0) p.duration else d.video.durationSeconds * 1000
        val entry = WatchEntry(
            videoId = d.video.id,
            url = d.video.url,
            title = d.video.title,
            channelName = d.video.channelName,
            channelUrl = d.video.channelUrl,
            thumbnailUrl = d.video.thumbnailUrl,
            durationSeconds = if (duration > 0) duration / 1000 else d.video.durationSeconds,
            positionMs = position,
            finished = isFinished(position, duration),
            lastWatchedAt = System.currentTimeMillis(),
        )
        app.appScope.launch { app.database.history().upsert(entry) }
    }
    LaunchedEffect(details, player, isPlaying) {
        while (isPlaying) {
            saveProgress()
            delay(5_000)
        }
    }
    DisposableEffect(Unit) {
        val main = activity as? MainActivity
        main?.onPictureInPictureClosed = { currentPlayer?.pause() }
        onDispose {
            saveProgress()
            currentPlayer?.stop()
            currentPlayer?.clearMediaItems()
            main?.onPictureInPictureClosed = null
            activity?.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Leaving the app while a video plays turns it into a picture-in-picture window.
    LifecycleResumeEffect(Unit) {
        pipAllowed = true
        onPauseOrDispose {}
    }
    LaunchedEffect(isPlaying, pipAllowed, audioOnly) {
        activity?.setPictureInPictureParams(
            PictureInPictureParams.Builder()
                .setAutoEnterEnabled(isPlaying && pipAllowed && !audioOnly)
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
        onDispose { insets?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Links in the description and comments: a time in this video seeks to it, another video or a
    // channel opens in the app, anything else in the browser.
    val onLink: (String) -> Unit = { link ->
        val id = details?.video?.id
        val seconds = id?.let { timestampSeconds(link, it) }
        when {
            seconds != null -> player?.seekTo(seconds * 1000)
            videoIdOf(link) != null -> onOpenVideo(link)
            channelIdOf(link) != null -> onOpenChannel(link)
            else -> runCatching { uriHandler.openUri(link) }
        }
    }

    val fullScreen = landscape || inPip
    // A Surface, so text on the page takes the theme's colours.
    Surface(color = if (fullScreen) Color.Black else MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Box(
                if (fullScreen) Modifier.fillMaxSize() else Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f).background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (player != null) {
                    AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                                setShowNextButton(false)
                                setShowPreviousButton(false)
                                setShowSubtitleButton(true)
                                keepScreenOn = true
                                setFullscreenButtonClickListener { goFullScreen ->
                                    activity?.requestedOrientation = if (goFullScreen) {
                                        ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                    } else {
                                        ActivityInfo.SCREEN_ORIENTATION_USER_PORTRAIT
                                    }
                                }
                            }
                        },
                        update = { view ->
                            view.player = player
                            view.useController = !inPip
                            view.setFullscreenButtonState(landscape)
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val error = playError
                if (error != null && !inPip) {
                    Column(Modifier.background(Color.Black.copy(alpha = 0.8f)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error, color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = { state.load() }, modifier = Modifier.padding(top = 8.dp)) { Text(stringResource(R.string.try_again)) }
                    }
                } else if (player == null || (details == null && state.error == null)) {
                    LoadingIndicator()
                }
                if (!fullScreen) {
                    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.TopStart)) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back), tint = Color.White)
                    }
                }
            }
            // Playing again after fresh stream addresses arrive from Try again.
            LaunchedEffect(details) {
                if (playError != null && details != null) play(details, player?.currentPosition)
            }

            if (!fullScreen) {
                val loadError = state.error
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        details == null && loadError != null -> ErrorState(loadError, state::load)
                        details == null -> {}
                        else -> when (val shown = panel) {
                            Panel.Details -> Details(
                                details = details,
                                state = state,
                                subscriptions = app.subscriptions,
                                heights = remember(details) { availableHeights(details.streams) },
                                maxHeight = if (audioOnly) 0 else maxHeight,
                                onQuality = { height ->
                                    audioOnly = height == 0
                                    if (height > 0) {
                                        maxHeight = height
                                        app.playerPrefs.maxHeight = height
                                    }
                                    play(details, player?.currentPosition)
                                },
                                onBackground = {
                                    // Keep playing with the app out of sight, without picture-in-picture.
                                    pipAllowed = false
                                    activity?.setPictureInPictureParams(PictureInPictureParams.Builder().setAutoEnterEnabled(false).build())
                                    activity?.moveTaskToBack(true)
                                },
                                onShare = {
                                    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                                        .putExtra(Intent.EXTRA_SUBJECT, details.video.title)
                                        .putExtra(Intent.EXTRA_TEXT, details.video.url)
                                    context.startActivity(Intent.createChooser(send, null))
                                },
                                onOpenChannel = onOpenChannel,
                                onOpenComments = { panel = Panel.Comments },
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

/** The scrolling details under the video. */
@Composable
private fun Details(
    details: VideoDetails,
    state: VideoState,
    subscriptions: Subscriptions,
    heights: List<Int>,
    maxHeight: Int,
    onQuality: (Int) -> Unit,
    onBackground: () -> Unit,
    onShare: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenComments: () -> Unit,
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

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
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
                QualityChip(heights, maxHeight, onQuality)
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
        item(key = "comments") { CommentsCard(state, onOpenComments, onLink) }
        val related = details.related
        if (related.isNotEmpty()) {
            item(key = "upnext") { SectionHeader(stringResource(R.string.up_next)) }
            items(related, key = { "related:${it.url}" }) { item -> ListItemRow(item, onClick = { onOpenItem(item) }) }
        }
    }
}

/** The quality menu: each height the video has, and sound only. */
@Composable
private fun QualityChip(heights: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val audioOnlyLabel = stringResource(R.string.audio_only)
    Box {
        AssistChip(
            onClick = { open = true },
            label = { Text(if (selected == 0) audioOnlyLabel else "${heights.firstOrNull { it <= selected } ?: selected}p") },
            leadingIcon = { Icon(Icons.Rounded.HighQuality, stringResource(R.string.quality), Modifier.size(18.dp)) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            heights.forEach { height ->
                DropdownMenuItem(
                    text = { Text("${height}p") },
                    trailingIcon = { if (height == selected) Icon(Icons.Rounded.Check, null) },
                    onClick = {
                        open = false
                        onSelect(height)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(audioOnlyLabel) },
                trailingIcon = { if (selected == 0) Icon(Icons.Rounded.Check, null) },
                onClick = {
                    open = false
                    onSelect(0)
                },
            )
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
                FilledTonalButton(onClick = {
                    scope.launch {
                        val removed = subscriptions.unsubscribe(channelId) ?: return@launch
                        messenger.show(unsubscribedText, undo) { scope.launch { subscriptions.restore(removed) } }
                    }
                }) { Text(stringResource(R.string.subscribed)) }
            } else {
                Button(onClick = {
                    scope.launch { subscriptions.subscribe(channelId, channelUrl, video.channelName, details.channelAvatarUrl) }
                }) { Text(stringResource(R.string.subscribe)) }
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
private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
