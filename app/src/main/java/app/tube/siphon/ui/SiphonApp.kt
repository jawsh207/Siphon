package app.tube.siphon.ui

import kotlinx.coroutines.launch
import app.tube.siphon.player.mediaItemForDownload
import app.tube.siphon.data.resumePositionMs
import app.tube.siphon.data.DownloadedVideo
import app.tube.siphon.data.watchedFractions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import app.tube.siphon.ui.components.LocalWatched
import app.tube.siphon.LocalIncomingLink
import app.tube.siphon.LocalInPictureInPicture
import app.tube.siphon.player.nowPlaying
import app.tube.siphon.player.sameVideo
import app.tube.siphon.ui.components.LocalScrollToTop
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.util.lerp
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.EnterTransition
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.pager.HorizontalPager
import app.tube.siphon.ui.video.categoryLabel
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.DynamicFeed
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.SmartDisplay
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.RecentActors
import androidx.compose.material.icons.filled.RecentActors
import androidx.compose.material.icons.outlined.DynamicFeed
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.ui.components.BottomBar
import app.tube.siphon.ui.components.SearchPill
import app.tube.siphon.ui.search.SearchScreen
import app.tube.siphon.ui.channel.ChannelScreen
import app.tube.siphon.ui.subscriptions.GridToggle
import app.tube.siphon.ui.settings.SettingsScreen
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.Settings
import app.tube.siphon.ui.subscriptions.SubscriptionsPrefs
import app.tube.siphon.ui.subscriptions.SubscriptionsTab
import app.tube.siphon.ui.subscriptions.rememberSubscriptionFiles
import app.tube.siphon.data.FeedVideo
import app.tube.siphon.ui.feed.FeedTab
import app.tube.siphon.ui.home.HomeState
import app.tube.siphon.ui.home.HomeTab
import app.tube.siphon.ui.history.HistoryTab
import app.tube.siphon.ui.shorts.ShortsState
import app.tube.siphon.ui.shorts.ShortsTab
import app.tube.siphon.ui.shorts.ShortsViewer
import app.tube.siphon.extract.videoIdOf
import app.tube.siphon.extract.ChannelSummary
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.PlaylistSummary
import app.tube.siphon.ui.playlist.MyPlaylistScreen
import app.tube.siphon.ui.playlist.PlaylistScreen
import app.tube.siphon.extract.Video
import app.tube.siphon.player.LocalPlayer
import app.tube.siphon.player.rememberPlayer
import app.tube.siphon.player.rememberPlaybackState
import app.tube.siphon.player.PictureOnlyOnScreen
import app.tube.siphon.ui.video.MiniPlayer
import app.tube.siphon.ui.video.MiniPlayerPull
import androidx.compose.foundation.layout.Column
import app.tube.siphon.ui.video.VideoScreen
import androidx.compose.runtime.CompositionLocalProvider
import app.tube.siphon.MainActivity
import app.tube.siphon.Shortcut
import app.tube.siphon.ui.video.findActivity
import app.tube.siphon.data.WATCH_LATER
import app.tube.siphon.data.continueWatching
import app.tube.siphon.ui.video.LocalVideoMenu
import app.tube.siphon.ui.video.VideoMenuSheet
import app.tube.siphon.ui.video.VideoMenuTarget

/** The tabs along the bottom, each with its outlined and filled (selected) icon. */
enum class Tab(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector) {
    Home(R.string.tab_home, Icons.Outlined.Home, Icons.Filled.Home),
    Feed(R.string.tab_feed, Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions),
    Shorts(R.string.tab_shorts, Icons.Outlined.SmartDisplay, Icons.Filled.SmartDisplay),
    Subscriptions(R.string.tab_subscriptions_short, Icons.Outlined.RecentActors, Icons.Filled.RecentActors),
    History(R.string.tab_history, Icons.Outlined.History, Icons.Filled.History),
}

