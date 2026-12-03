package app.tube.siphon.extract

import okhttp3.Interceptor
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.schabi.newpipe.extractor.services.youtube.YoutubeParsingHelper
import java.util.concurrent.atomic.AtomicLong

/**
 * Makes the player's requests for video and audio look the way YouTube's video servers
 * (googlevideo.com/videoplayback) expect from the client the stream addresses came from, as
 * NewPipe's player does. Without this they answer with HTTP 403 or slow to a crawl:
 *
 * - requests are sent as POST with the two-byte body YouTube's own apps send;
 * - each carries a request number (`rn`), counting up;
 * - the part of the file wanted goes in the address (`range=start-end`) instead of a Range
 *   header. YouTube then answers 200 rather than 206, so the reply is relabelled as the partial
 *   content it is, or the player would think it got the file from the start;
 * - the browser identity matches the client: Apple Vision for streams from that client, desktop
 *   Firefox otherwise, with a browser's Origin and Referer for streams from the web client.
 *
 * Other requests (thumbnails, pages) pass through unchanged.
 */
class StreamRequests : Interceptor {
    private val requestNumber = AtomicLong(0)

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val url = request.url
        if (!url.host.endsWith("googlevideo.com") || !url.encodedPath.startsWith("/videoplayback")) {
            return chain.proceed(request)
        }
        val text = url.toString()
        val newUrl = url.newBuilder()
        if (url.queryParameter("rn") == null) newUrl.addQueryParameter("rn", requestNumber.getAndIncrement().toString())
        val range = request.header("Range")?.let(::parseRange)
        if (range != null && url.queryParameter("range") == null) {
            newUrl.addQueryParameter("range", "${range.first}-${range.second ?: ""}")
        }
        val builder = request.newBuilder()
            .url(newUrl.build())
            .post(POST_BODY.toRequestBody(null))
            // This runs after OkHttp has filled in the request's headers (it has to, to see
            // redirects), so the new body's length is set here; without it YouTube answers 411.
            .header("Content-Length", POST_BODY.size.toString())
            .removeHeader("Transfer-Encoding")
            .header("Accept-Encoding", "identity")
        // The range now travels in the address (or, from the very start, isn't needed).
        if (range != null || request.header("Range")?.trim() == "bytes=0-") builder.removeHeader("Range")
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
        val response = chain.proceed(builder.build())
        if (range == null || response.code != 200) return response
        val length = response.body.contentLength()
        val end = range.second ?: if (length >= 0) range.first + length - 1 else null
        return response.newBuilder()
            .code(206)
            .message("Partial Content")
            .header("Content-Range", "bytes ${range.first}-${end ?: ""}/*")
            .build()
    }

    /** The body shared by every request. */
    private companion object {
        /** "x" and a zero byte, what YouTube's own apps send. */
        val POST_BODY = byteArrayOf(0x78, 0)
    }
}

/**
 * The start and end (null if open-ended) of a "bytes=start-end" Range header; null for any other
 * form, which is then left as a header.
 */
internal fun parseRange(header: String): Pair<Long, Long?>? {
    val match = Regex("^bytes=(\\d+)-(\\d*)$").matchEntire(header.trim()) ?: return null
    val start = match.groupValues[1].toLongOrNull() ?: return null
    val end = match.groupValues[2].ifEmpty { null }?.toLongOrNull()
    if (end != null && end < start) return null
    // A request for the whole file from the start needs no range at all.
    if (start == 0L && end == null) return null
    return start to end
}
