package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VoteSourceTest {
    @Test fun readsCounts() {
        val json = """{"id":"dQw4w9WgXcQ","dateCreated":"2021-11-10T20:06:47Z","likes":17123456,"dislikes":456789,"rating":4.9,"viewCount":1600000000,"deleted":false}"""
        assertEquals(VoteCounts(17123456, 456789), parseVotes(json))
    }

    @Test fun missingOneCount() {
        assertEquals(VoteCounts(10, -1), parseVotes("""{"likes":10}"""))
    }

    @Test fun notTheRightReply() {
        assertNull(parseVotes("""{"title":"Not Found","status":404}"""))
        assertNull(parseVotes("<html>"))
    }
}
