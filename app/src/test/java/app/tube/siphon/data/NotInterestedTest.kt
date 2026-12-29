package app.tube.siphon.data

import app.tube.siphon.extract.Video
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotInterestedTest {
    private val channel = "UC" + "a".repeat(22)

    private fun video(id: String, channelUrl: String?) =
        Video("https://www.youtube.com/watch?v=$id", id, id, "c", channelUrl, null, 60, 1, null, null, false, false)

    @Test fun hidesVideosAndWholeChannels() {
        val hidden = hiddenSetOf(listOf(HiddenItem("v1", HiddenItem.VIDEO, "t", 0), HiddenItem(channel, HiddenItem.CHANNEL, "c", 0)))
        assertTrue(hidden.hides(video("v1", null)))
        assertTrue(hidden.hides(video("v2", "https://www.youtube.com/channel/$channel")))
        assertFalse(hidden.hides(video("v2", "https://www.youtube.com/channel/UC" + "b".repeat(22))))
        assertFalse(hidden.hides(video("v2", null)))
        assertFalse(HiddenSet().hides(video("v1", null)))
    }

    @Test fun channelsAreKnownByIdOrFailingThatAddress() {
        assertEquals(channel, channelKeyOf("https://www.youtube.com/channel/$channel"))
        assertEquals("https://www.youtube.com/@someone", channelKeyOf("https://www.youtube.com/@someone"))
    }

    @Test fun groupsByNameWithTheirChannels() {
        val groups = groupsOf(
            listOf(GroupRow(1, "news", 0), GroupRow(2, "Music", 0), GroupRow(3, "Empty", 0)),
            listOf(GroupMember(1, "a"), GroupMember(1, "b"), GroupMember(2, "a"), GroupMember(9, "gone")),
        )
        assertEquals(listOf("Empty", "Music", "news"), groups.map { it.name })
        assertEquals(listOf(emptySet(), setOf("a"), setOf("a", "b")), groups.map { it.channelIds })
    }
}
