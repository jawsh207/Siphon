package app.tube.siphon.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.ui.components.BottomBar

/** The three tabs along the bottom, each with its outlined and filled (selected) icon. */
enum class Tab(@StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector, @StringRes val empty: Int) {
    Feed(R.string.tab_feed, Icons.Outlined.ViewAgenda, Icons.Filled.ViewAgenda, R.string.feed_empty),
    Subscriptions(R.string.tab_subscriptions, Icons.Outlined.Subscriptions, Icons.Filled.Subscriptions, R.string.subscriptions_empty),
    Library(R.string.tab_library, Icons.Outlined.VideoLibrary, Icons.Filled.VideoLibrary, R.string.library_empty),
}

/**
 * The app's frame: the current tab above the bottom bar. The tabs are placeholders for now,
 * each saying what will appear there; the screens arrive in later build steps.
 */
@Composable
fun SiphonApp() {
    var tab by rememberSaveable { mutableStateOf(Tab.Feed) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
        bottomBar = {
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
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) {
            Text(
                stringResource(tab.empty),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

