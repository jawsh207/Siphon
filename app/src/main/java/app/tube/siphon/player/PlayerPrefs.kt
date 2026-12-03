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

    /** Whether captions show (when the video has them in [captionLanguage]). */
    var captionsOn: Boolean
        get() = prefs.getBoolean("captionsOn", false)
        set(value) = prefs.edit().putBoolean("captionsOn", value).apply()

    /** The language of the captions last chosen, preferred for later videos; null for the phone's language. */
    var captionLanguage: String?
        get() = prefs.getString("captionLanguage", null)
        set(value) = prefs.edit().putString("captionLanguage", value).apply()

    /** Whether leaving the app while the video page plays shrinks it to picture-in-picture. */
    var pictureInPicture: Boolean
        get() = prefs.getBoolean("pictureInPicture", true)
        set(value) = prefs.edit().putBoolean("pictureInPicture", value).apply()

    /** Whether dislikes are fetched from Return YouTube Dislike. */
    var showDislikes: Boolean
        get() = prefs.getBoolean("showDislikes", true)
        set(value) = prefs.edit().putBoolean("showDislikes", value).apply()

    /** Whether watched videos are kept in the history (and resume). */
    var keepHistory: Boolean
        get() = prefs.getBoolean("keepHistory", true)
        set(value) = prefs.edit().putBoolean("keepHistory", value).apply()
}
