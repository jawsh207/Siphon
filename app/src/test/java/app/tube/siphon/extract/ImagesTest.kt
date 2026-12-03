package app.tube.siphon.extract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImagesTest {
    private val small = ImageOption("s", 120, 90)
    private val medium = ImageOption("m", 480, 360)
    private val large = ImageOption("l", 1280, 720)

    @Test fun picksSmallestThatIsWideEnough() {
        assertEquals("m", pickImage(listOf(large, small, medium), 400))
        assertEquals("m", pickImage(listOf(large, small, medium), 480))
    }

    @Test fun fallsBackToWidestWhenNoneIsWideEnough() {
        assertEquals("l", pickImage(listOf(small, large, medium), 2000))
    }

    @Test fun prefersKnownSizesOverUnknown() {
        assertEquals("s", pickImage(listOf(ImageOption("u", -1, -1), small), 480))
    }

    @Test fun usesUnknownSizeWhenThatIsAll() {
        assertEquals("u", pickImage(listOf(ImageOption("u", -1, -1)), 480))
    }

    @Test fun nothingOffered() {
        assertNull(pickImage(emptyList(), 480))
    }
}
