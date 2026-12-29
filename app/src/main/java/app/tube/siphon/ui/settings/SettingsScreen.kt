package app.tube.siphon.ui.settings

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.tube.siphon.data.RestoreResult
import app.tube.siphon.data.Backup
import androidx.compose.material.icons.outlined.SettingsBackupRestore
import androidx.compose.material.icons.outlined.Save
import android.content.pm.PackageManager
import android.Manifest
import androidx.core.content.ContextCompat
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.ui.platform.LocalContext
import android.net.Uri
import android.content.Intent
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.material.icons.outlined.Link
import app.tube.siphon.ui.video.categoryColor
import app.tube.siphon.ui.video.categoryLabel
import app.tube.siphon.extract.SegmentCategory
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Checkbox
import androidx.compose.material.icons.outlined.FastForward
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.MoneyOff
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.ClosedCaption
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.HighQuality
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.ManageSearch
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SmartDisplay
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.Upload
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.YoutubeSearchedFor
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tube.siphon.BuildConfig
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.data.FeedWorker
import app.tube.siphon.ui.LocalMessenger
import app.tube.siphon.ui.components.ListRow
import app.tube.siphon.ui.components.SEGMENT_GAP
import app.tube.siphon.ui.components.SectionHeader
import app.tube.siphon.ui.components.segmentShape
import app.tube.siphon.ui.subscriptions.SubscriptionFiles
import java.util.Locale
import kotlinx.coroutines.launch

/** The qualities offered as the default, tallest first. */
private val QUALITIES = listOf(2160, 1440, 1080, 720, 480, 360)

/** The background refresh choices, in hours; 0 is off. */
private val REFRESH_HOURS = listOf(0, 1, 3, 6, 12)

/** Where Siphon's source code is published. */
private const val SOURCE_URL = "https://github.com/jawsh207/Siphon"

/** Which choice dialog is open, if any. */
private enum class Dialog { Quality, Refresh, SponsorCategories, ClearHistory, ClearSearches, Restore, Hidden, PlaybackLog, Licenses }

/**
 * The app's settings, opened from the gear in the search bar, as grouped lists like Gallery's:
 * Playback (default quality, captions, autoplay, picture-in-picture, dislikes), SponsorBlock (on or
 * off, what to skip, skip automatically or offer a button), Links (letting Siphon open YouTube
 * links), Backup (everything to one file and back), Feed (Shorts, upload notifications, background
 * refresh), Subscriptions (import and export), History (keep it, clear it, clear searches, what's
 * hidden from suggestions) and
 * About (version, YouTube support version, source code, licences). Each change is saved at once.
 */
