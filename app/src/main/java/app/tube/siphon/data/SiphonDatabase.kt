package app.tube.siphon.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The app's database, siphon.db, holding everything the user keeps (see Entities.kt). It's
 * the only copy, since there's no account, so it's included in Android's backups. Each version's
 * layout is written to app/schemas by the build; raising [version] needs a migration, never a
 * destructive rebuild, so nobody loses their subscriptions to an update.
 */
@Database(entities = [Subscription::class, FeedVideo::class, WatchEntry::class, Playlist::class, PlaylistVideo::class, PastSearch::class], version = 2, exportSchema = true)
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
            Room.databaseBuilder(context.applicationContext, SiphonDatabase::class.java, "siphon.db")
                .addMigrations(MIGRATION_1_2)
                .build()

        /** Version 2 keeps each feed video's view count (from RSS); existing rows start unknown. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE feed ADD COLUMN viewCount INTEGER NOT NULL DEFAULT -1")
            }
        }
    }
}
