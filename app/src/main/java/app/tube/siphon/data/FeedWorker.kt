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
 * about every [INTERVAL_HOURS] hours when the phone is online and its battery isn't low, and may
 * delay it further to save power; that's why the feed also refreshes when it's opened.
 */
class FeedWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as SiphonApplication
        val result = app.feedRefresher.refreshAll()
        // Offline despite the network condition (a captive portal, say): try again later.
        return if (result.offline && result.failed == result.checked) Result.retry() else Result.success()
    }

    /** Scheduling the background refresh. */
    companion object {
        /** Roughly how often the feed refreshes in the background. */
        const val INTERVAL_HOURS = 3L

        /**
         * Asks Android to run the refresh periodically. Safe to call on every start: an existing
         * schedule is kept rather than restarted.
         */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<FeedWorker>(INTERVAL_HOURS, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .setRequiresBatteryNotLow(true)
                        .build(),
                )
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("feed", ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
