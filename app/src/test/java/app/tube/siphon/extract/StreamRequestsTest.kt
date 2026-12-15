package app.tube.siphon.extract

import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class StreamRequestsTest {
    private val sent = mutableListOf<Request>()
    private val client = OkHttpClient.Builder().addInterceptor(StreamRequests()).addInterceptor { chain ->
        sent += chain.request()
        Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(206).message("")
            .body("".toResponseBody()).build()
    }.build()

    private fun get(url: String, range: String? = null) {
        val request = Request.Builder().url(url).apply { if (range != null) header("Range", range) }.build()
        client.newCall(request).execute().close()
    }

    @Test fun audioRequestsKeepTheRangeHeaderAndCount() {
        val url = "https://rr1.googlevideo.com/videoplayback?id=o-AB&itag=251&clen=100"
        get(url, "bytes=500-999")
        get(url, "bytes=1000-")
        val (first, second) = sent
        assertEquals("POST", first.method)
        assertEquals("bytes=500-999", first.header("Range"))
        assertNull(first.url.queryParameter("range"))
        assertEquals("1", first.url.queryParameter("rn"))
        assertEquals("bytes=1000-", second.header("Range"))
        assertEquals("2", second.url.queryParameter("rn"))
    }

    @Test fun theWholeFileNeedsNoRange() {
        get("https://rr1.googlevideo.com/videoplayback?id=o-AB&itag=251", "bytes=0-")
        assertNull(sent.single().header("Range"))
    }

    @Test fun otherRequestsPassThrough() {
        get("https://i.ytimg.com/vi/abc/hq.jpg", "bytes=0-10")
        assertEquals("GET", sent.single().method)
        assertEquals("bytes=0-10", sent.single().header("Range"))
    }
}
