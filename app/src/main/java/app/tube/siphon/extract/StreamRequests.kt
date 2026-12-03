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
        val numbered = if (url.queryParameter("rn") == null) {
            url.newBuilder().addQueryParameter("rn", requestNumber.getAndIncrement().toString()).build()
        } else {
            url
        }
        val builder = request.newBuilder()
            .url(numbered)
            .post(POST_BODY.toRequestBody(null))
            .header("Accept-Encoding", "identity")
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
