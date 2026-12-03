package app.tube.siphon.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * The app's database, siphon.db, holding everything the user keeps (see Entities.kt). It's
 * the only copy, since there's no account, so it's included in Android's backups. Each version's
 * layout is written to app/schemas by the build; raising [version] needs a migration, never a
 * destructive rebuild, so nobody loses their subscriptions to an update.
 */
@Database(entities = [Subscription::class, FeedVideo::class, WatchEntry::class, Playlist::class, PlaylistVideo::class, PastSearch::class], version = 1, exportSchema = true)
abstract class SiphonDatabase : RoomDatabase() {
    /** Subscriptions. */
    abstract fun subscriptions(): SubscriptionDao

    /** The subscription feed. */
    abstract fun feed(): FeedDao

    /** Watch history. */
    abstract fun history(): HistoryDao

    /** The user's playlists. */
    abstract fun playlists(): PlaylistDao

    /** Past searches. */
    abstract fun searches(): SearchDao

    /** Opening the database file. */
    companion object {
        /** Opens (or creates) siphon.db. Call once; [app.tube.siphon.SiphonApplication] keeps it. */
        fun open(context: Context): SiphonDatabase =
            Room.databaseBuilder(context.applicationContext, SiphonDatabase::class.java, "siphon.db").build()
    }
}
