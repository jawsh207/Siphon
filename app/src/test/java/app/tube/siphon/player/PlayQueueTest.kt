package app.tube.siphon.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayQueueTest {
    private val a = QueuedVideo("https://www.youtube.com/watch?v=aaaaaaaaaaa", "A")
    private val b = QueuedVideo("https://www.youtube.com/watch?v=bbbbbbbbbbb", "B")

    @Test fun movesThrough() {
        val queue = PlayQueue("List", listOf(a, b), 0)
        assertEquals(b, queue.next)
        val second = queue.advanced()
        assertEquals(b, second.current)
        assertNull(second.next)
        assertEquals(a, second.previous)
        assertEquals(queue, second.movedTo(a.url, forward = false))
        assertNull(queue.previous)
    }

    @Test fun passesOverVideos() {
        val c = QueuedVideo("https://www.youtube.com/watch?v=ccccccccccc", "C")
        val queue = PlayQueue("List", listOf(a, b, c, a), 1)
        assertEquals(listOf(c, a), queue.others(forward = true))
        assertEquals(listOf(a), queue.others(forward = false))
        assertEquals(3, queue.movedTo("https://youtu.be/aaaaaaaaaaa", forward = true)!!.index)
        assertEquals(0, queue.movedTo(a.url, forward = false)!!.index)
        assertNull(queue.movedTo(c.url, forward = false))
        assertEquals(emptyList<QueuedVideo>(), queue.copy(index = 3).others(forward = true))
    }

    @Test fun currentComparedByVideo() {
        val queue = PlayQueue("List", listOf(a, b), 0)
        assertTrue(queue.isCurrent("https://youtu.be/aaaaaaaaaaa"))
        assertFalse(queue.isCurrent(b.url))
    }
}
