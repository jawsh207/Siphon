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
@Database(entities = [Subscription::class, FeedVideo::class, WatchEntry::class, Playlist::class, PlaylistVideo::class, PastSearch::class, HiddenItem::class, GroupRow::class, GroupMember::class], version = 3, exportSchema = true)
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

    /** What the user doesn't want suggested. */
    abstract fun hidden(): HiddenDao

    /** Groups of subscribed channels. */
    abstract fun groups(): GroupDao

    /** Opening the database file. */
    companion object {
        /** Opens (or creates) siphon.db. Call once; [app.tube.siphon.SiphonApplication] keeps it. */
        fun open(context: Context): SiphonDatabase =
            Room.databaseBuilder(context.applicationContext, SiphonDatabase::class.java, "siphon.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                .build()

        /** Version 2 keeps each feed video's view count (from RSS); existing rows start unknown. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE feed ADD COLUMN viewCount INTEGER NOT NULL DEFAULT -1")
            }
        }

        /** Version 3 adds what's hidden from suggestions, and channel groups. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `hidden` (`key` TEXT NOT NULL, `kind` TEXT NOT NULL, `name` TEXT NOT NULL, `hiddenAt` INTEGER NOT NULL, PRIMARY KEY(`key`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `channel_groups` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `createdAt` INTEGER NOT NULL)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `group_channels` (`groupId` INTEGER NOT NULL, `channelId` TEXT NOT NULL, PRIMARY KEY(`groupId`, `channelId`), " +
                        "FOREIGN KEY(`groupId`) REFERENCES `channel_groups`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
                )
            }
        }
    }
}
