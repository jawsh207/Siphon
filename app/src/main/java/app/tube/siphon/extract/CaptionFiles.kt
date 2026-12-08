package app.tube.siphon.extract

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resumeWithException
import kotlin.coroutines.resume
import java.util.concurrent.Executors
import java.util.Locale
import java.nio.ByteBuffer
import java.io.ByteArrayOutputStream
import android.net.http.UrlResponseInfo
import android.net.http.UrlRequest
import android.net.http.HttpException
import android.net.http.HttpEngine
import android.content.Context
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request

/** One caption: its text (lines split by \n) and when it shows, in milliseconds. */
data class CaptionCue(val startMs: Long, val endMs: Long, val text: String)

/** What fetching a caption track came to. */
sealed interface CaptionFetch {
    /**
     * The captions, in order. [fromTranscript] when they came from YouTube's transcript instead
     * of the track asked for, so they may be in another language.
     */
    data class Loaded(val cues: List<CaptionCue>, val fromTranscript: Boolean = false) : CaptionFetch

    /** YouTube answered, but with no captions in it. */
    data object Empty : CaptionFetch

    /**
     * YouTube wants a proof-of-origin token for this video's captions, which only its own web
     * player can make; asking without one gets an empty answer.
     */
    data object NeedsToken : CaptionFetch

    /** The request failed: HTTP [code], or 0 when YouTube couldn't be reached. */
    data class Failed(val code: Int) : CaptionFetch
}

/**
 * Fetches a video's caption track from YouTube's caption server (the [Caption.url] the extractor
 * gave, in YouTube's "json3" form) when the user turns it on, one track at a time.
 *
 * That server answers "too many requests" (HTTP 429) to connections that don't look like a web
 * browser's, judging by how the secure connection is opened rather than by any header. So the
 * request goes through Android's own copy of Chrome's network stack (HttpEngine, part of Android
 * since 14), which opens connections the way Chrome does, with a Chrome user agent to match; the
 * app's usual client (OkHttp) is used only if that isn't available. When the caption server still
 * refuses, the same captions come from YouTube's transcript service ([TranscriptSource]). The
 * answer says plainly what happened, so the player can tell the user why nothing shows.
 */
class CaptionSource(private val context: Context, private val client: OkHttpClient) {
    private val transcripts = TranscriptSource(client)
    private val engine: HttpEngine? by lazy { runCatching { HttpEngine.Builder(context).build() }.getOrNull() }
    private val executor = Executors.newSingleThreadExecutor()

    /**
     * [caption]'s captions: from the caption server, and if it won't give them (it often answers
     * apps "too many requests" or nothing at all, wanting a token only YouTube's website can
     * make), from the transcript panel on YouTube's website instead ([TranscriptSource]; that
     * gives the video's main transcript, whichever track was chosen). If both fail, the caption
     * server's answer is what's reported.
     */
    suspend fun fetch(caption: Caption): CaptionFetch {
        synchronized(loaded) { loaded[caption.url] }?.let { return it }
        return fetchFresh(caption).also { if (it is CaptionFetch.Loaded) synchronized(loaded) { loaded[caption.url] = it } }
    }

