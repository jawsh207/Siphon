package app.tube.siphon.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SubscriptionFilesTest {
    private val a = "UCuAXFkgsw1L7xaCfnd5JJOw"
    private val b = "UC_x5XG1OV2P6uZZ5FSM9Ttw"

    @Test fun readsNewPipeExport() {
        val file = """
            {"app_version":"0.28.0","app_version_int":1010,"subscriptions":[
              {"service_id":0,"url":"https://www.youtube.com/channel/$a","name":"First"},
              {"service_id":0,"url":"https://youtube.com/channel/$b/videos","name":"Second"},
              {"service_id":1,"url":"https://soundcloud.com/someone","name":"Elsewhere"},
              {"service_id":0,"url":"https://www.youtube.com/@handle","name":"Handle only"},
              {"service_id":0,"url":"https://www.youtube.com/channel/$a","name":"First again"}
            ]}
        """.trimIndent()
        val read = readSubscriptionFile(file)
        assertEquals(listOf(a, b), read.channels.map { it.channelId })
        assertEquals("https://www.youtube.com/channel/$b", read.channels[1].url)
        assertEquals("First", read.channels[0].name)
        assertEquals(3, read.skipped)
    }

    @Test fun missingNameFallsBackToId() {
        val read = readSubscriptionFile("""{"subscriptions":[{"service_id":0,"url":"https://www.youtube.com/channel/$a","name":""}]}""")
        assertEquals(a, read.channels.single().name)
    }

    @Test fun oddEntriesAreSkipped() {
        val read = readSubscriptionFile(
            """{"subscriptions":[{"service_id":0,"url":{"a":1},"name":"x"},"text",null,{"service_id":[],"url":"https://www.youtube.com/channel/$a","name":null}]}""",
        )
        assertEquals(listOf(a), read.channels.map { it.name })
        assertEquals(3, read.skipped)
    }

    @Test(expected = NotASubscriptionFile::class)
    fun rejectsOtherJson() {
        readSubscriptionFile("""{"something":"else"}""")
    }

    @Test(expected = NotASubscriptionFile::class)
    fun rejectsNonJson() {
        readSubscriptionFile("PK\u0003\u0004 a zip file")
    }

    @Test fun writtenFileReadsBack() {
        val subs = listOf(
            Subscription(b, "https://www.youtube.com/channel/$b", "beta", null, 1),
            Subscription(a, "https://www.youtube.com/channel/$a", "Alpha \"quoted\"", "https://yt3/avatar", 2),
        )
        val text = writeSubscriptionFile(subs, "0.2.0", 20261202)
        assertTrue(text.contains("\"app_version\": \"0.2.0\""))
        assertTrue(text.contains("\"app_version_int\": 20261202"))
        // Only NewPipe's own fields, so NewPipe accepts it.
        assertTrue(!text.contains("avatar"))
        val read = readSubscriptionFile(text)
        assertEquals(listOf(a, b), read.channels.map { it.channelId })
        assertEquals("Alpha \"quoted\"", read.channels[0].name)
        assertEquals(0, read.skipped)
    }
}
