package app.tube.siphon.data

import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.ConnectivityManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import app.tube.siphon.MainActivity
import app.tube.siphon.R
import app.tube.siphon.SiphonApplication
import app.tube.siphon.extract.DownloadPlan
import app.tube.siphon.extract.SourceException
import app.tube.siphon.extract.chooseDownload
import java.io.EOFException
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.net.ProtocolException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.ByteBuffer
import javax.net.ssl.SSLException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * The file a stream is fetched into while downloading the video [videoId]: named after the format
 * and length in its address ([streamUrl]), so a try at another quality never adds to what an
 * earlier one left. Null when the address doesn't give its length, since then there's no telling
 * whether what's there is the same file.
 */
fun partName(videoId: String, streamUrl: String): String? {
    val url = streamUrl.toHttpUrlOrNull() ?: return null
    val length = url.queryParameter("clen") ?: return null
    val format = listOfNotNull(url.queryParameter("itag"), url.queryParameter("xtags")).joinToString("-").replace(Regex("[^A-Za-z0-9-]"), "_")
    return "$videoId.$format.$length.part"
}

/** How often a download is tried again when the connection drops part way but the phone still has one. */
private const val CONNECTION_TRIES = 3

/** Whether [error] is the connection dropping or timing out, rather than YouTube or the phone's storage saying no. */
fun isConnectionTrouble(error: Throwable): Boolean =
    error is SourceException.Offline || generateSequence(error) { it.cause }.any {
        it is SocketException || it is SocketTimeoutException || it is UnknownHostException || it is SSLException || it is EOFException || it is ProtocolException
    }

/** How much is fetched per request: YouTube's servers send files in ranges, not whole. */
private const val CHUNK = 4L * 1024 * 1024

/**
 * Downloads one video for watching offline (see [Downloads]), shown as a notification with its
 * progress while it runs, so Android lets it finish with the app closed:
 *
 * 1. Gets the video's page afresh (stream addresses expire) and picks the files ([chooseDownload]).
 * 2. Fetches each in 4 MB ranges, the way YouTube's servers want (StreamRequests shapes each
 *    request as they expect). An interrupted file carries on from where it stopped, if it's the
 *    same one ([partName]); if YouTube sends a whole file instead of a part, it's written from
 *    the start.
 * 3. Puts separate picture and sound files together into one MP4 with Android's own MediaMuxer;
 *    nothing is re-encoded, so it's quick and loses nothing.
 * 4. Writes the file's description beside it and tells [Downloads].
 *
 * A failure is reported to [Downloads] (the page and list show it) and the partial files kept for
 * the next try, unless putting them together is what failed. To Android the job still counts as
 * done, since a failed one would cancel every download queued behind it. Losing the connection
 * isn't a failure: it waits for it to come back and carries on, as do those behind it.
 */
