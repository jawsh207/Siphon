package app.tube.siphon.player

import app.tube.siphon.extract.Caption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CaptionsTest {
    private fun track(language: String, auto: Boolean) = Caption("u:$language:$auto", language, language, auto)

    @Test fun prefersWrittenInThePhonesLanguage() {
        val tracks = listOf(track("de", false), track("en", true), track("en-GB", false))
        assertEquals(track("en-GB", false), defaultCaption(tracks, "en"))
    }

    @Test fun automaticInTheLanguageBeatsWrittenInAnother() {
        assertEquals(track("en", true), defaultCaption(listOf(track("de", false), track("en", true)), "en"))
    }

    @Test fun otherwiseWrittenThenAnything() {
        assertEquals(track("de", false), defaultCaption(listOf(track("fr", true), track("de", false)), "en"))
        assertEquals(track("fr", true), defaultCaption(listOf(track("fr", true)), "en"))
        assertNull(defaultCaption(emptyList(), "en"))
    }
}
