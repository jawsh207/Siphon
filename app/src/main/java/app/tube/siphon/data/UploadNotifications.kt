package app.tube.siphon.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import app.tube.siphon.MainActivity
import app.tube.siphon.R

/** How far back an upload can be and still be announced: older ones were missed, not new. */
private const val NOTIFY_WITHIN_MS = 2 * 24 * 60 * 60 * 1000L

/** Up to this many uploads get a notification each; more are summed up in one. */
private const val SEPARATE_MAX = 4

/**
 * The uploads to announce after a background refresh: found since [sinceMs] (the last time
 * uploads were announced), uploaded within the last two days (a channel just subscribed to
 * brings its older videos, which aren't news), not live, and Shorts only if they're shown in the
 * feed ([includeShorts]). Newest first.
 */
fun uploadsToNotify(videos: List<FeedVideo>, sinceMs: Long, nowMs: Long, includeShorts: Boolean): List<FeedVideo> =
    videos.filter { it.firstSeenAt > sinceMs && it.uploadedAt > nowMs - NOTIFY_WITHIN_MS && !it.isLive && (includeShorts || !it.isShort) }
        .sortedByDescending { it.uploadedAt }

/**
 * Notifications about new uploads from subscribed channels, sent by the background refresh
 * (FeedWorker), never while the app is open. A few new videos get one notification each (title
 * and channel; tapping opens the video); more get one summary that opens the app. Nothing is
 * sent unless Android's notification permission is granted and they're on in Settings.
 */
object UploadNotifications {
    private const val CHANNEL = "uploads"
    private const val GROUP = "uploads"

    /** Announces [videos] (newest first). */
    fun post(context: Context, videos: List<FeedVideo>) {
        if (videos.isEmpty()) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.notify_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = context.getString(R.string.notify_channel_description)
            },
        )
        if (videos.size <= SEPARATE_MAX) {
            videos.forEach { video ->
                val notification = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setContentTitle(video.channelName)
                    .setContentText(video.title)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(video.title))
                    .setWhen(video.uploadedAt)
                    .setShowWhen(true)
                    .setGroup(GROUP)
                    .setAutoCancel(true)
                    .setContentIntent(open(context, video.url, video.videoId.hashCode()))
                    .build()
                manager.notify(video.videoId.hashCode(), notification)
            }
        } else {
            val lines = NotificationCompat.InboxStyle()
            videos.take(6).forEach { lines.addLine("${it.channelName}: ${it.title}") }
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notify_many, videos.size))
                .setContentText(videos.joinToString(", ") { it.channelName }.take(120))
                .setStyle(lines)
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setContentIntent(open(context, null, 0))
                .build()
            manager.notify(GROUP.hashCode(), notification)
        }
    }

    /** Opens the app, at the video [url] if given. */
    private fun open(context: Context, url: String?, code: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .setAction(if (url != null) Intent.ACTION_VIEW else Intent.ACTION_MAIN)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (url != null) intent.data = Uri.parse(url)
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }
}
