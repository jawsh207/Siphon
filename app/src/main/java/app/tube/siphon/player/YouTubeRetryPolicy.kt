@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.tube.siphon.player

import androidx.media3.common.C
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy

/** How many times a piece of video is tried again after YouTube says "too many requests". */
private const val RATE_LIMIT_RETRIES = 6

/** The first wait after "too many requests"; each further one doubles, up to [MAX_WAIT_MS]. */
private const val FIRST_WAIT_MS = 2_000L

/** The longest wait between tries. */
private const val MAX_WAIT_MS = 30_000L

/**
 * When to try loading a piece of video again. ExoPlayer's own rule tries a few times within
 * seconds, which is right for a dropped connection but wrong when YouTube's video servers answer
 * HTTP 429 ("too many requests"): they want the client to slow down, and quick retries just get
 * 429 again until playback fails. So for 429 this waits as long as the server asks (Retry-After),
 * or 2, 4, 8… seconds, up to six times. A refused address (403, 404, 410) fails at once rather
 * than being asked again. Everything else is as ExoPlayer decides.
 */
class YouTubeRetryPolicy : DefaultLoadErrorHandlingPolicy() {
    override fun getRetryDelayMsFor(loadErrorInfo: LoadErrorHandlingPolicy.LoadErrorInfo): Long {
        // A refused address stays refused: asking again only wastes the time left in the buffer.
        // (A fresh address has already been tried by then; see FreshAddresses.) Fail at once, so
        // the video is reloaded while what's loaded still plays.
        if (responseCode(loadErrorInfo) in setOf(403, 404, 410)) return C.TIME_UNSET
        val http = rateLimited(loadErrorInfo) ?: return super.getRetryDelayMsFor(loadErrorInfo)
        if (loadErrorInfo.errorCount > RATE_LIMIT_RETRIES) return C.TIME_UNSET
        val asked = http.headerFields.entries.firstOrNull { it.key.equals("Retry-After", ignoreCase = true) }
            ?.value?.firstOrNull()?.trim()?.toLongOrNull()?.times(1000)
        val backoff = FIRST_WAIT_MS shl (loadErrorInfo.errorCount - 1).coerceIn(0, 10)
        return (asked ?: backoff).coerceAtMost(MAX_WAIT_MS)
    }

    override fun getMinimumLoadableRetryCount(dataType: Int): Int =
        maxOf(super.getMinimumLoadableRetryCount(dataType), RATE_LIMIT_RETRIES)

    /** The HTTP status behind this failure, if it was a refused request. */
    private fun responseCode(info: LoadErrorHandlingPolicy.LoadErrorInfo): Int? =
        generateSequence(info.exception as Throwable) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode

    /** The "too many requests" reply behind this failure, if that's what it is. */
    private fun rateLimited(info: LoadErrorHandlingPolicy.LoadErrorInfo): HttpDataSource.InvalidResponseCodeException? =
        generateSequence(info.exception as Throwable) { it.cause }
            .filterIsInstance<HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull { it.responseCode == 429 }
}
