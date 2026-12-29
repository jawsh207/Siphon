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
        assertEquals(queue, second.wentBack())
        assertNull(queue.previous)
    }

    @Test fun currentComparedByVideo() {
        val queue = PlayQueue("List", listOf(a, b), 0)
        assertTrue(queue.isCurrent("https://youtu.be/aaaaaaaaaaa"))
        assertFalse(queue.isCurrent(b.url))
    }
}
