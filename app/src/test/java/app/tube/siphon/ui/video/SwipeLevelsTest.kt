package app.tube.siphon.ui.video

import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeLevelsTest {
    @Test fun zones() {
        assertEquals(SwipeZone.Brightness, swipeZone(10f, 900f))
        assertEquals(SwipeZone.Middle, swipeZone(450f, 900f))
        assertEquals(SwipeZone.Volume, swipeZone(890f, 900f))
    }

    @Test fun levels() {
        // Up raises, down lowers; 80% of the height is the whole range; never past the ends.
        assertEquals(0.75f, levelAfterDrag(0.5f, -200f, 1000f), 0.001f)
        assertEquals(0.25f, levelAfterDrag(0.5f, 200f, 1000f), 0.001f)
        assertEquals(1f, levelAfterDrag(0.5f, -900f, 1000f), 0.001f)
        assertEquals(0f, levelAfterDrag(0.2f, 900f, 1000f), 0.001f)
    }
}
