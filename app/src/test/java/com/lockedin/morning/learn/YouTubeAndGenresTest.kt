package com.lockedin.morning.learn

import com.lockedin.morning.data.Genres
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class YouTubeAndGenresTest {
    @Test fun idsInExtractsAllSupportedYouTubeFormatsAndDeduplicates() {
        val text = """
            https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=42
            https://youtu.be/abcDEF12345
            https://www.youtube.com/shorts/1234567890a, https://www.youtube.com/embed/ZYXWVUTSRQP
            https://www.youtube.com/live/qrstuvwx_12
            bareId_1234
            https://youtu.be/dQw4w9WgXcQ
            not-an-id too-short
        """.trimIndent()
        assertEquals(
            listOf("dQw4w9WgXcQ", "abcDEF12345", "1234567890a", "ZYXWVUTSRQP", "qrstuvwx_12", "bareId_1234"),
            YouTube.idsIn(text),
        )
        assertTrue(YouTube.idsIn("   ,  ").isEmpty())
    }

    @Test fun clockAndThumbFormatCleanly() {
        assertEquals("0:00", YouTube.clock(0))
        assertEquals("1:05", YouTube.clock(65))
        assertEquals("1:01:01", YouTube.clock(3661))
        assertEquals("https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg", YouTube.thumb("dQw4w9WgXcQ"))
    }

    @Test fun genresMatchesIgnoresCaseAndSpaces() {
        assertTrue(Genres.matches("3Blue1Brown", "3 blue 1 brown"))
        assertTrue(Genres.matches("Veritasium Official", "veritasium"))
        assertTrue(Genres.matches("TED", "TED-Ed"))
        assertFalse(Genres.matches("Kurzgesagt", "Veritasium"))
        assertFalse(Genres.matches("", "Veritasium"))
        assertFalse(Genres.matches("   ", "a"))
    }
}
