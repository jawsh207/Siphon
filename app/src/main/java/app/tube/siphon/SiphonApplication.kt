package app.tube.siphon

import android.app.Application
import app.tube.siphon.data.SiphonDatabase
import app.tube.siphon.data.Subscriptions
import app.tube.siphon.extract.NewPipeSource
import app.tube.siphon.extract.VideoSource
import java.util.Locale

/**
 * Holds the app's long-lived pieces, made the first time they're needed: the [database] of
 * subscriptions, feed, history and playlists, [subscriptions] on top of it, and the [source]
 * that reads YouTube. Screens reach them through [Application], so there's one of each however
 * many screens are open.
 */
class SiphonApplication : Application() {
    /** Everything the user keeps: subscriptions, the feed, history, playlists and searches. */
    val database: SiphonDatabase by lazy { SiphonDatabase.open(this) }

    /** Subscribing, unsubscribing, importing and exporting. */
    val subscriptions: Subscriptions by lazy { Subscriptions(database.subscriptions()) }

    /** YouTube, read through NewPipe Extractor in the phone's language and country. */
    val source: VideoSource by lazy { NewPipeSource.start(cacheDir, Locale.getDefault()) }
}