@Composable
fun SettingsScreen(app: SiphonApplication, files: SubscriptionFiles, onBack: () -> Unit) {
    val player = app.playerPrefs
    val feed = app.feedPrefs
    val scope = rememberCoroutineScope()
    val messenger = LocalMessenger.current
    val uriHandler = LocalUriHandler.current
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var maxHeight by remember { mutableStateOf(player.maxHeight) }
    var captionsOn by remember { mutableStateOf(player.captionsOn) }
    var pip by remember { mutableStateOf(player.pictureInPicture) }
    var autoplay by remember { mutableStateOf(player.autoplay) }
    var dislikes by remember { mutableStateOf(player.showDislikes) }
    var sponsorBlock by remember { mutableStateOf(player.sponsorBlock) }
    var sponsorCategories by remember { mutableStateOf(player.sponsorCategories) }
    var sponsorAuto by remember { mutableStateOf(player.sponsorAutoSkip) }
    var shorts by remember { mutableStateOf(feed.shortsOn) }
    var notify by remember { mutableStateOf(feed.notifyUploads) }
    val backups = rememberBackups()
    var refreshHours by remember { mutableStateOf(feed.refreshHours) }
    var keepHistory by remember { mutableStateOf(player.keepHistory) }
    val hidden by remember { app.notInterested.all }.collectAsState(initial = emptyList())
    val historyCleared = stringResource(R.string.settings_history_cleared)
    val searchesCleared = stringResource(R.string.settings_searches_cleared)
    val captionLanguage = Locale.getDefault().displayLanguage
    val refreshText = @Composable { hours: Int ->
        if (hours == 0) stringResource(R.string.settings_refresh_off) else androidx.compose.ui.res.pluralStringResource(R.plurals.settings_refresh_every, hours, hours)
    }

    // "Settings" starts large and shrinks into the bar as the list scrolls up. The bar stays in the
    // background colour, so the list scrolls behind it without a tint change.
    val collapse = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(collapse.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.settings)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back)) } },
                scrollBehavior = collapse,
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        val row = Modifier.padding(horizontal = 16.dp)
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(SEGMENT_GAP),
        ) {
            item(key = "playback") { SectionHeader(stringResource(R.string.settings_playback)) }
            item(key = "quality") {
                ListRow(
                    Icons.Outlined.HighQuality, stringResource(R.string.settings_quality), segmentShape(0, 5), row,
                    summary = "${maxHeight}p",
                    onClick = { dialog = Dialog.Quality },
                )
            }
            item(key = "captions") {
                ListRow(
                    Icons.Outlined.ClosedCaption, stringResource(R.string.settings_captions), segmentShape(1, 5), row,
                    summary = stringResource(R.string.settings_captions_summary, captionLanguage),
                    onClick = { captionsOn = !captionsOn; player.captionsOn = captionsOn },
                    trailing = { Switch(checked = captionsOn, onCheckedChange = { captionsOn = it; player.captionsOn = it }) },
                )
            }
            item(key = "autoplay") {
                ListRow(
                    Icons.Outlined.SkipNext, stringResource(R.string.settings_autoplay), segmentShape(2, 5), row,
                    summary = stringResource(R.string.settings_autoplay_summary),
                    onClick = { autoplay = !autoplay; player.autoplay = autoplay },
                    trailing = { Switch(checked = autoplay, onCheckedChange = { autoplay = it; player.autoplay = it }) },
                )
            }
            item(key = "pip") {
                ListRow(
                    Icons.Outlined.PictureInPictureAlt, stringResource(R.string.settings_pip), segmentShape(3, 5), row,
                    summary = stringResource(R.string.settings_pip_summary),
                    onClick = { pip = !pip; player.pictureInPicture = pip },
                    trailing = { Switch(checked = pip, onCheckedChange = { pip = it; player.pictureInPicture = it }) },
                )
            }
            item(key = "dislikes") {
                ListRow(
                    Icons.Outlined.ThumbDown, stringResource(R.string.settings_dislikes), segmentShape(4, 5), row,
                    summary = stringResource(R.string.settings_dislikes_summary),
                    onClick = { dislikes = !dislikes; player.showDislikes = dislikes },
                    trailing = { Switch(checked = dislikes, onCheckedChange = { dislikes = it; player.showDislikes = it }) },
                )
            }

            // SponsorBlock's choices apply from the next video that starts.
            item(key = "sponsorblock") { SectionHeader(stringResource(R.string.settings_sponsorblock)) }
            item(key = "sponsor-on") {
                ListRow(
                    Icons.Outlined.MoneyOff, stringResource(R.string.settings_sponsor_on), segmentShape(0, 3), row,
                    summary = stringResource(R.string.settings_sponsor_on_summary),
                    onClick = { sponsorBlock = !sponsorBlock; player.sponsorBlock = sponsorBlock },
                    trailing = { Switch(checked = sponsorBlock, onCheckedChange = { sponsorBlock = it; player.sponsorBlock = it }) },
                )
            }
            item(key = "sponsor-categories") {
                ListRow(
                    Icons.Outlined.Checklist, stringResource(R.string.settings_sponsor_categories), segmentShape(1, 3), row,
                    summary = SegmentCategory.entries.filter { it in sponsorCategories }.map { stringResource(categoryLabel(it)) }.joinToString(", "),
                    onClick = { dialog = Dialog.SponsorCategories },
                )
            }
            item(key = "sponsor-auto") {
                ListRow(
                    Icons.Outlined.FastForward, stringResource(R.string.settings_sponsor_auto), segmentShape(2, 3), row,
                    summary = stringResource(R.string.settings_sponsor_auto_summary),
                    onClick = { sponsorAuto = !sponsorAuto; player.sponsorAutoSkip = sponsorAuto },
                    trailing = { Switch(checked = sponsorAuto, onCheckedChange = { sponsorAuto = it; player.sponsorAutoSkip = it }) },
                )
            }

            item(key = "feed") { SectionHeader(stringResource(R.string.tab_feed)) }
            item(key = "shorts") {
                ListRow(
                    Icons.Outlined.SmartDisplay, stringResource(R.string.settings_shorts), segmentShape(0, 3), row,
                    summary = stringResource(R.string.settings_shorts_summary),
                    onClick = { shorts = !shorts; feed.shortsOn = shorts },
                    trailing = { Switch(checked = shorts, onCheckedChange = { shorts = it; feed.shortsOn = it }) },
                )
            }
            item(key = "refresh") {
                ListRow(
                    Icons.Outlined.Refresh, stringResource(R.string.settings_refresh), segmentShape(1, 3), row,
                    summary = refreshText(refreshHours),
                    onClick = { dialog = Dialog.Refresh },
                )
            }

            item(key = "notify") {
                // Turning them on asks for Android's notification permission if it isn't granted.
                val context = LocalContext.current
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (!granted) { notify = false; feed.notifyUploads = false } }
                val turn: (Boolean) -> Unit = { on ->
                    notify = on
                    feed.notifyUploads = on
                    if (on && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                }
                ListRow(
                    Icons.Outlined.Notifications, stringResource(R.string.settings_notify), segmentShape(2, 3), row,
                    summary = stringResource(R.string.settings_notify_summary),
                    onClick = { turn(!notify) },
                    trailing = { Switch(checked = notify, onCheckedChange = turn) },
                )
            }

            item(key = "subscriptions") { SectionHeader(stringResource(R.string.tab_subscriptions)) }
            item(key = "import") {
                ListRow(
                    Icons.Outlined.Download, stringResource(R.string.import_newpipe), segmentShape(0, 2), row,
                    summary = stringResource(R.string.settings_import_summary),
                    onClick = files.import,
                )
            }
            item(key = "export") {
                ListRow(
                    Icons.Outlined.Upload, stringResource(R.string.export_subscriptions), segmentShape(1, 2), row,
                    summary = stringResource(R.string.settings_export_summary),
                    onClick = files.export,
                )
            }

            // Everything in one file: the only copy there is besides Android's own backups.
            item(key = "backup") { SectionHeader(stringResource(R.string.settings_backup)) }
            item(key = "backup-write") {
                ListRow(
                    Icons.Outlined.Save, stringResource(R.string.settings_backup_write), segmentShape(0, 2), row,
                    summary = stringResource(R.string.settings_backup_write_summary),
                    onClick = { backups.write() },
                )
            }
            item(key = "backup-restore") {
                ListRow(
                    Icons.Outlined.SettingsBackupRestore, stringResource(R.string.settings_backup_restore), segmentShape(1, 2), row,
                    summary = stringResource(R.string.settings_backup_restore_summary),
                    onClick = { dialog = Dialog.Restore },
                )
            }

            item(key = "history") { SectionHeader(stringResource(R.string.settings_history)) }
            item(key = "keep-history") {
                ListRow(
                    Icons.Outlined.History, stringResource(R.string.settings_keep_history), segmentShape(0, 4), row,
                    summary = stringResource(R.string.settings_keep_history_summary),
                    onClick = { keepHistory = !keepHistory; player.keepHistory = keepHistory },
                    trailing = { Switch(checked = keepHistory, onCheckedChange = { keepHistory = it; player.keepHistory = it }) },
                )
            }
            item(key = "clear-history") {
                ListRow(Icons.Outlined.DeleteSweep, stringResource(R.string.settings_clear_history), segmentShape(1, 4), row, onClick = { dialog = Dialog.ClearHistory })
            }
            item(key = "clear-searches") {
                ListRow(Icons.Outlined.YoutubeSearchedFor, stringResource(R.string.clear_history), segmentShape(2, 4), row, onClick = { dialog = Dialog.ClearSearches })
            }
            item(key = "hidden") {
                ListRow(
                    Icons.Outlined.VisibilityOff, stringResource(R.string.settings_hidden), segmentShape(3, 4), row,
                    summary = if (hidden.isEmpty()) stringResource(R.string.settings_hidden_none) else androidx.compose.ui.res.pluralStringResource(R.plurals.settings_hidden_count, hidden.size, hidden.size),
                    onClick = { dialog = Dialog.Hidden },
                )
            }

            // YouTube links open in YouTube's app until the user lets Siphon have them, in Android's
            // "Open by default" page for the app.
            item(key = "links") { SectionHeader(stringResource(R.string.settings_links)) }
            item(key = "open-links") {
                val context = LocalContext.current
                ListRow(
                    Icons.Outlined.Link, stringResource(R.string.settings_open_links), segmentShape(0, 1), row,
                    summary = stringResource(R.string.settings_open_links_summary),
                    onClick = {
                        runCatching {
                            context.startActivity(
                                Intent(android.provider.Settings.ACTION_APP_OPEN_BY_DEFAULT_SETTINGS, Uri.parse("package:${context.packageName}")),
                            )
                        }
                    },
                )
            }

            item(key = "about") { SectionHeader(stringResource(R.string.settings_about)) }
            item(key = "version") {
                ListRow(Icons.Outlined.Info, stringResource(R.string.settings_version), segmentShape(0, 5), row, summary = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            }
            item(key = "extractor") {
                ListRow(
                    Icons.Outlined.ManageSearch, stringResource(R.string.settings_youtube_support), segmentShape(1, 5), row,
                    summary = stringResource(R.string.settings_youtube_support_summary, BuildConfig.EXTRACTOR_VERSION),
                )
            }
            item(key = "playback-log") {
                ListRow(
                    Icons.AutoMirrored.Outlined.ReceiptLong, stringResource(R.string.settings_playback_log), segmentShape(2, 5), row,
                    summary = stringResource(R.string.settings_playback_log_summary),
                    onClick = { dialog = Dialog.PlaybackLog },
                )
            }
            item(key = "source") {
                ListRow(
                    Icons.Outlined.Code, stringResource(R.string.settings_source), segmentShape(3, 5), row,
                    summary = SOURCE_URL.removePrefix("https://"),
                    onClick = { runCatching { uriHandler.openUri(SOURCE_URL) } },
                )
            }
            item(key = "licenses") {
                ListRow(
                    Icons.Outlined.Balance, stringResource(R.string.settings_licenses), segmentShape(4, 5), row,
                    summary = stringResource(R.string.settings_licenses_summary),
                    onClick = { dialog = Dialog.Licenses },
                )
            }
        }
    }

    when (dialog) {
        Dialog.Quality -> Choice(
            title = stringResource(R.string.settings_quality),
            options = QUALITIES.map { it to "${it}p" },
            selected = maxHeight,
            onPick = { maxHeight = it; player.maxHeight = it },
            onDismiss = { dialog = null },
        )
        Dialog.Refresh -> Choice(
            title = stringResource(R.string.settings_refresh),
            options = REFRESH_HOURS.map { it to refreshText(it) },
            selected = refreshHours,
            onPick = {
                refreshHours = it
                feed.refreshHours = it
                FeedWorker.schedule(app, it)
            },
            onDismiss = { dialog = null },
        )
        Dialog.SponsorCategories -> CategoryChoice(
            selected = sponsorCategories,
            onChange = { sponsorCategories = it; player.sponsorCategories = it },
            onDismiss = { dialog = null },
        )
        Dialog.ClearHistory -> Confirm(
            title = stringResource(R.string.settings_clear_history),
            body = stringResource(R.string.settings_clear_history_body),
            onConfirm = { scope.launch { app.database.history().clear(); messenger.show(historyCleared) } },
            onDismiss = { dialog = null },
        )
        Dialog.ClearSearches -> Confirm(
            title = stringResource(R.string.clear_history),
            body = stringResource(R.string.settings_clear_searches_body),
            onConfirm = { scope.launch { app.database.searches().clear(); messenger.show(searchesCleared) } },
            onDismiss = { dialog = null },
        )
        Dialog.Restore -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_backup_restore)) },
            text = { Text(stringResource(R.string.restore_confirm)) },
            confirmButton = { TextButton(onClick = { dialog = null; backups.restore() }) { Text(stringResource(R.string.restore_choose)) } },
            dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
        )
        Dialog.PlaybackLog -> {
            val context = LocalContext.current
            val lines = remember { app.playbackLog.lines() }
            val copied = stringResource(R.string.settings_playback_log_copied)
            val text = lines.joinToString("\n").ifEmpty { stringResource(R.string.settings_playback_log_empty) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(stringResource(R.string.settings_playback_log)) },
                text = {
                    Text(
                        text,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.verticalScroll(rememberScrollState(Int.MAX_VALUE)),
                    )
                },
                confirmButton = {
                    TextButton(
                        enabled = lines.isNotEmpty(),
                        onClick = {
                            val header = "Siphon ${BuildConfig.VERSION_NAME}, YouTube support ${BuildConfig.EXTRACTOR_VERSION}"
                            context.getSystemService(ClipboardManager::class.java)
                                ?.setPrimaryClip(ClipData.newPlainText("Siphon playback log", header + "\n" + lines.joinToString("\n")))
                            messenger.show(copied)
                            dialog = null
                        },
                    ) { Text(stringResource(R.string.settings_playback_log_copy)) }
                },
                dismissButton = {
                    TextButton(onClick = { app.playbackLog.clear(); dialog = null }, enabled = lines.isNotEmpty()) {
                        Text(stringResource(R.string.settings_playback_log_clear))
                    }
                },
            )
        }
        Dialog.Hidden -> HiddenDialog(hidden, app.notInterested, onDismiss = { dialog = null })
        Dialog.Licenses -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(R.string.settings_licenses)) },
            text = { Text(stringResource(R.string.licenses_body), Modifier.verticalScroll(rememberScrollState())) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.close)) } },
        )
        null -> {}
    }
}

