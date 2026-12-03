package app.tube.siphon.player

import android.content.Context

/** The player's remembered choices, in the app's preferences. */
class PlayerPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("player", Context.MODE_PRIVATE)

    /** The tallest video quality to pick by default, in pixels (1080 unless the user chose another). */
    var maxHeight: Int
        get() = prefs.getInt("maxHeight", 1080)
        set(value) = prefs.edit().putInt("maxHeight", value).apply()

    /** Whether the app has asked for permission to show the playback notification. */
    var askedForNotifications: Boolean
        get() = prefs.getBoolean("askedForNotifications", false)
        set(value) = prefs.edit().putBoolean("askedForNotifications", value).apply()
}
