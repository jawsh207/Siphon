package app.tube.siphon.ui.subscriptions

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.ChannelGroup
import app.tube.siphon.data.ChannelGroups
import app.tube.siphon.data.Subscription
import app.tube.siphon.ui.components.Avatar
import app.tube.siphon.ui.playlist.NameDialog
import kotlinx.coroutines.launch

/**
 * Chips for looking at one group of channels at a time: All, then each group. The Subs tab adds
 * [onEdit] for the chosen group and [onNew]; the feed leaves them out. [selected] is null for All.
 */
@Composable
fun GroupChips(
    groups: List<ChannelGroup>,
    selected: ChannelGroup?,
    onSelect: (ChannelGroup?) -> Unit,
    onEdit: (() -> Unit)? = null,
    onNew: (() -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (groups.isNotEmpty()) {
            FilterChip(selected = selected == null, onClick = { onSelect(null) }, label = { Text(stringResource(R.string.group_all)) })
        }
        groups.forEach { group ->
            FilterChip(selected = selected?.id == group.id, onClick = { onSelect(group) }, label = { Text(group.name) })
        }
        if (onEdit != null && selected != null) {
            AssistChip(
                onClick = onEdit,
                label = { Text(stringResource(R.string.group_edit)) },
                leadingIcon = { Icon(Icons.Rounded.Edit, null, Modifier.size(18.dp)) },
            )
        }
        if (onNew != null) {
            AssistChip(
                onClick = onNew,
                label = { Text(stringResource(R.string.group_new)) },
                leadingIcon = { Icon(Icons.Rounded.Add, null, Modifier.size(18.dp)) },
            )
        }
    }
}

/**
 * The sheet for changing a group: every subscribed channel with a tick when it's in it (tap to add
 * or take out; each change is saved at once), and buttons to rename or delete the group (deleting asks first).
 */
@Composable
fun GroupSheet(group: ChannelGroup, channels: List<Subscription>, groups: ChannelGroups, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Row(Modifier.padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(group.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = { renaming = true }) { Text(stringResource(R.string.playlist_rename)) }
                TextButton(onClick = { deleting = true }) { Text(stringResource(R.string.group_delete)) }
            }
            LazyColumn {
                items(channels, key = { it.channelId }) { channel ->
                    val inIt = channel.channelId in group.channelIds
                    Row(
                        Modifier.fillMaxWidth().clickable { scope.launch { groups.setMember(group.id, channel.channelId, !inIt) } }.padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = inIt, onCheckedChange = null, modifier = Modifier.padding(12.dp))
                        Avatar(channel.avatarUrl, channel.name, Modifier.size(32.dp))
                        Text(channel.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            }
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text(stringResource(R.string.group_delete_title, group.name)) },
            text = { Text(stringResource(R.string.group_delete_body)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        // Closed only once it's gone, since closing ends the sheet's own work.
                        scope.launch {
                            groups.delete(group.id)
                            onDismiss()
                        }
                    },
                ) { Text(stringResource(R.string.group_delete)) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (renaming) {
        NameDialog(
            title = stringResource(R.string.group_rename),
            initial = group.name,
            onConfirm = { name -> scope.launch { groups.rename(group.id, name) } },
            onDismiss = { renaming = false },
        )
    }
}
