package app.tube.siphon.player

import android.content.Context
import app.tube.siphon.extract.SegmentCategory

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

    /** Whether captions show by default when a video starts (in the phone's language, when it has them). */
    var captionsOn: Boolean
        get() = prefs.getBoolean("captionsOn", false)
        set(value) = prefs.edit().putBoolean("captionsOn", value).apply()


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

    /** Whether the first Up next video plays when one ends. */
    var autoplay: Boolean
        get() = prefs.getBoolean("autoplay", true)
        set(value) = prefs.edit().putBoolean("autoplay", value).apply()

    /** Whether SponsorBlock is used to skip sponsored and other marked parts of videos. */
    var sponsorBlock: Boolean
        get() = prefs.getBoolean("sponsorBlock", true)
        set(value) = prefs.edit().putBoolean("sponsorBlock", value).apply()

    /** Which kinds of marked part to skip (sponsors, self promotion and reminders unless changed). */
    var sponsorCategories: Set<SegmentCategory>
        get() = prefs.getStringSet("sponsorCategories", null)?.mapNotNull(SegmentCategory::of)?.toSet() ?: SegmentCategory.DEFAULT
        set(value) = prefs.edit().putStringSet("sponsorCategories", value.map { it.key }.toSet()).apply()

    /** Whether marked parts are skipped by themselves; if not, a Skip button offers it. */
    var sponsorAutoSkip: Boolean
        get() = prefs.getBoolean("sponsorAutoSkip", true)
        set(value) = prefs.edit().putBoolean("sponsorAutoSkip", value).apply()
}
