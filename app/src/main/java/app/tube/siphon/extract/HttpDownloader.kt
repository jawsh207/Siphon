package app.tube.siphon.extract

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request
import org.schabi.newpipe.extractor.downloader.Response
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException

/**
 * How NewPipe Extractor fetches pages: it builds each request, and this sends it with OkHttp
 * and hands back the reply. The extractor ships no network code of its own, so every app that
 * uses it writes one of these.
 *
 * Requests without a User-Agent get a desktop Firefox one, because YouTube serves its desktop
 * page layout to that, which is the layout the extractor reads. HTTP 429 ("too many requests")
 * is how YouTube asks for a captcha, so it's raised as the extractor's [ReCaptchaException].
 */
class HttpDownloader(private val client: OkHttpClient) : Downloader() {
    override fun execute(request: Request): Response {
        val body = request.dataToSend()?.let { data ->
            val contentType = request.headers().entries
                .firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }?.value?.firstOrNull()
            data.toRequestBody(contentType?.toMediaTypeOrNull())
        }
        val builder = okhttp3.Request.Builder()
            .url(request.url())
            .method(request.httpMethod(), body)
        var hasUserAgent = false
        request.headers().forEach { (name, values) ->
            if (name.equals("User-Agent", ignoreCase = true)) hasUserAgent = true
            // The extractor may give several values for one header; OkHttp sends each.
            builder.removeHeader(name)
            values.forEach { builder.addHeader(name, it) }
        }
        if (!hasUserAgent) builder.header("User-Agent", USER_AGENT)

        client.newCall(builder.build()).execute().use { reply ->
            if (reply.code == 429) throw ReCaptchaException("YouTube asked for a captcha", request.url())
            return Response(
                reply.code,
                reply.message,
                reply.headers.toMultimap(),
                reply.body.string(),
                reply.request.url.toString(),
            )
        }
    }

    /** The browser identity sent when the extractor doesn't choose one. */
    companion object {
        /** Desktop Firefox ESR, the browser NewPipe's own app also presents itself as. */
        const val USER_AGENT = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:140.0) Gecko/20100101 Firefox/140.0"
    }
}