/** A dialog listing [options] with radio buttons; picking one saves it and closes the dialog. */
@Composable
private fun <T> Choice(title: String, options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                options.forEach { (value, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(value); onDismiss() }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = value == selected, onClick = { onPick(value); onDismiss() })
                        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/**
 * SponsorBlock's kinds of marked part, each with its colour and a checkbox; ticking one saves at
 * once.
 */
@Composable
private fun CategoryChoice(selected: Set<SegmentCategory>, onChange: (Set<SegmentCategory>) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_sponsor_categories)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SegmentCategory.entries.forEach { category ->
                    val on = category in selected
                    val toggle = { onChange(if (on) selected - category else selected + category) }
                    Row(
                        Modifier.fillMaxWidth().clickable(onClick = toggle).padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = { toggle() })
                        Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(category)))
                        Text(stringResource(categoryLabel(category)), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
}

/** A dialog asking to confirm something that can't be undone. */
@Composable
private fun Confirm(title: String, body: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(stringResource(R.string.clear)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Writing a backup to a file the user picks, and restoring one. */
private class Backups(val write: () -> Unit, val restore: () -> Unit)

/**
 * The file pickers for backing up and restoring ([Backup]). Writing names the file after the
 * day; restoring replaces everything and restarts the app, or says why it can't.
 */
@Composable
private fun rememberBackups(): Backups {
    val context = LocalContext.current
    val app = context.applicationContext as SiphonApplication
    val scope = rememberCoroutineScope()
    val messenger = LocalMessenger.current
    val saved = stringResource(R.string.backup_saved)
    val failed = stringResource(R.string.backup_failed)
    val notBackup = stringResource(R.string.restore_not_backup)
    val tooNew = stringResource(R.string.restore_too_new)
    val writer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { Backup.write(context, app.database, it) } != null }.getOrDefault(false)
            }
            messenger.show(if (ok) saved else failed)
        }
    }
    val reader = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { Backup.restore(context, app.database, it) } }.getOrNull()
            }
            when (result) {
                RestoreResult.TooNew -> messenger.show(tooNew)
                RestoreResult.Done -> {}
                else -> messenger.show(notBackup)
            }
        }
    }
    return remember {
        Backups(
            write = { writer.launch("siphon-backup-${java.time.LocalDate.now()}.zip") },
            restore = { reader.launch(arrayOf("application/zip", "application/octet-stream")) },
        )
    }
}
