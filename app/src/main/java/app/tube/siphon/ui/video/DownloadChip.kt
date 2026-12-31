package app.tube.siphon.ui.video

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tube.siphon.R
import app.tube.siphon.data.Downloads
import app.tube.siphon.extract.VideoDetails
import app.tube.siphon.extract.downloadQualities

/**
 * The video page's Download chip. Before: opens a sheet to choose a quality (or sound alone) and
 * start. While downloading: the percentage. When saved: "Downloaded", and the sheet offers to
 * delete it. After a failure: "Download failed", and the sheet offers to try again.
 */
@Composable
fun DownloadChip(details: VideoDetails, downloads: Downloads) {
    val video = details.video
    val saved by downloads.saved.collectAsState()
    val active by downloads.active.collectAsState()
    val done = saved.firstOrNull { it.videoId == video.id }
    val progress = active[video.id]
    var open by remember { mutableStateOf(false) }
    AssistChip(
        onClick = { open = true },
        label = {
            Text(
                when {
                    done != null -> stringResource(R.string.download_saved)
                    progress?.failed == true -> stringResource(R.string.download_failed)
                    progress != null && progress.fraction >= 0 -> stringResource(R.string.download_percent, (progress.fraction * 100).toInt())
                    progress != null -> stringResource(R.string.download_starting)
                    else -> stringResource(R.string.download)
                },
            )
        },
        leadingIcon = {
            Icon(
                when {
                    done != null -> Icons.Rounded.DownloadDone
                    progress?.failed == true -> Icons.Rounded.ErrorOutline
                    else -> Icons.Rounded.Download
                },
                null, Modifier.size(18.dp),
            )
        },
    )
    if (!open) return
    ModalBottomSheet(onDismissRequest = { open = false }) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 24.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.download), style = MaterialTheme.typography.titleLarge)
            when {
                done != null -> {
                    Text(stringResource(R.string.download_saved_body, if (done.audioOnly) stringResource(R.string.audio_only) else "${done.quality}p", done.sizeBytes / (1024 * 1024)))
                    Button(onClick = { downloads.delete(done); open = false }) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(18.dp))
                        Text(stringResource(R.string.download_delete), Modifier.padding(start = 8.dp))
                    }
                }
                progress != null && !progress.failed -> Text(stringResource(R.string.download_running_body))
                else -> {
                    val qualities = remember(details) { downloadQualities(details.streams).filter { it <= 1080 } }
                    var choice by rememberSaveable { mutableStateOf(qualities.firstOrNull { it <= 720 } ?: qualities.firstOrNull() ?: 0) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        qualities.forEach { q -> FilterChip(selected = choice == q, onClick = { choice = q }, label = { Text("${q}p") }) }
                        FilterChip(selected = choice == 0, onClick = { choice = 0 }, label = { Text(stringResource(R.string.audio_only)) })
                    }
                    Text(stringResource(R.string.download_where), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = {
                        downloads.dismiss(video.id)
                        downloads.start(video.url, video.id, video.title, audioOnly = choice == 0, quality = if (choice == 0) 0 else choice)
                        open = false
                    }) {
                        Text(stringResource(if (progress?.failed == true) R.string.download_retry else R.string.download_start))
                    }
                }
            }
        }
    }
}
