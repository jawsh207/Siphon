package app.tube.siphon.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.tube.siphon.SiphonApplication
import java.util.concurrent.TimeUnit

/**
 * Refreshes the feed in the background, so it's up to date when the app opens. Android runs it
 * about as often as chosen in Settings (every [DEFAULT_INTERVAL_HOURS] hours unless changed) when
 * the phone is online and its battery isn't low, and may delay it further to save power; that's
 * why the feed also refreshes when it's opened. Afterwards, new uploads are announced in
 * notifications ([UploadNotifications]) if they're on in Settings.
 */
class FeedWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SiphonApplication
        val prefs = app.feedPrefs
        // Read once before refreshing, since the first time it's asked it starts from then.
        prefs.notifiedUntil
        val result = app.feedRefresher.refreshAll()
        // New uploads since the last announcement, or since the feed was last on screen (it may
        // have been just now), as notifications if they're on.
        val since = prefs.notifiedUntil
        val now = System.currentTimeMillis()
        if (prefs.notifyUploads) {
            UploadNotifications.post(applicationContext, uploadsToNotify(app.database.feed().foundSince(since), since, now))
        }
        prefs.notifiedUntil = now
        // Offline despite the network condition (a captive portal, say): try again later.
        return if (result.offline && result.failed == result.checked) Result.retry() else Result.success()
    }

    /** Scheduling the background refresh. */
    companion object {
        /** How often the feed refreshes in the background unless changed in Settings. */
        const val DEFAULT_INTERVAL_HOURS = 3

        /**
         * Asks Android to run the refresh every [hours] hours, or stops it for 0. Safe to call on
         * every start: an existing schedule is updated rather than restarted.
         */
        fun schedule(context: Context, hours: Int) {
            val work = WorkManager.getInstance(context)
            if (hours <= 0) {
                work.cancelUniqueWork("feed")
                return
            }
            val request = PeriodicWorkRequestBuilder<FeedWorker>(hours.toLong(), TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            work.enqueueUniquePeriodicWork("feed", ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
