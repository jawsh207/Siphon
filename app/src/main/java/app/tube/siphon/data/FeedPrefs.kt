package app.tube.siphon.data

import android.content.Context

/**
 * The feed's small settings and bookkeeping, kept in the app's preferences (backed up with the
 * database): when it was last refreshed, up to when its videos have been seen (anything found
 * after that is marked New), and whether it shows Shorts, and how often it
 * refreshes in the background.
 */
class FeedPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("feed", Context.MODE_PRIVATE)

    /** When the last full refresh finished (ms), or 0 if never. */
    var lastRefreshedAt: Long
        get() = prefs.getLong("lastRefreshedAt", 0)
        set(value) = prefs.edit().putLong("lastRefreshedAt", value).apply()

    /** Videos the app found after this time (ms) are shown as New. */
    var seenUntil: Long
        get() = prefs.getLong("seenUntil", 0)
        set(value) = prefs.edit().putLong("seenUntil", value).apply()

    /** Whether Shorts appear in the feed. */
    var showShorts: Boolean
        get() = prefs.getBoolean("showShorts", true)
        set(value) = prefs.edit().putBoolean("showShorts", value).apply()

    /** How often the feed refreshes in the background, in hours; 0 turns it off. */
    var refreshHours: Int
        get() = prefs.getInt("refreshHours", FeedWorker.DEFAULT_INTERVAL_HOURS)
        set(value) = prefs.edit().putInt("refreshHours", value).apply()
}
