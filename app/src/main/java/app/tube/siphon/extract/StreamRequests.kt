package app.tube.siphon.extract

import okhttp3.Interceptor
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Makes the player's requests for video and audio look the way YouTube's video servers
 * (googlevideo.com/videoplayback) expect from the client the stream addresses came from, as
 * NewPipe's player does. Without this they answer with HTTP 403 or slow to a crawl:
 *
 * - requests are sent as POST with the two-byte body YouTube's own apps send;
 * - each carries a request number (`rn`), counting up from 1 for each file, as YouTube's own
 *   players do;
 * - the part of the file wanted stays in the Range header, as NewPipe does for whole audio files
 *   (it moves it into the address only for live and segmented streams, which Pluck doesn't play).
 *   YouTube answers 206 with just that part; if it ever sends the whole file instead (200), the
 *   player skips to the part it asked for itself;
 * - the browser identity matches the client: Apple Vision for streams from that client, desktop
 *   Firefox otherwise, with a browser's Origin and Referer for streams from the web client.
 *
 * Other requests (thumbnails, pages) pass through unchanged.
 */
class StreamRequests : Interceptor {
    private val requestNumbers = ConcurrentHashMap<String, AtomicLong>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (!url.host.endsWith("googlevideo.com") || !url.encodedPath.startsWith("/videoplayback")) {
            return chain.proceed(request)
        }
        val text = url.toString()
        val newUrl = url.newBuilder()
        if (url.queryParameter("rn") == null) {
            if (requestNumbers.size > 200) requestNumbers.clear()
            val file = "${url.queryParameter("id")}:${url.queryParameter("itag")}"
            newUrl.addQueryParameter("rn", requestNumbers.getOrPut(file) { AtomicLong(0) }.incrementAndGet().toString())
        }
        val builder = request.newBuilder()
            .url(newUrl.build())
            .post(POST_BODY.toRequestBody(null))
            // This runs after OkHttp has filled in the request's headers (it has to, to see
            // redirects), so the new body's length is set here; without it YouTube answers 411.
            .header("Content-Length", POST_BODY.size.toString())
            .removeHeader("Transfer-Encoding")
            .header("Accept-Encoding", "identity")
        // The whole file from the start needs no range.
        if (request.header("Range")?.trim() == "bytes=0-") builder.removeHeader("Range")
        if (YoutubeParsingHelper.isVisionOsStreamingUrl(text)) {
            builder.header("User-Agent", YoutubeParsingHelper.getVisionOsUserAgent(null))
        } else {
            builder.header("User-Agent", HttpDownloader.USER_AGENT)
        }
        if (YoutubeParsingHelper.isWebStreamingUrl(text)) {
            builder.header("Origin", "https://www.youtube.com")
            builder.header("Referer", "https://www.youtube.com/")
            builder.header("Sec-Fetch-Dest", "empty")
            builder.header("Sec-Fetch-Mode", "cors")
            builder.header("Sec-Fetch-Site", "cross-site")
        }
        return chain.proceed(builder.build())
    }

    /** The body shared by every request. */
    private companion object {
        /** "x" and a zero byte, what YouTube's own apps send. */
        val POST_BODY = byteArrayOf(0x78, 0)
    }
}
