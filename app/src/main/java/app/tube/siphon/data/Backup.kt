package app.tube.siphon.data

import android.content.Context
import android.content.Intent
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** The settings files a backup carries, by name (each is shared_prefs/<name>.xml). */
private val SETTINGS = listOf("feed", "player", "subscriptions")

/** What reading a backup came to. */
sealed interface RestoreResult {
    /** Restored; the app restarts to use it. */
    data object Done : RestoreResult

    /** Not a Siphon backup (or damaged). */
    data object NotABackup : RestoreResult

    /** Made by a newer Siphon, whose database this one can't read: update Siphon first. */
    data object TooNew : RestoreResult
}

/**
 * Whether [manifest] (a backup's backup.json) is one this app can restore with database version
 * [databaseVersion]: it must say it's from Siphon, and its database can't be newer (an older one
 * is upgraded when opened, as after an app update).
 */
fun checkBackup(manifest: String, databaseVersion: Int): RestoreResult = runCatching {
    val json = Json.parseToJsonElement(manifest).jsonObject
    when {
        json["app"]?.jsonPrimitive?.contentOrNull != "Siphon" -> RestoreResult.NotABackup
        (json["databaseVersion"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE) > databaseVersion -> RestoreResult.TooNew
        else -> RestoreResult.Done
    }
}.getOrDefault(RestoreResult.NotABackup)

/**
 * Everything the app keeps, in one file and back: subscriptions, the feed, watch history,
 * playlists, past searches (the database, copied whole) and settings. A backup is a zip holding
 * backup.json (which app, which database version, when), siphon.db and the settings files.
 * Restoring replaces everything with the backup's and restarts the app; a backup from an older
 * Siphon is upgraded as the database opens, one from a newer Siphon is refused.
 */
object Backup {
    /** Writes a backup of everything to [out]. */
    fun write(context: Context, database: SiphonDatabase, out: OutputStream) {
        // Everything written so far goes into the database file itself, so one file is enough.
        database.openHelper.writableDatabase.query("PRAGMA wal_checkpoint(FULL)").use { it.moveToFirst() }
        ZipOutputStream(out).use { zip ->
            val manifest = buildJsonObject {
                put("app", "Siphon")
                put("databaseVersion", database.openHelper.readableDatabase.version)
                put("createdAt", System.currentTimeMillis())
            }
            zip.putNextEntry(ZipEntry("backup.json"))
            zip.write(manifest.toString().toByteArray())
            zip.closeEntry()
            zip.putNextEntry(ZipEntry("siphon.db"))
            context.getDatabasePath("siphon.db").inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            SETTINGS.forEach { name ->
                val file = settingsFile(context, name)
                if (file.exists()) {
                    zip.putNextEntry(ZipEntry("settings/$name.xml"))
                    file.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
        }
    }

    /**
     * Restores the backup in [input], replacing everything, then restarts the app (on [Done]).
     * Nothing is touched unless the backup checks out.
     */
    fun restore(context: Context, database: SiphonDatabase, input: InputStream): RestoreResult {
        // Read it all first, so a bad file changes nothing.
        val entries = HashMap<String, ByteArray>()
        runCatching {
            ZipInputStream(input).use { zip ->
                generateSequence { zip.nextEntry }.forEach { entry ->
                    if (!entry.isDirectory && entries.size < 16) entries[entry.name] = zip.readBytes()
                }
            }
        }
        val manifest = entries["backup.json"] ?: return RestoreResult.NotABackup
        val db = entries["siphon.db"] ?: return RestoreResult.NotABackup
        val check = checkBackup(String(manifest), database.openHelper.readableDatabase.version)
        if (check != RestoreResult.Done) return check

        database.close()
        val path = context.getDatabasePath("siphon.db")
        listOf("-wal", "-shm", "-journal").forEach { File(path.path + it).delete() }
        path.writeBytes(db)
        SETTINGS.forEach { name ->
            val bytes = entries["settings/$name.xml"] ?: return@forEach
            settingsFile(context, name).writeBytes(bytes)
        }
        restart(context)
        return RestoreResult.Done
    }

    /** Where Android keeps the settings file [name]. */
    private fun settingsFile(context: Context, name: String) = File(context.applicationInfo.dataDir, "shared_prefs/$name.xml")

    /**
     * Starts the app afresh, so nothing still holds the old database or settings in memory.
     * (Android keeps settings files cached until the process ends.)
     */
    private fun restart(context: Context) {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        if (launch != null) context.startActivity(launch)
        Runtime.getRuntime().exit(0)
    }
}
