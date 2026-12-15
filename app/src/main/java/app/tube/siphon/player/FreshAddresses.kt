package app.tube.siphon.player

import java.util.concurrent.ConcurrentHashMap
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response

/** How soon the same file may be looked up again after a refusal. */
private const val REFRESH_GAP_MS = 20_000L

/**
 * Swaps in a fresh address when YouTube refuses one part way through a video, so it carries on
 * without a pause (as Pluck does). YouTube's stream addresses sometimes stop being accepted after
 * about the first megabyte, answering 403; newly looked-up addresses for the same files work. The
 * player reads ahead, so when a request is refused this looks the video up again at once, finds
 * the address of the same file (format and length) among its streams, and repeats the request
 * there, while what's already loaded keeps playing. Later requests for that file go to the new
 * address straight away. If it can't, the refusal goes through and PlaybackCare reloads.
 *
 * [remember] is told each stream's address and its video as it starts playing; [lookUp] finds
 * all of a video's stream addresses afresh (blocking; it's called on a loading thread); [note]
 * writes to Android's log.
 */
class FreshAddresses(
    private val lookUp: (videoUrl: String) -> List<String>,
    private val note: (String) -> Unit,
) : Interceptor {
    /** The video each file belongs to, by [fileOf]. */
    private val songs = ConcurrentHashMap<String, String>()

    /** The newest address for each file, by [fileOf] of its first address. */
    private val newest = ConcurrentHashMap<String, HttpUrl>()

    /** When each file was last looked up again. */
    private val refreshedAt = ConcurrentHashMap<String, Long>()

    /** Notes that [url] is one of the stream addresses found for the video at [videoUrl]. */
    fun remember(videoUrl: String, url: String) {
        val address = url.toHttpUrlOrNull() ?: return
        val file = fileOf(address) ?: return
        if (songs.size > 500) songs.clear()
        songs[file] = videoUrl
        // A newly found address replaces any earlier swap for the same file.
        newest.remove(file)
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val file = fileOf(original.url) ?: return chain.proceed(original)
        val address = newest[file] ?: original.url
        val response = chain.proceed(if (address == original.url) original else original.newBuilder().url(address).build())
        if (response.code != 403) return response
        val fresh = refresh(file, address) ?: return response
        response.close()
        note("Swapped in a fresh address for ${songs[file]} and carried on")
        return chain.proceed(original.newBuilder().url(fresh).build())
    }

    /**
     * A new address for [file] after [refused] was turned down: one another request already found,
     * or a new lookup. Null if the video isn't known, it was looked up too recently, or none of
     * its new addresses is the same file.
     */
    @Synchronized
    private fun refresh(file: String, refused: HttpUrl): HttpUrl? {
        newest[file]?.takeIf { it != refused }?.let { return it }
        val videoUrl = songs[file] ?: return null
        val now = System.currentTimeMillis()
        if (now - (refreshedAt[file] ?: 0) < REFRESH_GAP_MS) return null
        refreshedAt[file] = now
        val addresses = runCatching { lookUp(videoUrl) }.getOrDefault(emptyList()).mapNotNull { it.toHttpUrlOrNull() }
        val fresh = addresses.firstOrNull { sameFile(refused, it) }
        if (fresh == null) {
            note("No fresh address for the same file of $videoUrl, so it's reloaded instead")
            return null
        }
        newest[file] = fresh
        return fresh
    }
}

/**
 * Which file a YouTube audio address is for (its "id", "itag" and "clen"), or null for other
 * addresses or ones without them.
 */
fun fileOf(url: HttpUrl): String? {
    if (!url.encodedPath.endsWith("/videoplayback")) return null
    val id = url.queryParameter("id") ?: return null
    val itag = url.queryParameter("itag") ?: return null
    return "$id:$itag:${url.queryParameter("clen").orEmpty()}"
}

/** Whether two addresses serve the same bytes: the same format and length. */
fun sameFile(a: HttpUrl, b: HttpUrl): Boolean {
    val length = a.queryParameter("clen")
    return a.queryParameter("itag") == b.queryParameter("itag") && length != null && length == b.queryParameter("clen") &&
        a.queryParameter("xtags").orEmpty() == b.queryParameter("xtags").orEmpty()
}
