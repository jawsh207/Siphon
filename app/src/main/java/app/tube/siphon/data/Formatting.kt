package app.tube.siphon.data

/**
 * A video's length as shown on its thumbnail: "0:42", "4:13", "1:02:03". Empty when the length
 * isn't known (negative), as for live streams and videos from the RSS feed.
 */
fun formatDuration(seconds: Long): String {
    if (seconds < 0) return ""
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/**
 * What to offer under the search field while typing: the user's own past searches that start
 * with what's typed (newest first, at most [maxPast]), then YouTube's suggestions, leaving out
 * any that repeat a past search (ignoring case and spaces at the ends). At most [limit] in all.
 * Each comes back with whether it's a past search, so the screen can show it differently and
 * offer to remove it.
 */
fun mergeSuggestions(past: List<String>, remote: List<String>, maxPast: Int = 4, limit: Int = 12): List<Pair<String, Boolean>> {
    val seen = HashSet<String>()
    val out = ArrayList<Pair<String, Boolean>>()
    fun key(text: String) = text.trim().lowercase()
    for (text in past) {
        if (out.size >= maxPast) break
        if (text.isNotBlank() && seen.add(key(text))) out += text.trim() to true
    }
    for (text in remote) {
        if (out.size >= limit) break
        if (text.isNotBlank() && seen.add(key(text))) out += text.trim() to false
    }
    return out
}
