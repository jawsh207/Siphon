package app.tube.siphon.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import app.tube.siphon.R
import app.tube.siphon.data.HiddenItem
import app.tube.siphon.data.NotInterested
import kotlinx.coroutines.launch

/** What's hidden from suggestions ([items]), each with a cross to let it be suggested again, or all of it at once. */
@Composable
fun HiddenDialog(items: List<HiddenItem>, notInterested: NotInterested, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_hidden)) },
        text = {
            if (items.isEmpty()) {
                Text(stringResource(R.string.settings_hidden_none))
            } else {
                LazyColumn {
                    items(items, key = { it.key }) { item ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(item.name, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    stringResource(if (item.kind == HiddenItem.VIDEO) R.string.hidden_kind_video else R.string.hidden_kind_channel),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { scope.launch { notInterested.show(item) } }) { Icon(Icons.Rounded.Close, stringResource(R.string.hidden_show_again)) }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
        dismissButton = {
            TextButton(onClick = { scope.launch { notInterested.showAll() } }, enabled = items.isNotEmpty()) { Text(stringResource(R.string.settings_hidden_all)) }
        },
    )
}