/**
 * The app's frame: a back stack of screens, Home at the bottom. A video keeps playing when its
 * page closes, in the mini player shown above the tabs and at the bottom of other screens. Each screen's scroll position and
 * typed text are kept while another screen covers it, and dropped when it's closed. Messages
 * (with Undo where it applies) show at the bottom of whichever screen is open.
 */
@Composable
fun SiphonApp() {
    val app = LocalContext.current.applicationContext as SiphonApplication
    val stack = rememberBackStack()
    val saved = rememberSaveableStateHolder()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val messenger = remember { Messenger(snackbar, scope) }
    // The video whose menu is open, from a long press on it anywhere.
    var videoMenu by remember { mutableStateOf<VideoMenuTarget?>(null) }
    // Menus wait while the app is a picture-in-picture window, which they'd cover.
    val inPip = LocalInPictureInPicture.current
    val hidden by app.notInterested.hidden.collectAsState()
    val pull = remember { ScreenPull(scope) }
    // One connection to the playback service for the whole app.
    val player = rememberPlayer()
    val open: (Screen) -> Unit = { screen ->
        // The same thing twice is a double tap.
        if (screen != stack.last()) {
            if (screen is Screen.Video) {
                // It starts at full size whatever the last page was doing, unless it's being
                // pulled up out of the mini player, and doesn't follow a move made before it opened.
                if (!pull.opening) pull.reset()
                app.autoplayed.value = null
                // Another video goes quiet at once, rather than when this one has loaded.
                player?.takeIf { p -> p.currentMediaItem?.mediaId?.let { sameVideo(it, screen.url) } == false }?.pause()
            }
            stack.add(screen)
        }
    }
    // Closing a video's page goes back to the screen it sits over (pageBase): past any video
    // pages opened from it, so shrinking a video always lands on the same kind of screen.
    // Closing anything else goes back one screen.
    val back: () -> Unit = {
        if (stack.size > 1) {
            val to = if (stack.last() is Screen.Video) pageBase(stack) else stack.lastIndex - 1
            while (stack.lastIndex > to) {
                saved.removeState(entryKey(stack.lastIndex, stack.last()))
                stack.removeAt(stack.lastIndex)
            }
        }
    }
    // The back gesture shrinks the screen as it's dragged (Android's predictive back), then closes
    // it; letting go early puts it back. Screens' own Back handling (closing a panel, leaving full
    // screen) comes first.
    var backProgress by remember { mutableFloatStateOf(0f) }
    PredictiveBackHandler(enabled = stack.size > 1) { events ->
        try {
            events.collect { backProgress = it.progress }
            back()
        } finally {
            backProgress = 0f
        }
    }
    // Videos, channels and playlists open their page.
    val openItem: (ListItem) -> Unit = { item ->
        when (item) {
            is ChannelSummary -> open(Screen.Channel(item.url))
            is Video -> open(Screen.Video(item.url))
            is PlaylistSummary -> open(Screen.Playlist(item.url))
        }
    }
    // Home's lists, kept while the app runs so switching tabs or screens doesn't reload them.
    // Links from outside (tapped elsewhere, shared to Siphon, or a notification) open here.
    val incoming = LocalIncomingLink.current
    val pending by incoming.collectAsState()
    val notALink = stringResource(R.string.link_not_youtube)
    val nothingToContinue = stringResource(R.string.continue_nothing)
    val watchLater = stringResource(R.string.watch_later)
    LaunchedEffect(pending) {
        val text = pending ?: return@LaunchedEffect
        incoming.value = null
        // On its own, since clearing the link above ends this effect.
        scope.launch {
            when (Shortcut.of(text)) {
                Shortcut.Search -> open(Screen.Search)
                Shortcut.Continue -> {
                    val last = continueWatching(app.database.history().recent(50)).firstOrNull()
                    if (last != null) open(Screen.Video(last.url)) else messenger.show(nothingToContinue)
                }
                Shortcut.WatchLater -> {
                    app.playlists.ensureWatchLater(watchLater)
                    open(Screen.MyPlaylist(WATCH_LATER))
                }
                null -> {
                    val screen = screenForLink(text)
                    if (screen != null) open(screen) else messenger.show(notALink)
                }
            }
        }
    }
    val homeState = remember { HomeState(app, app.appScope) }
    // The Shorts tab's list, kept the same way; the viewer carries on through it.
    val shortsState = remember { ShortsState(app, homeState, app.appScope) }
    val playback = rememberPlaybackState(player)
    val context = LocalContext.current
    // A skipped SponsorBlock part says so, with Undo to go back and watch it.
    LaunchedEffect(player) {
        app.skipped.collect { (videoId, segment) ->
            val what = context.getString(categoryLabel(segment.category))
            messenger.show(context.getString(R.string.sponsor_skipped, what), context.getString(R.string.undo)) {
                // Not if another video has started since.
                player?.takeIf { it.currentMediaItem?.nowPlaying()?.videoId == videoId }?.seekTo(segment.startMs)
            }
        }
    }
    LaunchedEffect(Unit) {
        app.skipFailed.collect { forward -> messenger.show(context.getString(if (forward) R.string.next_failed else R.string.previous_failed)) }
    }
    PictureOnlyOnScreen(player)
    // Closing the picture-in-picture window closes the player: playback stops, as with the mini
    // player's Close, and so does the video's page, so the app doesn't reopen on a dead player.
    // Set here rather than by the page, since autoplay can swap the page while in the window.
    val currentPlayer by rememberUpdatedState(player)
    DisposableEffect(context) {
        val main = context.findActivity() as? MainActivity
        main?.onPictureInPictureClosed = {
            currentPlayer?.stop()
            currentPlayer?.clearMediaItems()
            if (stack.last() is Screen.Video) back()
        }
        onDispose { main?.onPictureInPictureClosed = null }
    }
    // Opening the page from the mini player. If a page is still on its way down into it, that one
    // comes back up rather than another opening on top.
    val openPlaying: (String) -> Unit = { url -> if (stack.last() is Screen.Video) pull.expand() else open(Screen.Video(url)) }
    val miniPull = remember {
        object : MiniPlayerPull {
            override fun start(url: String) {
                if (stack.last() !is Screen.Video) pull.startOpening { open(Screen.Video(url)) }
            }
            override fun drag(amount: Float) = pull.drag(amount)
            override fun release(far: Float, velocity: Float) = pull.releaseOpening(far, velocity) { if (stack.last() is Screen.Video) back() }
            override fun interrupted() = pull.expand()
        }
    }
    val miniPlayer: @Composable () -> Unit = {
        MiniPlayer(player, playback, onOpen = openPlaying, pull = miniPull)
    }

    val miniSpot = remember { MiniPlayerSpot() }
    // What each kind of screen shows.
    val screenContent: @Composable (Int, Screen) -> Unit = { index, screen ->
        when (screen) {
            Screen.Home -> Home(
                app = app,
                homeState = homeState,
                shortsState = shortsState,
                miniPlayer = miniPlayer,
                onSettings = { open(Screen.Settings) },
                onOpenItem = openItem,
                onOpenShorts = { ids, index -> open(Screen.Shorts(ids, index)) },
                onSearch = { open(Screen.Search) },
                onOpenChannel = { open(Screen.Channel(it)) },
                onOpenVideo = { open(Screen.Video(it.url)) },
                onOpenMyPlaylist = { open(Screen.MyPlaylist(it)) },
                onPlayDownload = { video ->
                    // Played from the phone, from where it was left; the page opens over it.
                    scope.launch {
                        val start = resumePositionMs(app.database.history().get(video.videoId))
                        player?.setMediaItem(mediaItemForDownload(video), start)
                        player?.prepare()
                        player?.play()
                        open(Screen.Video(video.url))
                    }
                },
            )
            Screen.Search -> SearchScreen(
                source = app.source,
                history = app.database.searches(),
                onBack = back,
                onOpen = openItem,
            )
            Screen.Settings -> SettingsScreen(app, rememberSubscriptionFiles(app.subscriptions), onBack = back)
            is Screen.Shorts -> {
                // The list as it was when opened, then whatever the tab has loaded since.
                val ids = remember(screen.ids, shortsState.items, hidden) { (screen.ids + shortsState.items.filterNot(hidden::hides).map { it.id }).distinct() }
                ShortsViewer(ids, screen.index, app, onNearEnd = shortsState::loadMore, onBack = back, onOpenChannel = { open(Screen.Channel(it)) })
            }
            is Screen.Video -> VideoScreen(
                url = screen.url,
                app = app,
                // Only while it's on top: Back may already have closed it as it was shrinking.
                onBack = { if (stack.lastIndex == index && stack.last() is Screen.Video) back() },
                videoOnTop = { stack.last() is Screen.Video },
                onFollow = { next ->
                    // Autoplay moved on: the next video's page takes this one's place.
                    saved.removeState(entryKey(stack.lastIndex, stack.last()))
                    stack[stack.lastIndex] = Screen.Video(next)
                },
                onOpenItem = openItem,
                onOpenChannel = { open(Screen.Channel(it)) },
                onOpenVideo = { open(Screen.Video(it)) },
            )
            is Screen.Playlist -> PlaylistScreen(
                url = screen.url,
                app = app,
                onBack = back,
                onOpenVideo = { open(Screen.Video(it)) },
                onOpenChannel = { open(Screen.Channel(it)) },
            )
            is Screen.MyPlaylist -> MyPlaylistScreen(screen.id, app, onBack = back, onOpenVideo = { open(Screen.Video(it)) })
            is Screen.Channel -> ChannelScreen(
                url = screen.url,
                source = app.source,
                subscriptions = app.subscriptions,
                onBack = back,
                onOpen = openItem,
            )
        }
    }

    // How far each watched video got, for the red bars on thumbnails everywhere.
    // Worked out off the main thread, and passed on only when a bar would look different.
    val watched by remember {
        app.database.history().observeProgress().map(::watchedFractions).distinctUntilChanged().flowOn(Dispatchers.Default)
    }.collectAsState(initial = emptyMap())
    CompositionLocalProvider(LocalMessenger provides messenger, LocalPlayer provides player, LocalMiniPlayerSpot provides miniSpot, LocalWatched provides watched, LocalVideoMenu provides { videoMenu = it }) {
        videoMenu?.takeIf { !inPip }?.let { VideoMenuSheet(it, app, onDismiss = { videoMenu = null }) }
        Box(Modifier.fillMaxSize()) {
            // A video's page is drawn over the screen it was opened from (or, from another video
            // or a Short, the screen those were opened from), which stays underneath: dragging the
            // page down, or the back gesture, shows it, as YouTube does.
            val overlay = stack.last() is Screen.Video && stack.size > 1
            val baseIndex = if (overlay) pageBase(stack) else stack.lastIndex
            // The page shrinks into the mini player's picture as it's pulled down (or slides off
            // the screen if there's no mini player to go to).
            val density = LocalDensity.current
            val videoTop = WindowInsets.statusBars.getTop(density).toFloat()
            val spot = miniSpot.bounds
            pull.height = if (spot != null) (spot.top - videoTop).coerceAtLeast(1f) else with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
            // Screens slide and fade on springs: a new one in from the side (a video's page up from
            // below), the closed one back out the way it came.
            AnimatedContent(
                targetState = baseIndex to stack[baseIndex],
                contentKey = { (index, screen) -> entryKey(index, screen) },
                transitionSpec = { screenTransition(initialState, targetState) },
                label = "screen",
            ) { (index, screen) ->
                Box(Modifier.fillMaxSize().followBack(if (index == stack.lastIndex) backProgress else 0f)) {
                    CompositionLocalProvider(LocalOnTop provides (index == stack.lastIndex)) {
                        saved.SaveableStateProvider(entryKey(index, screen)) { screenContent(index, screen) }
                    }
                }
            }
            // The mini player floats at the bottom of other screens; Home has it above its tabs.
            // It's drawn under a video's page too, for the page to shrink into.
            val base = stack[baseIndex]
            val floating = base is Screen.Search || base is Screen.Channel || base is Screen.Playlist || base is Screen.MyPlaylist
            if (floating) {
                CompositionLocalProvider(LocalOnTop provides !overlay) {
                    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { miniPlayer() }
                }
            }
            // The video's page over it: rises from below when opened, drops away when closed,
            // and follows a drag or the back gesture.
            var lastSize by remember { mutableIntStateOf(stack.size) }
            val grew = stack.size > lastSize
            SideEffect { lastSize = stack.size }
            AnimatedContent(
                targetState = if (overlay) stack.lastIndex to stack.last() else null,
                contentKey = { entry -> entry?.let { (index, screen) -> entryKey(index, screen) } },
                transitionSpec = {
                    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                    val fade = spring<Float>(stiffness = Spring.StiffnessMedium)
                    when {
                        // Dragged away, already off screen, or pulled up from the mini player.
                        pull.closing || pull.opening -> EnterTransition.None togetherWith ExitTransition.None
                        initialState == null && grew -> (slideInVertically(slide) { it / 4 } + fadeIn(fade)) togetherWith ExitTransition.None
                        initialState == null -> fadeIn(fade) togetherWith ExitTransition.None
                        targetState == null && !grew -> EnterTransition.None togetherWith (slideOutVertically(slide) { it / 4 } + fadeOut(fade))
                        // Another screen opened from the page, or autoplay's next video.
                        else -> fadeIn(fade) togetherWith fadeOut(fade)
                    }.using(SizeTransform(clip = false))
                },
                label = "videoPage",
            ) { entry ->
                val (index, screen) = entry ?: return@AnimatedContent
                Box(
                    Modifier.fillMaxSize()
                        .graphicsLayer {
                            val target = spot
                            if (target == null) {
                                translationY = pull.offset
                            } else {
                                // Its picture moves and shrinks onto the mini player's, and the
                                // rest of the page is cut away below the picture as it goes.
                                val f = (pull.offset / pull.height).coerceIn(0f, 1f)
                                val scale = lerp(1f, target.width / size.width, f)
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = scale
                                scaleY = scale
                                translationX = lerp(0f, target.left, f)
                                translationY = lerp(videoTop, target.top, f) - videoTop * scale
                                val bottom = lerp(size.height, videoTop + size.width * 9f / 16f, f)
                                val corner = 8.dp.toPx() * f / scale
                                shape = GenericShape { box, _ -> addRoundRect(RoundRect(0f, videoTop * f, box.width, bottom, CornerRadius(corner))) }
                                clip = f > 0f
                            }
                        }
                        .followBack(if (index == stack.lastIndex) backProgress else 0f),
                ) {
                    CompositionLocalProvider(LocalScreenPull provides pull) {
                        saved.SaveableStateProvider(entryKey(index, screen)) { screenContent(index, screen) }
                    }
                }
            }
            // Above the floating mini player, so a message doesn't cover it.
            val raise = if (floating && !overlay && playback.item != null) 74.dp else 0.dp
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = raise).padding(16.dp))
        }
    }
}

