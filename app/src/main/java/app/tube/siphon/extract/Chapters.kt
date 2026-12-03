package app.tube.siphon.extract

/**
 * Chapters from a description's list of timestamps, for videos where YouTube didn't give the
 * chapters itself. Follows YouTube's own rule for when a list counts: at least three lines that
 * each start (or end) with a time, the first at 0:00, each later than the last, all inside the
 * video. Anything else (a few loose timestamps in a paragraph, say) gives no chapters. [isHtml]
 * says whether [description] is HTML (line breaks as `<br>`, timestamps as links).
 */
fun chaptersFromDescription(description: String, isHtml: Boolean, durationSeconds: Long): List<Chapter> {
    val text = if (isHtml) htmlToText(description) else description
    val found = text.lines().mapNotNull(::chapterLine)
    // The list is the run of lines starting at the first 0:00.
    val start = found.indexOfFirst { it.startSeconds == 0 }
    if (start < 0) return emptyList()
    val chapters = mutableListOf<Chapter>()
    for (chapter in found.drop(start)) {
        if (chapters.isNotEmpty() && chapter.startSeconds <= chapters.last().startSeconds) break
        if (durationSeconds > 0 && chapter.startSeconds >= durationSeconds) break
        chapters += chapter
    }
    return if (chapters.size >= 3) chapters else emptyList()
}

/** Which of [chapters] (sorted by start) is playing at [seconds]: its index, or -1 if none. */
fun chapterIndexAt(chapters: List<Chapter>, seconds: Long): Int =
    chapters.indexOfLast { it.startSeconds <= seconds }

/** A time such as 5:07 or 1:02:03, alone or in brackets. */
private const val TIME = """[\[(]?((?:\d{1,2}:)?\d{1,2}:\d{2})[\])]?"""

/** Separators people put between a time and its title: dashes, colons, bars, dots. */
private const val SEP = """[\s\-–—:|.•]*"""

private val timeFirst = Regex("""^\s*$TIME$SEP(.*?)\s*$""")
private val timeLast = Regex("""^\s*(.*?)$SEP$TIME\s*$""")

/** One description line as a chapter, if it's a time with a title. */
private fun chapterLine(line: String): Chapter? {
    timeFirst.matchEntire(line)?.let { m ->
        val title = m.groupValues[2].trim()
        if (title.isNotEmpty()) return Chapter(title, clockSeconds(m.groupValues[1]))
    }
    timeLast.matchEntire(line)?.let { m ->
        val title = m.groupValues[1].trim()
        if (title.isNotEmpty()) return Chapter(title, clockSeconds(m.groupValues[2]))
    }
    return null
}

/** "1:02:03" or "5:07" as seconds. */
private fun clockSeconds(time: String): Int =
    time.split(':').fold(0) { total, part -> total * 60 + part.toInt() }

/** HTML as plain text: line breaks kept, tags dropped, the common entities decoded. */
private fun htmlToText(html: String): String =
    html.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""</p>""", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("""<[^>]+>"""), "")
        .replace("&nbsp;", " ")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&amp;", "&")
