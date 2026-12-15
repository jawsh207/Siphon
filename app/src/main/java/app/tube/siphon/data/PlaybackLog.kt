package app.tube.siphon.data

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** How many lines the playback log keeps. */
private const val MAX_LINES = 200

/**
 * A short record of what went wrong while playing (Settings → Playback log): what played, stream
 * requests YouTube refused, playback errors, and what the player did about them. Kept in the
 * app's files (`playback-log.txt`), newest last, so it can be copied and shared when videos fail
 * or stall. Holds video ids and error messages only.
 */
class PlaybackLog(filesDir: File) {
    private val file = File(filesDir, "playback-log.txt")
    private val lines = ArrayDeque<String>()
    private val time = SimpleDateFormat("MM-dd HH:mm:ss", Locale.US)
    private var loaded = false

    /** Adds [text] with the time, dropping the oldest line once there are [MAX_LINES]. */
    @Synchronized
    fun add(text: String) {
        load()
        lines.addLast("${time.format(Date())} $text")
        while (lines.size > MAX_LINES) lines.removeFirst()
        runCatching { file.writeText(lines.joinToString("\n")) }
    }

    /** Everything kept, oldest first. */
    @Synchronized
    fun lines(): List<String> {
        load()
        return lines.toList()
    }

    /** Forgets everything. */
    @Synchronized
    fun clear() {
        lines.clear()
        loaded = true
        file.delete()
    }

    private fun load() {
        if (loaded) return
        loaded = true
        runCatching { if (file.exists()) lines.addAll(file.readLines().takeLast(MAX_LINES)) }
    }
}

/** [error] and what caused it, as one line: each cause's type and message, outermost first. */
fun describeError(error: Throwable): String =
    generateSequence(error) { it.cause }.take(5)
        .joinToString(" ← ") { "${it.javaClass.simpleName}: ${it.message?.take(160).orEmpty()}" }
