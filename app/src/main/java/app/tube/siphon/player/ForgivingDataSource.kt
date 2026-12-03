@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package app.tube.siphon.player

import android.net.Uri
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import java.io.IOException

/**
 * Fetches caption files, and turns a failed fetch into an empty caption file instead of an
 * error. The player loads every caption track alongside the video, and one failing (YouTube's
 * caption server often answers apps with HTTP 429, "too many requests") would otherwise stop the
 * video itself from playing. A track that couldn't be fetched just shows no captions.
 */
class ForgivingDataSource(private val delegate: DataSource) : DataSource {
    private var fallback: ByteArrayDataSource? = null

    override fun addTransferListener(transferListener: TransferListener) = delegate.addTransferListener(transferListener)

    override fun open(dataSpec: DataSpec): Long = try {
        fallback = null
        delegate.open(dataSpec)
    } catch (_: IOException) {
        runCatching { delegate.close() }
        val empty = ByteArrayDataSource(EMPTY_CAPTIONS)
        fallback = empty
        empty.open(DataSpec(dataSpec.uri))
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        fallback?.read(buffer, offset, length) ?: delegate.read(buffer, offset, length)

    override fun getUri(): Uri? = fallback?.uri ?: delegate.uri

    override fun getResponseHeaders(): Map<String, List<String>> = if (fallback != null) emptyMap() else delegate.responseHeaders

    override fun close() {
        fallback?.close()
        fallback = null
        delegate.close()
    }

    /** Makes a [ForgivingDataSource] around each data source [delegate] makes. */
    class Factory(private val delegate: DataSource.Factory) : DataSource.Factory {
        override fun createDataSource(): DataSource = ForgivingDataSource(delegate.createDataSource())
    }

    /** What stands in for a caption file that couldn't be fetched. */
    private companion object {
        /** A valid WebVTT file with no captions in it. */
        val EMPTY_CAPTIONS = "WEBVTT\n\n".encodeToByteArray()
    }
}
