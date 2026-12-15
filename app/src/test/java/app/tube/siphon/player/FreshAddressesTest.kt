package app.tube.siphon.player

import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreshAddressesTest {
    private val old = "https://rr1.googlevideo.com/videoplayback?id=o-AB&itag=251&clen=4000000&sig=old"
    private val new = "https://rr2.googlevideo.com/videoplayback?id=o-CD&itag=251&clen=4000000&sig=new"

    /** A client whose "server" refuses [refused] addresses and answers 206 otherwise, noting each address asked. */
    private fun client(fresh: FreshAddresses, refused: Set<String>, asked: MutableList<String>) =
        OkHttpClient.Builder().addInterceptor(fresh).addInterceptor { chain ->
            val url = chain.request().url.toString()
            asked += url
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                .code(if (url in refused) 403 else 206).message("").body("".toResponseBody()).build()
        }.build()

    @Test fun swapsInAFreshAddressWhenRefused() {
        var lookups = 0
        val fresh = FreshAddresses(lookUp = { lookups++; listOf(new.replace("itag=251", "itag=137"), new) }, note = {})
        fresh.remember("song", old)
        val asked = mutableListOf<String>()
        val client = client(fresh, setOf(old), asked)
        assertEquals(206, client.newCall(Request.Builder().url(old).build()).execute().code)
        assertEquals(listOf(old, new), asked)
        // Later requests for the same file go straight to the new address.
        client.newCall(Request.Builder().url(old).build()).execute().close()
        assertEquals(new, asked.last())
        assertEquals(1, lookups)
    }

    @Test fun leavesARefusalWhenTheFreshFileDiffers() {
        val fresh = FreshAddresses(lookUp = { listOf(new.replace("clen=4000000", "clen=5")) }, note = {})
        fresh.remember("song", old)
        val asked = mutableListOf<String>()
        assertEquals(403, client(fresh, setOf(old), asked).newCall(Request.Builder().url(old).build()).execute().code)
        assertEquals(listOf(old), asked)
    }

    @Test fun unknownSongsAndOtherAddressesPassThrough() {
        val fresh = FreshAddresses(lookUp = { error("not asked") }, note = {})
        val asked = mutableListOf<String>()
        assertEquals(403, client(fresh, setOf(old), asked).newCall(Request.Builder().url(old).build()).execute().code)
        assertNull(fileOf("https://music.youtube.com/youtubei/v1/player".toHttpUrl()))
    }

    @Test fun sameFileMeansSameFormatAndLength() {
        assertTrue(sameFile(old.toHttpUrl(), new.toHttpUrl()))
        assertFalse(sameFile(old.toHttpUrl(), new.replace("itag=251", "itag=140").toHttpUrl()))
        assertFalse(sameFile(old.toHttpUrl(), "$new&xtags=drc%3D1".toHttpUrl()))
    }
}