    // Tracks loaded this run, the last 20, so reopening a video doesn't fetch its captions again.
    private val loaded = object : LinkedHashMap<String, CaptionFetch.Loaded>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CaptionFetch.Loaded>?) = size > 20
    }

    /** [fetch] without what's kept. */
    private suspend fun fetchFresh(caption: Caption): CaptionFetch {
        val direct = fetchDirect(caption.url)
        if (direct is CaptionFetch.Loaded) return direct
        val videoId = Regex("""[?&]v=([^&]+)""").find(caption.url)?.groupValues?.get(1) ?: return direct
        val fromTranscript = transcripts.fetch(videoId)
        return if (fromTranscript is CaptionFetch.Loaded) fromTranscript else direct
    }

    /** The captions at [url], from the caption server. */
    private suspend fun fetchDirect(url: String): CaptionFetch = withContext(Dispatchers.IO) {
        try {
            val (code, body) = engine?.let { get(it, url) } ?: getWithOkHttp(url)
            if (code !in 200..299) {
                CaptionFetch.Failed(code)
            } else {
                val cues = parseJson3(body)
                when {
                    cues.isNotEmpty() -> CaptionFetch.Loaded(cues)
                    needsToken(url) -> CaptionFetch.NeedsToken
                    else -> CaptionFetch.Empty
                }
            }
        } catch (_: IOException) {
            CaptionFetch.Failed(0)
        }
    }

    /** GETs [url] through HttpEngine: the status code and the body as text. */
    private suspend fun get(engine: HttpEngine, url: String): Pair<Int, String> = suspendCancellableCoroutine { done ->
        val body = ByteArrayOutputStream()
        val callback = object : UrlRequest.Callback {
            override fun onRedirectReceived(request: UrlRequest, info: UrlResponseInfo, newLocationUrl: String) = request.followRedirect()

            override fun onResponseStarted(request: UrlRequest, info: UrlResponseInfo) = request.read(ByteBuffer.allocateDirect(32 * 1024))

            override fun onReadCompleted(request: UrlRequest, info: UrlResponseInfo, buffer: ByteBuffer) {
                buffer.flip()
                val bytes = ByteArray(buffer.remaining())
                buffer.get(bytes)
                body.write(bytes)
                buffer.clear()
                request.read(buffer)
            }

            override fun onSucceeded(request: UrlRequest, info: UrlResponseInfo) {
                if (done.isActive) done.resume(info.httpStatusCode to body.toString(Charsets.UTF_8))
            }

            override fun onFailed(request: UrlRequest, info: UrlResponseInfo?, error: HttpException) {
                if (done.isActive) done.resumeWithException(IOException(error))
            }

            override fun onCanceled(request: UrlRequest, info: UrlResponseInfo?) {
                if (done.isActive) done.resumeWithException(IOException("cancelled"))
            }
        }
        val request = engine.newUrlRequestBuilder(url, executor, callback)
            .addHeader("User-Agent", CHROME_USER_AGENT)
            .addHeader("Referer", "https://www.youtube.com/")
            .addHeader("Accept-Language", "${Locale.getDefault().toLanguageTag()},en;q=0.8")
            .build()
        done.invokeOnCancellation { request.cancel() }
        request.start()
    }

    /** GETs [url] with OkHttp, for when HttpEngine isn't there. */
    private fun getWithOkHttp(url: String): Pair<Int, String> {
        val request = Request.Builder().url(url).header("User-Agent", HttpDownloader.USER_AGENT).build()
        return client.newCall(request).execute().use { it.code to it.body.string() }
    }

    private companion object {
        /** Chrome on Android, in the shortened form Chrome itself now sends. */
        const val CHROME_USER_AGENT = "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/142.0.0.0 Mobile Safari/537.36"
    }
}

/** Whether YouTube marked a caption address as needing a proof-of-origin token ("exp=xpe"). */
fun needsToken(url: String): Boolean = Regex("""[?&]exp=xp[ev](&|$)""").containsMatchIn(url)

/** [url] asking for YouTube's json3 caption form instead of whatever it asked for. */
fun asJson3(url: String): String =
    if (Regex("""[?&]fmt=""").containsMatchIn(url)) url.replace(Regex("""([?&])fmt=[^&]*"""), "$1fmt=json3") else "$url&fmt=json3"

/**
 * Reads YouTube's json3 captions: a list of events, each with a start, a length and pieces of
 * text. Pieces are joined; events with no visible text (auto captions use some only to break
 * lines) are left out. An event without a length lasts until the next one starts. Empty if the
 * text isn't json3.
 */
fun parseJson3(json: String): List<CaptionCue> = try {
    val events = Json.parseToJsonElement(json).jsonObject["events"]?.jsonArray.orEmpty()
    val raw = events.mapNotNull { element ->
        val event = element.jsonObject
        val start = event["tStartMs"]?.jsonPrimitive?.longOrNull ?: return@mapNotNull null
        val length = event["dDurationMs"]?.jsonPrimitive?.longOrNull
        val text = event["segs"]?.jsonArray.orEmpty()
            .joinToString("") { it.jsonObject["utf8"]?.jsonPrimitive?.contentOrNull.orEmpty() }
            .trim('\n', ' ')
        // aAppend events only add a line break to the one before.
        if (text.isBlank() || event["aAppend"]?.jsonPrimitive?.intOrNull == 1) return@mapNotNull null
        Triple(start, length, text)
    }
    raw.mapIndexed { i, (start, length, text) ->
        val end = if (length != null && length > 0) start + length else raw.getOrNull(i + 1)?.first ?: start + 3_000
        CaptionCue(start, end, text)
    }.sortedBy { it.startMs }
} catch (_: Exception) {
    emptyList()
}

/**
 * The captions to show at [positionMs]: those under way, at most the last two (auto captions
 * overlap as each new line rolls in under the last), oldest first.
 */
fun activeCues(cues: List<CaptionCue>, positionMs: Long): List<CaptionCue> =
    cues.filter { positionMs >= it.startMs && positionMs < it.endMs }.takeLast(2)
