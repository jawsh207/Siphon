package app.tube.siphon

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureInPictureWatchTest {
    private fun inWindow() = PictureInPictureWatch().apply { assertFalse(changed(true, onScreen = true)) }

    @Test fun closedStoppingFirst() {
        val watch = inWindow()
        assertFalse(watch.stopped())
        assertTrue(watch.changed(false, onScreen = false))
        assertFalse(watch.stopped())
    }

    @Test fun closedStoppingLast() {
        val watch = inWindow()
        assertFalse(watch.changed(false, onScreen = true))
        assertTrue(watch.stopped())
        assertFalse(watch.stopped())
    }

    @Test fun expanded() {
        val watch = inWindow()
        assertFalse(watch.changed(false, onScreen = true))
        watch.resumed()
        assertFalse(watch.stopped())
    }

    @Test fun screenOffKeepsPlaying() {
        val watch = inWindow()
        assertFalse(watch.stopped())
        assertFalse(watch.changed(false, onScreen = true))
        watch.resumed()
        assertFalse(watch.stopped())
    }

    @Test fun neverInWindow() {
        val watch = PictureInPictureWatch()
        assertFalse(watch.changed(false, onScreen = false))
        assertFalse(watch.stopped())
    }
}
