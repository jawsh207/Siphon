package app.tube.siphon

import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutInfo
import android.content.pm.ShortcutManager
import android.graphics.drawable.Icon

/**
 * What a long press on Siphon's icon offers: Search, Continue watching and Watch later. Each opens
 * the app with its [action], which MainActivity passes on for SiphonApp to act on. Set by the app
 * when it starts rather than in a file, since a file would have to name one app id, and test
 * builds have their own.
 */
enum class Shortcut(val action: String, val label: Int, val icon: Int) {
    Search("app.tube.siphon.action.SEARCH", R.string.search, R.drawable.shortcut_search),
    Continue("app.tube.siphon.action.CONTINUE", R.string.home_continue, R.drawable.shortcut_continue),
    WatchLater("app.tube.siphon.action.WATCH_LATER", R.string.watch_later, R.drawable.shortcut_watch_later),
    ;

    /** Finding and offering the shortcuts. */
    companion object {
        /** The shortcut an [action] is for, or null for any other. */
        fun of(action: String?): Shortcut? = entries.firstOrNull { it.action == action }

        /** Tells Android what to offer. Safe to call on every start. */
        fun offer(context: Context) {
            val shortcuts = entries.mapIndexed { index, shortcut ->
                val label = context.getString(shortcut.label)
                ShortcutInfo.Builder(context, shortcut.name)
                    .setShortLabel(label)
                    .setIcon(Icon.createWithResource(context, shortcut.icon))
                    .setRank(index)
                    .setIntent(Intent(context, MainActivity::class.java).setAction(shortcut.action))
                    .build()
            }
            // Android refuses while the phone hasn't been unlocked since starting; next time then.
            runCatching { context.getSystemService(ShortcutManager::class.java)?.dynamicShortcuts = shortcuts }
        }
    }
}
