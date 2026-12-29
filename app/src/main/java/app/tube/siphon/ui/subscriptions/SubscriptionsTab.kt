package app.tube.siphon.ui.subscriptions

import app.tube.siphon.ui.components.rememberTopListState
import app.tube.siphon.ui.components.rememberTopGridState
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.BuildConfig
import app.tube.siphon.R
import app.tube.siphon.data.ChannelGroups
import app.tube.siphon.data.NotASubscriptionFile
import app.tube.siphon.data.Subscription
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.data.readSubscriptionFile
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.components.Avatar
import app.tube.siphon.ui.components.EmptyState
import app.tube.siphon.ui.components.SEGMENT_GAP
import app.tube.siphon.ui.components.segmentShape
import app.tube.siphon.ui.playlist.NameDialog
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The largest subscription file read; NewPipe's are a few hundred bytes per channel. */
private const val MAX_FILE_BYTES = 8 * 1024 * 1024

/**
 * The Subscriptions tab: every subscribed channel by name, as a grouped list or (with [asGrid]) a
 * grid of pictures; tapping one opens its page. Chips across the top choose a group to show, change it, or make a
 * new one. With none yet, it offers to import them from
 * NewPipe.
 */
@Composable
fun SubscriptionsTab(
    subscriptions: Subscriptions,
    channelGroups: ChannelGroups,
    files: SubscriptionFiles,
    asGrid: Boolean,
    onOpen: (Subscription) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val all by remember { subscriptions.observeAll() }.collectAsState(initial = null)
    val groups by remember { channelGroups.observeAll() }.collectAsState(initial = emptyList())
    var groupId by rememberSaveable { mutableStateOf<Long?>(null) }
    var editing by remember { mutableStateOf(false) }
    var naming by remember { mutableStateOf(false) }
    val everyone = all ?: return
    if (everyone.isEmpty()) {
        EmptyState(
            Icons.Rounded.Subscriptions,
            stringResource(R.string.subscriptions_empty_title),
            stringResource(R.string.subscriptions_empty_body),
            modifier,
            action = { Button(onClick = files.import) { Text(stringResource(R.string.import_newpipe)) } },
        )
        return
    }
    // A group deleted while chosen counts as All.
    val group = groups.firstOrNull { it.id == groupId }
    if (group != null && editing) GroupSheet(group, everyone, channelGroups, onDismiss = { editing = false })
    if (naming) {
        NameDialog(
            title = stringResource(R.string.group_new),
            initial = "",
            // A new group opens for choosing its channels.
            onConfirm = { name -> scope.launch { groupId = channelGroups.create(name); editing = true } },
            onDismiss = { naming = false },
        )
    }
    Column(modifier.fillMaxSize()) {
        GroupChips(groups, group, onSelect = { groupId = it?.id }, onEdit = { editing = true }, onNew = { naming = true })
        Channels(if (group == null) everyone else everyone.filter { it.channelId in group.channelIds }, asGrid, onOpen)
    }
}

/** The channels in [list], as a grouped list or a grid; a group with none in it says so. */
@Composable
private fun Channels(list: List<Subscription>, asGrid: Boolean, onOpen: (Subscription) -> Unit) {
    if (list.isEmpty()) {
        EmptyState(Icons.Rounded.Subscriptions, stringResource(R.string.group_empty_title), stringResource(R.string.group_empty_body))
        return
    }
    if (asGrid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            state = rememberTopGridState(),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            gridItems(list, key = { it.channelId }) { sub ->
                Surface(
                    onClick = { onOpen(sub) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceBright,
                    modifier = Modifier.animateItem(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Avatar(sub.avatarUrl, sub.name, Modifier.size(64.dp))
                        Text(
                            sub.name,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 2,
                            minLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
            }
        }
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        state = rememberTopListState(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
    ) {
        itemsIndexed(list, key = { _, sub -> sub.channelId }) { index, sub ->
            Surface(
                onClick = { onOpen(sub) },
                shape = segmentShape(index, list.size),
                color = MaterialTheme.colorScheme.surfaceBright,
                modifier = Modifier.animateItem().fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Avatar(sub.avatarUrl, sub.name, Modifier.size(40.dp))
                    Text(
                        sub.name,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp),
                    )
                }
            }
        }
    }
}

/** The Subscriptions tab's button for the end of the search bar: switching between list and grid. */
@Composable
fun GridToggle(asGrid: Boolean, onToggle: () -> Unit) {
    IconButton(onClick = onToggle) {
        Icon(
            if (asGrid) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
            stringResource(if (asGrid) R.string.show_as_list else R.string.show_as_grid),
        )
    }
}

/** Starts importing (picking a file) and exporting (choosing where to save one). */
class SubscriptionFiles(val import: () -> Unit, val export: () -> Unit)

/**
 * Sets up importing and exporting subscription files through Android's file picker, so any
 * folder or cloud drive the phone has can be used. Both use NewPipe's format: NewPipe's
 * Settings → Content → Export subscriptions makes a file Siphon imports, and Siphon's export
 * imports into NewPipe. The outcome is shown as a message.
 */
@Composable
fun rememberSubscriptionFiles(subscriptions: Subscriptions): SubscriptionFiles {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val messenger = LocalMessenger.current
    val resources = context.resources

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val message = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val bytes = input.readNBytes(MAX_FILE_BYTES + 1)
                        if (bytes.size > MAX_FILE_BYTES) throw NotASubscriptionFile("Too big")
                        bytes.decodeToString()
                    } ?: throw IOException("Couldn't open the file")
                }
                val file = withContext(Dispatchers.Default) { readSubscriptionFile(text) }
                val added = subscriptions.import(file)
                val already = file.channels.size - added
                when {
                    file.channels.isEmpty() -> resources.getString(R.string.import_none)
                    added == 0 -> resources.getQuantityString(R.plurals.import_all_there, already, already)
                    else -> resources.getQuantityString(R.plurals.import_done, added, added)
                }
            } catch (_: NotASubscriptionFile) {
                resources.getString(R.string.import_not_a_file)
            } catch (_: IOException) {
                resources.getString(R.string.import_failed)
            }
            messenger.show(message)
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val message = try {
                val text = subscriptions.export(BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.encodeToByteArray()) }
                        ?: throw IOException("Couldn't open the file")
                }
                resources.getString(R.string.export_done)
            } catch (_: IOException) {
                resources.getString(R.string.export_failed)
            }
            messenger.show(message)
        }
    }

    return remember(importLauncher, exportLauncher) {
        SubscriptionFiles(
            // NewPipe's exports are .json, but some file managers report them as plain bytes.
            import = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) },
            export = { exportLauncher.launch("siphon-subscriptions-${LocalDate.now()}.json") },
        )
    }
}

/** Whether the Subscriptions tab shows a grid, remembered in the app's preferences. */
class SubscriptionsPrefs(context: android.content.Context) {
    private val prefs = context.getSharedPreferences("subscriptions", android.content.Context.MODE_PRIVATE)

    /** Grid (true) or list (false, the default). */
    var asGrid: Boolean
        get() = prefs.getBoolean("asGrid", false)
        set(value) = prefs.edit().putBoolean("asGrid", value).apply()
}