class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    private val app = context.applicationContext as SiphonApplication
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override suspend fun doWork(): Result {
        val url = inputData.getString("url") ?: return Result.success()
        val videoId = inputData.getString("videoId") ?: return Result.success()
        val audioOnly = inputData.getBoolean("audioOnly", false)
        val quality = inputData.getInt("quality", 720)
        val downloads = app.downloads
        return try {
            app.source.forget(url)
            val details = app.source.video(url)
            val video = details.video
            downloads.report(videoId, DownloadProgress(-1f, title = video.title))
            show(foreground(video.title, -1f))
            val plan = chooseDownload(details.streams, audioOnly, quality) ?: throw IOException("No downloadable streams")
            val folder = downloads.folder
            val out = File(folder, "$videoId.${if (plan is DownloadPlan.Audio) "m4a" else "mp4"}")
            val client = app.httpClient
            withContext(Dispatchers.IO) {
                val streams = when (plan) {
                    is DownloadPlan.Audio -> listOf(plan.audio.url)
                    is DownloadPlan.Muxed -> listOf(plan.stream.url)
                    is DownloadPlan.Split -> listOf(plan.video.url, plan.audio.url)
                }
                val parts = streams.mapIndexed { i, address -> File(folder, partName(videoId, address) ?: "$videoId.$i.part") }
                // What earlier tries left of other files won't be used again; nor will files of
                // unknown length, which can't be carried on.
                val kept = streams.mapNotNull { partName(videoId, it) }
                folder.listFiles { f -> f.name.startsWith("$videoId.") && f.name.endsWith(".part") && f.name !in kept }.orEmpty().forEach { it.delete() }
                when (plan) {
                    is DownloadPlan.Audio, is DownloadPlan.Muxed -> {
                        val file = fetch(client, streams[0], parts[0], 0f, 1f, video.title, videoId)
                        if (!file.renameTo(out)) throw IOException("Couldn't save the file")
                    }
                    is DownloadPlan.Split -> {
                        val picture = fetch(client, streams[0], parts[0], 0f, 0.85f, video.title, videoId)
                        val sound = fetch(client, streams[1], parts[1], 0.85f, 0.15f, video.title, videoId)
                        // Deleted even if they won't go together: trying the same files again
                        // would only fail again.
                        try {
                            mux(picture, sound, out)
                        } finally {
                            picture.delete()
                            sound.delete()
                        }
                    }
                }
            }
            downloads.saved(
                DownloadedVideo(
                    videoId = videoId, url = video.url, title = video.title, channelName = video.channelName,
                    channelUrl = video.channelUrl, thumbnailUrl = video.thumbnailUrl, durationSeconds = video.durationSeconds,
                    audioOnly = plan is DownloadPlan.Audio, quality = plan.quality, sizeBytes = out.length(),
                    savedAt = System.currentTimeMillis(), path = out.absolutePath,
                ),
            )
            notifications.cancel(NOTIFICATION)
            done(video.title, videoId)
            Result.success()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            notifications.cancel(NOTIFICATION)
            if (isOffline() || (isConnectionTrouble(e) && runAttemptCount < CONNECTION_TRIES)) {
                downloads.report(videoId, DownloadProgress(-1f))
                return Result.retry()
            }
            // Any failure (YouTube refusing, no connection, a file that wouldn't combine): report it.
            downloads.report(videoId, DownloadProgress(0f, failed = true))
            Result.success()
        }
    }

    private fun isOffline() = applicationContext.getSystemService(ConnectivityManager::class.java).activeNetwork == null

    /**
     * Fetches [url] into [part] in ranges, carrying on from what's already there; [from] and
     * [share] place this file's progress within the whole download. Returns [part].
     */
    private suspend fun fetch(client: OkHttpClient, url: String, part: File, from: Float, share: Float, title: String, videoId: String): File {
        val total = Uri.parse(url).getQueryParameter("clen")?.toLongOrNull()
        RandomAccessFile(part, "rw").use { file ->
            var position = file.length()
            file.seek(position)
            var lastShown = -1
            while (total == null || position < total) {
                currentCoroutineContext().ensureActive()
                val start = position
                val end = (position + CHUNK - 1).let { if (total != null) minOf(it, total - 1) else it }
                val request = Request.Builder().url(url).header("Range", "bytes=$position-$end").build()
                val got = client.newCall(request).execute().use { reply ->
                    if (reply.code == 416) return@use 0L
                    if (!reply.isSuccessful) throw IOException("HTTP ${reply.code}")
                    // YouTube sometimes answers a part with the whole file (200): then it's
                    // written from the start, replacing anything kept from before.
                    if (reply.code == 200 && start > 0) {
                        file.setLength(0)
                        file.seek(0)
                        position = 0
                    }
                    var count = 0L
                    reply.body.byteStream().use { input ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            file.write(buffer, 0, n)
                            count += n
                        }
                    }
                    count
                }
                position += got
                val fraction = if (total != null && total > 0) from + share * position / total else -1f
                app.downloads.report(videoId, DownloadProgress(fraction))
                val percent = (fraction * 100).toInt()
                if (percent != lastShown) {
                    lastShown = percent
                    show(foreground(title, fraction))
                }
                // Nothing more, or (without a known size) a short range: the end was reached.
                if (got == 0L || (total == null && got < end - start + 1)) break
            }
            if (total != null && position != total) {
                // Longer than it should be can't be put right by fetching more.
                if (position > total) file.setLength(0)
                throw IOException("Got $position of $total bytes")
            }
        }
        return part
    }

    /** Puts the picture in [video] and the sound in [audio] into one MP4 at [out], unchanged. */
    private fun mux(video: File, audio: File, out: File) {
        val temp = File(out.path + ".tmp")
        try {
            join(video, audio, temp)
            if (!temp.renameTo(out)) throw IOException("Couldn't save the file")
        } finally {
            // Nothing's there if it was renamed; half a video otherwise.
            temp.delete()
        }
    }

    private fun join(video: File, audio: File, temp: File) {
        val muxer = MediaMuxer(temp.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        val sources = listOf(video, audio).map { file ->
            MediaExtractor().apply { setDataSource(file.path) }
        }
        try {
            val tracks = sources.map { extractor ->
                val index = (0 until extractor.trackCount).first { i ->
                    val mime = extractor.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME).orEmpty()
                    mime.startsWith("video/") || mime.startsWith("audio/")
                }
                extractor.selectTrack(index)
                muxer.addTrack(extractor.getTrackFormat(index))
            }
            muxer.start()
            val buffer = ByteBuffer.allocate(4 * 1024 * 1024)
            val info = MediaCodec.BufferInfo()
            sources.zip(tracks).forEach { (extractor, track) ->
                while (true) {
                    val size = extractor.readSampleData(buffer, 0)
                    if (size < 0) break
                    info.set(0, size, extractor.sampleTime, if (extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    muxer.writeSampleData(track, buffer, info)
                    extractor.advance()
                }
            }
            muxer.stop()
        } finally {
            muxer.release()
            sources.forEach { it.release() }
        }
    }

    /**
     * Keeps the download going in the foreground with [info]'s notification. Android can refuse
     * that when the app is in the background as a queued download starts; it then carries on
     * without, rather than failing.
     */
    private suspend fun show(info: ForegroundInfo) {
        try {
            setForeground(info)
        } catch (_: ForegroundServiceStartNotAllowedException) {
            runCatching { notifications.notify(NOTIFICATION, info.notification) }
        }
    }

    /** The notification shown while downloading, with progress ([fraction] -1 when unknown). */
    private fun foreground(title: String, fraction: Float): ForegroundInfo {
        channel()
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.download_running))
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (fraction * 100).toInt().coerceIn(0, 100), fraction < 0)
            .build()
        return ForegroundInfo(NOTIFICATION, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    /** Says the video at [videoId] is saved; tapping opens the app. */
    private fun done(title: String, videoId: String) {
        channel()
        val open = PendingIntent.getActivity(
            applicationContext, videoId.hashCode(),
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.download_done))
            .setContentText(title)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        runCatching { notifications.notify(videoId.hashCode(), notification) }
    }

    private fun channel() {
        notifications.createNotificationChannel(
            NotificationChannel(CHANNEL, applicationContext.getString(R.string.download_channel), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private companion object {
        const val CHANNEL = "downloads"
        const val NOTIFICATION = 7001
    }
}
