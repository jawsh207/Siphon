package app.tube.siphon.data

import app.tube.siphon.extract.Video

/**
 * Home's "For you" list, made from the Up next lists of recently watched videos ([lists], most
 * recent video's first): taken in turns, one from each list, so no single video dominates, with
 * repeats, Shorts, live streams and the videos in [exclude] (already watched) left out. At most
 * [limit].
 */
fun mixSuggestions(lists: List<List<Video>>, exclude: Set<String>, limit: Int = 60): List<Video> {
    val seen = HashSet(exclude)
    val out = ArrayList<Video>()
    val iterators = lists.map { it.iterator() }
    while (out.size < limit && iterators.any { it.hasNext() }) {
        for (iterator in iterators) {
            while (iterator.hasNext()) {
                val video = iterator.next()
                if (video.isShort || video.isLive || !seen.add(video.id)) continue
                out += video
                break
            }
            if (out.size >= limit) break
        }
    }
    return out
}

/** Videos to offer under "Continue watching": started, not finished, most recent first. */
fun continueWatching(history: List<WatchEntry>, limit: Int = 10): List<WatchEntry> =
    history.filter { !it.finished && resumePositionMs(it) > 0 }.take(limit)
