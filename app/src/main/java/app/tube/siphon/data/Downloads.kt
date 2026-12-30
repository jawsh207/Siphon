package app.tube.siphon.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** A downloaded video (or its sound): what it is, and the file. */
data class DownloadedVideo(
    val videoId: String,
    val url: String,
    val title: String,
    val channelName: String,
    val channelUrl: String?,
    val thumbnailUrl: String?,
    val durationSeconds: Long,
    val audioOnly: Boolean,
    val quality: Int,
    val sizeBytes: Long,
    val savedAt: Long,
    val path: String,
)

/** A download under way: how far it's got (0 to 1, or -1 before the size is known), or that it failed, and the video's [title]. */
data class DownloadProgress(val fraction: Float, val failed: Boolean = false, val title: String = "")

/** [video] as the JSON kept next to its file. */
fun encodeDownload(video: DownloadedVideo): String = buildJsonObject {
    put("videoId", video.videoId)
    put("url", video.url)
    put("title", video.title)
    put("channelName", video.channelName)
    put("channelUrl", video.channelUrl)
    put("thumbnailUrl", video.thumbnailUrl)
    put("durationSeconds", video.durationSeconds)
    put("audioOnly", video.audioOnly)
    put("quality", video.quality)
    put("sizeBytes", video.sizeBytes)
    put("savedAt", video.savedAt)
    put("path", video.path)
}.toString()

/** A download's JSON, or null if it isn't one. */
fun decodeDownload(text: String): DownloadedVideo? = runCatching {
    val json = Json.parseToJsonElement(text).jsonObject
    fun s(key: String) = (json[key] as? JsonPrimitive)?.contentOrNull
    DownloadedVideo(
        videoId = s("videoId")!!,
        url = s("url")!!,
        title = s("title").orEmpty(),
        channelName = s("channelName").orEmpty(),
        channelUrl = s("channelUrl"),
        thumbnailUrl = s("thumbnailUrl"),
        durationSeconds = (json["durationSeconds"] as? JsonPrimitive)?.longOrNull ?: -1,
        audioOnly = (json["audioOnly"] as? JsonPrimitive)?.booleanOrNull ?: false,
        quality = (json["quality"] as? JsonPrimitive)?.intOrNull ?: 0,
        sizeBytes = (json["sizeBytes"] as? JsonPrimitive)?.longOrNull ?: 0,
        savedAt = (json["savedAt"] as? JsonPrimitive)?.longOrNull ?: 0,
        path = s("path")!!,
    )
}.getOrNull()

/**
 * Videos saved for watching offline. Each is a file in the app's own folder on the phone's storage
 * (removed with the app) with a small JSON file beside it saying what it is, so there's no
 * database table to keep in step. Downloading itself is done by [DownloadWorker], one video at a
 * time, which reports its progress here ([active]); finished ones are in [saved].
 */
class Downloads(private val context: Context, scope: CoroutineScope) {
    /** Where downloads are kept. */
    val folder: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "downloads").apply { mkdirs() }

    init {
        // Left by a join that was cut off; nothing is being joined yet when this is made.
        folder.listFiles { f -> f.name.endsWith(".tmp") }.orEmpty().forEach { it.delete() }
    }

    private val _saved = MutableStateFlow(scan())
    private val _active = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())

    init {
        // Downloads still queued from before the app restarted, which only Android remembers.
        scope.launch {
            val queued = WorkManager.getInstance(context).getWorkInfosByTagFlow(TAG).first().filterNot { it.state.isFinished }
            for (work in queued) {
                val videoId = work.tags.firstOrNull { it.startsWith(ID_TAG) }?.removePrefix(ID_TAG) ?: continue
                val title = work.tags.firstOrNull { it.startsWith(TITLE_TAG) }?.removePrefix(TITLE_TAG).orEmpty()
                _active.update { now -> if (videoId in now || find(videoId) != null) now else now + (videoId to DownloadProgress(-1f, title = title)) }
            }
        }
    }

    /** Finished downloads, newest first. */
    val saved: StateFlow<List<DownloadedVideo>> = _saved.asStateFlow()

    /** Downloads under way (or failed), by video id. */
    val active: StateFlow<Map<String, DownloadProgress>> = _active.asStateFlow()

    /** The finished download of [videoId], if any. */
    fun find(videoId: String): DownloadedVideo? = _saved.value.firstOrNull { it.videoId == videoId }

    /**
     * Queues the video at [url] to download: its sound alone ([audioOnly]) or its picture at
     * [quality] or below with sound. Downloads run one after another, with a
     * notification, and wait while there's no connection. Nothing happens if it's already queued.
     */
    fun start(url: String, videoId: String, title: String, audioOnly: Boolean, quality: Int) {
        if (_active.value[videoId]?.failed == false) return
        report(videoId, DownloadProgress(-1f, title = title))
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setInputData(workDataOf("url" to url, "videoId" to videoId, "audioOnly" to audioOnly, "quality" to quality))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG)
            .addTag(ID_TAG + videoId)
            .addTag(TITLE_TAG + title)
            .build()
        WorkManager.getInstance(context).beginUniqueWork("downloads", ExistingWorkPolicy.APPEND_OR_REPLACE, request).enqueue()
    }

    /** Deletes [video]'s file. */
    fun delete(video: DownloadedVideo) {
        File(video.path).delete()
        sidecar(video.videoId).delete()
        rescan()
    }

    /** Forgets a failed download, so it can be tried again. */
    fun dismiss(videoId: String) {
        _active.update { it - videoId }
    }

    /** Gives up on a failed download, deleting what was fetched of it. */
    fun abandon(videoId: String) {
        folder.listFiles { f -> f.name.startsWith("$videoId.") && f.name.endsWith(".part") }.orEmpty().forEach { it.delete() }
        dismiss(videoId)
    }

    /** Called by [DownloadWorker] as a download moves on; null when it's finished. A title given earlier is kept. */
    internal fun report(videoId: String, progress: DownloadProgress?) {
        _active.update { now ->
            if (progress == null) now - videoId
            else now + (videoId to progress.copy(title = progress.title.ifBlank { now[videoId]?.title.orEmpty() }))
        }
    }

    /** Called by [DownloadWorker] when [video] is saved. */
    internal fun saved(video: DownloadedVideo) {
        sidecar(video.videoId).writeText(encodeDownload(video))
        report(video.videoId, null)
        rescan()
    }

    private companion object {
        // What a queued download is, for finding it again after a restart: Android gives back a
        // job's tags, but not what it was asked to do.
        const val TAG = "download"
        const val ID_TAG = "video:"
        const val TITLE_TAG = "title:"
    }

    /** The JSON file describing [videoId]'s download. */
    private fun sidecar(videoId: String) = File(folder, "$videoId.json")

    private fun rescan() {
        _saved.value = scan()
    }

    /** Reads every download's JSON (skipping any whose file has gone). */
    private fun scan(): List<DownloadedVideo> =
        folder.listFiles { f -> f.name.endsWith(".json") }.orEmpty()
            .mapNotNull { runCatching { decodeDownload(it.readText()) }.getOrNull() }
            .filter { File(it.path).exists() }
            .sortedByDescending { it.savedAt }
}
