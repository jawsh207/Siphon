package app.tube.siphon.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private val _showShorts = MutableStateFlow(prefs.getBoolean("showShorts", false))

    /**
     * Where Shorts go: in the feed with everything else (true), or in their own Shorts tab
     * (false, the default), which is shown only then.
     */
    val showShortsFlow: StateFlow<Boolean> = _showShorts.asStateFlow()

    /** The current value of [showShortsFlow]; setting it updates the feed and tabs at once. */
    var showShorts: Boolean
        get() = _showShorts.value
        set(value) {
            prefs.edit().putBoolean("showShorts", value).apply()
            _showShorts.value = value
        }

    /** How often the feed refreshes in the background, in hours; 0 turns it off. */
    var refreshHours: Int
        get() = prefs.getInt("refreshHours", FeedWorker.DEFAULT_INTERVAL_HOURS)
        set(value) = prefs.edit().putInt("refreshHours", value).apply()
}
