package com.lockedin.morning.learn

import com.lockedin.morning.data.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecallAndPhotoTest {
    // ---- Recall

    @Test fun recallIdAndPrefix() {
        val s = StudySession(day = "2026-12-19", t = 123456L, subject = "Bio", kind = "timer", sec = 600, stops = 0, reached = true)
        assertEquals("study-123456", Recall.id(s))
        assertTrue(Recall.isStudy(Recall.id(s)))
        assertFalse(Recall.isStudy("yt-abc"))
    }

    @Test fun parseExtractsJsonFromProseAndFiltersInvalidCards() {
        val raw = """
            Here you go:
            ```json
            {"cards":[
              {"front":"Q1","back":"A1"},
              {"front":"Q1","back":"A1"},
              {"front":"","back":"missing q"},
              {"front":"missing a","back":"   "},
              {"front":" Q2 ","back":" A2 "}
            ]}
            ```
        """.trimIndent()
        assertEquals(listOf(Recall.QA("Q1", "A1"), Recall.QA("Q2", "A2")), Recall.parse(raw))
    }

    @Test(expected = Exception::class)
    fun parseThrowsWhenNoJsonObject() {
        Recall.parse("no braces here")
    }

    @Test fun builtInHandlesPairsClozeAndLongTextCap() {
        val text = """
            - Mitochondria: Makes energy for the cell.
            • ATP = main energy carrier.
            Water boils at 100 degrees Celsius.
            Too short.
        """.trimIndent()
        val cards = Recall.builtIn(text)
        assertEquals(3, cards.size)
        assertEquals(Recall.QA("Mitochondria", "Makes energy for the cell"), cards[0])
        assertEquals(Recall.QA("ATP", "main energy carrier"), cards[1])
        assertTrue(cards[2].front.contains("_____"))
        assertEquals("100", cards[2].back) // digits score highest (30)

        val many = (1..25).joinToString("\n") { "Term$it: Meaning number $it" }
        val capped = Recall.builtIn(many)
        assertEquals(Recall.MAX_CARDS, capped.size)
        // Spread across the whole text, not only the first 12 lines.
        assertTrue(capped.last().front != "Term12")
    }

    // ---- Photo

    @Test fun photoJoinRejoinsHyphensDropsPageNumbersAndJoinsParagraphs() {
        val blocks = listOf(
            listOf("  14  "),
            listOf("Photo-", "synthesis happens", "in leaves."),
            listOf("   ", ""),
            listOf("Water travels", "upward via xylem."),
        )
        assertEquals("Photosynthesis happens in leaves.\nWater travels upward via xylem.", Photo.join(blocks))
    }
}