/**
 * The main screen: the search bar pinned above the current tab, and the tabs along the bottom:
 * Home, Feed, Shorts (unless turned off), Subs and History, which can also be swiped between; tapping the open
 * tab again takes it back to the top. The search bar ends
 * with Settings, and on the Subscriptions tab a list/grid switch too.
 */
@Composable
private fun Home(
    app: SiphonApplication,
    homeState: HomeState,
    shortsState: ShortsState,
    miniPlayer: @Composable () -> Unit,
    onSettings: () -> Unit,
    onOpenItem: (ListItem) -> Unit,
    onOpenShorts: (List<String>, Int) -> Unit,
    onSearch: () -> Unit,
    onOpenChannel: (String) -> Unit,
    onOpenVideo: (FeedVideo) -> Unit,
    onOpenMyPlaylist: (Long) -> Unit,
    onPlayDownload: (DownloadedVideo) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(Tab.Home) }
    val hidden by app.notInterested.hidden.collectAsState()
    val watchLater by remember { app.playlists.observeVideos(WATCH_LATER) }.collectAsState(initial = emptyList())
    val subscriptions = app.subscriptions
    val files = rememberSubscriptionFiles(subscriptions)
    val subscriptionsPrefs = remember { SubscriptionsPrefs(app) }
    var asGrid by remember { mutableStateOf(subscriptionsPrefs.asGrid) }
    // The end of the search bar: the list/grid switch on the Subscriptions tab, and Settings.
    val searchBarButtons: @Composable () -> Unit = {
        if (tab == Tab.Subscriptions) {
            GridToggle(asGrid) {
                asGrid = !asGrid
                subscriptionsPrefs.asGrid = asGrid
            }
        }
        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, stringResource(R.string.settings)) }
    }
    // The Shorts tab can be turned off in Settings.
    val shortsOn by app.feedPrefs.shortsOnFlow.collectAsState()
    val tabs = Tab.entries.filter { it != Tab.Shorts || shortsOn }
    LaunchedEffect(shortsOn) { if (!shortsOn && tab == Tab.Shorts) tab = Tab.Feed }
    // Back from another tab returns Home before leaving the app.
    BackHandler(enabled = tab != Tab.Home && LocalOnTop.current) { tab = Tab.Home }
    // The tabs sit side by side and can be swiped between. [tab] follows a swipe once it settles;
    // a tap on the bar (or Back) slides the pager to the tab chosen.
    val pager = rememberPagerState(initialPage = tabs.indexOf(tab).coerceAtLeast(0)) { tabs.size }
    val currentTabs by rememberUpdatedState(tabs)
    LaunchedEffect(pager) {
        snapshotFlow { pager.settledPage }.collect { page -> currentTabs.getOrNull(page)?.let { tab = it } }
    }
    LaunchedEffect(tab, tabs) {
        val page = tabs.indexOf(tab)
        if (page >= 0 && page != pager.currentPage) pager.animateScrollToPage(page)
    }
    // How many times each tab has been tapped again while open (see LocalScrollToTop).
    val reselected = remember { mutableStateMapOf<Tab, Int>() }
    // While a swipe is under way, the bar already shows where it's heading.
    val shownTab = if (pager.isScrollInProgress) tabs.getOrElse(pager.targetPage) { tab } else tab
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        topBar = {
            // Pinned above the tabs, as in Gallery and Contacts. The strip is opaque in the
            // background colour (status bar included) so nothing shows around the pill.
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding()) {
                SearchPill(
                    onClick = onSearch,
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    trailing = searchBarButtons,
                )
            }
        },
        bottomBar = {
            Column {
                miniPlayer()
                BottomBar {
                    tabs.forEach { entry ->
                        ShortNavigationBarItem(
                            selected = shownTab == entry,
                            // Tapping the open tab again takes its list back to the top.
                            onClick = { if (entry == tab && !pager.isScrollInProgress) reselected[entry] = (reselected[entry] ?: 0) + 1 else tab = entry },
                            icon = { Icon(if (shownTab == entry) entry.selectedIcon else entry.icon, contentDescription = null) },
                            label = { Text(stringResource(entry.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        HorizontalPager(state = pager, key = { tabs[it] }, modifier = Modifier.fillMaxSize()) { page ->
            CompositionLocalProvider(LocalScrollToTop provides (reselected[tabs[page]] ?: 0)) {
            when (tabs[page]) {
                Tab.Home -> HomeTab(
                    state = homeState,
                    watchLater = watchLater,
                    hidden = hidden,
                    onOpenVideo = { onOpenItemUrl(it, onOpenItem) },
                    onOpenItem = onOpenItem,
                    onOpenWatchLater = { onOpenMyPlaylist(WATCH_LATER) },
                    modifier = Modifier.padding(padding),
                )
                Tab.Feed -> FeedTab(
                    feed = app.database.feed(),
                    refresher = app.feedRefresher,
                    prefs = app.feedPrefs,
                    subscriptions = subscriptions,
                    channelGroups = app.channelGroups,
                    onOpen = onOpenVideo,
                    onImport = files.import,
                    modifier = Modifier.padding(padding),
                )
                Tab.Shorts -> ShortsTab(state = shortsState, hidden = hidden, onOpen = onOpenShorts, modifier = Modifier.padding(padding))
                Tab.Subscriptions -> SubscriptionsTab(
                    subscriptions = subscriptions,
                    channelGroups = app.channelGroups,
                    files = files,
                    asGrid = asGrid,
                    onOpen = { onOpenChannel(it.url) },
                    modifier = Modifier.padding(padding),
                )
                Tab.History -> HistoryTab(
                    history = app.database.history(),
                    keepingHistory = app.playerPrefs.keepHistory,
                    playlists = app.playlists,
                    onOpen = { onOpenItemUrl(it, onOpenItem) },
                    onOpenPlaylist = onOpenMyPlaylist,
                    downloads = app.downloads,
                    onPlayDownload = onPlayDownload,
                    modifier = Modifier.padding(padding),
                )
            }
            }
        }
    }
}

/** Opens a video known only by its address, the same way as one from a list. */
private fun onOpenItemUrl(url: String, onOpenItem: (ListItem) -> Unit) {
    onOpenItem(Video(url, videoIdOf(url) ?: url, "", "", null, null, -1, -1, null, null, isShort = false, isLive = false))
}

/**
 * How one screen gives way to the next, on springs from the theme's expressive motion: opening a
 * screen slides it in from the end and nudges the old one the other way; a video's page rises from
 * below; closing reverses whichever it was. Replacing the top screen (autoplay moving to the next
 * video) cross-fades.
 */
private fun AnimatedContentTransitionScope<Pair<Int, Screen>>.screenTransition(
    from: Pair<Int, Screen>,
    to: Pair<Int, Screen>,
): ContentTransform {
    val slide = spring<IntOffset>(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
    val fade = spring<Float>(stiffness = Spring.StiffnessMedium)
    return when {
        to.first == from.first -> fadeIn(fade) togetherWith fadeOut(fade)
        to.first > from.first && to.second is Screen.Video ->
            (slideInVertically(slide) { it / 4 } + fadeIn(fade)) togetherWith fadeOut(fade)
        to.first < from.first && from.second is Screen.Video ->
            fadeIn(fade) togetherWith (slideOutVertically(slide) { it / 4 } + fadeOut(fade))
        to.first > from.first ->
            (slideInHorizontally(slide) { it / 4 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { -it / 10 } + fadeOut(fade))
        else ->
            (slideInHorizontally(slide) { -it / 10 } + fadeIn(fade)) togetherWith (slideOutHorizontally(slide) { it / 4 } + fadeOut(fade))
    }.using(SizeTransform(clip = false)).apply { targetContentZIndex = to.first.toFloat() }
}

/**
 * The key a screen's saved state is kept under: its place in the stack and what it is, so a screen
 * replaced in place (autoplay's next video) doesn't share state with the one it replaces, even
 * while both show during the cross-fade.
 */
private fun entryKey(index: Int, screen: Screen): String = "$index|${screen.encode()}"

/**
 * Follows the back gesture while it's dragged ([progress] 0 to 1): a little smaller and to the
 * side, with rounded corners.
 */
private fun Modifier.followBack(progress: Float): Modifier = graphicsLayer {
    scaleX = 1f - 0.08f * progress
    scaleY = 1f - 0.08f * progress
    translationX = 24.dp.toPx() * progress
    shape = RoundedCornerShape(32.dp * progress)
    clip = progress > 0f
}

/**
 * Where a video's page on top of [stack] sits: the nearest screen below it that isn't another
 * video's page or the Shorts viewer (both of which play), so Home at worst.
 */
private fun pageBase(stack: List<Screen>): Int =
    (stack.lastIndex - 1 downTo 0).firstOrNull { stack[it] !is Screen.Video && stack[it] !is Screen.Shorts } ?: 0
