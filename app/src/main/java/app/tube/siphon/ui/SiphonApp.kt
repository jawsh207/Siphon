package app.tube.siphon.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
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
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.outlined.Subscriptions
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.tube.siphon.extract.ChannelSummary
import app.tube.siphon.extract.ListItem
import app.tube.siphon.extract.Video
import app.tube.siphon.player.LocalPlayer
import app.tube.siphon.player.rememberPlayer
import app.tube.siphon.player.rememberPlaybackState
import app.tube.siphon.player.PlaybackCare
import app.tube.siphon.ui.video.MiniPlayer
import androidx.compose.foundation.layout.Column
import app.tube.siphon.ui.video.VideoScreen
import androidx.compose.runtime.CompositionLocalProvider

/** The three tabs along the bottom, each with its outlined and filled (selected) icon. */
enum class Tab(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector, @StringRes val empty: Int) {
    Feed(R.string.tab_feed, Icons.Outlined.ViewAgenda, Icons.Filled.ViewAgenda, R.string.feed_empty),
    Subscriptions(R.string.tab_subscriptions, Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions, R.string.subscriptions_empty),
    Library(R.string.tab_library, Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary, R.string.library_empty),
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
    val open: (Screen) -> Unit = { stack.add(it) }
    val back: () -> Unit = {
        if (stack.size > 1) {
            saved.removeState(stack.lastIndex)
            stack.removeAt(stack.lastIndex)
        }
    }
    BackHandler(enabled = stack.size > 1, onBack = back)
    val notYet = stringResource(R.string.not_yet)
    // Videos and channels open their page; playlist pages are a later build step.
    val openItem: (ListItem) -> Unit = { item ->
        when (item) {
            is ChannelSummary -> open(Screen.Channel(item.url))
            is Video -> open(Screen.Video(item.url))
            else -> messenger.show(notYet)
        }
    }
    // One connection to the playback service for the whole app, and the care it gets anywhere
    // (history, recovering stuck playback).
    val player = rememberPlayer()
    val playback = rememberPlaybackState(player)
    PlaybackCare(player, app)
    val miniPlayer: @Composable () -> Unit = {
        MiniPlayer(player, playback, onOpen = { open(Screen.Video(it)) })
    }

    CompositionLocalProvider(LocalMessenger provides messenger, LocalPlayer provides player) {
        Box(Modifier.fillMaxSize()) {
            saved.SaveableStateProvider(stack.lastIndex) {
                when (val screen = stack.last()) {
                    Screen.Home -> Home(
                        app = app,
                        miniPlayer = miniPlayer,
                        onSettings = { open(Screen.Settings) },
                        onSearch = { open(Screen.Search) },
                        onOpenChannel = { open(Screen.Channel(it)) },
                        onOpenVideo = { open(Screen.Video(it.url)) },
                    )
                    Screen.Search -> SearchScreen(
                        source = app.source,
                        history = app.database.searches(),
                        onBack = back,
                        onOpen = openItem,
                    )
                    Screen.Settings -> SettingsScreen(app, rememberSubscriptionFiles(app.subscriptions), onBack = back)
                    is Screen.Video -> VideoScreen(
                        url = screen.url,
                        app = app,
                        onBack = back,
                        onOpenItem = openItem,
                        onOpenChannel = { open(Screen.Channel(it)) },
                        onOpenVideo = { open(Screen.Video(it)) },
                    )
                    is Screen.Channel -> ChannelScreen(
                        url = screen.url,
                        source = app.source,
                        subscriptions = app.subscriptions,
                        onBack = back,
                        onOpen = openItem,
                    )
                }
            }
            // The mini player floats at the bottom of other screens; Home has it above its tabs,
            // and the video page doesn't need it.
            val top = stack.last()
            if (top is Screen.Search || top is Screen.Channel) {
                Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { miniPlayer() }
            }
            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(16.dp))
        }
    }
}

/**
 * The main screen: the search bar pinned above the current tab, and the tabs along the bottom.
 * The search bar ends with Settings, and on the Subscriptions tab a list/grid switch too.
 * Library is a placeholder for now.
 */
@Composable
private fun Home(app: SiphonApplication, miniPlayer: @Composable () -> Unit, onSettings: () -> Unit, onSearch: () -> Unit, onOpenChannel: (String) -> Unit, onOpenVideo: (FeedVideo) -> Unit) {
    var tab by rememberSaveable { mutableStateOf(Tab.Feed) }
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
    // Back from another tab returns to the Feed before leaving the app.
    BackHandler(enabled = tab != Tab.Feed) { tab = Tab.Feed }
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
                    Tab.entries.forEach { entry ->
                        ShortNavigationBarItem(
                            selected = tab == entry,
                            onClick = { tab = entry },
                            icon = { Icon(if (tab == entry) entry.selectedIcon else entry.icon, contentDescription = null) },
                            label = { Text(stringResource(entry.label)) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        AnimatedContent(targetState = tab, transitionSpec = { fadeIn() togetherWith fadeOut() }, label = "tab") { shown ->
            when (shown) {
                Tab.Feed -> FeedTab(
                    feed = app.database.feed(),
                    refresher = app.feedRefresher,
                    prefs = app.feedPrefs,
                    subscriptions = subscriptions,
                    onOpen = onOpenVideo,
                    onImport = files.import,
                    modifier = Modifier.padding(padding),
                )
                Tab.Subscriptions -> SubscriptionsTab(
                    subscriptions = subscriptions,
                    files = files,
                    asGrid = asGrid,
                    onOpen = { onOpenChannel(it.url) },
                    modifier = Modifier.padding(padding),
                )
                else -> Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(shown.empty),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
