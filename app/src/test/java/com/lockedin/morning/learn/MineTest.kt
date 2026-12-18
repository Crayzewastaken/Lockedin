package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MineTest {
    @Test fun oneCardForEachHiddenWord() {
        val s = "Mitochondria make energy for the cell."
        val cards = Mine.gaps(s, setOf(0, 5))
        assertEquals(2, cards.size)
        assertEquals("_____ make energy for the cell.", cards[0].front)
        assertEquals("Mitochondria", cards[0].back)
        assertEquals("Mitochondria make energy for the _____.", cards[1].front)
        assertEquals("cell", cards[1].back)
    }

    @Test fun punctuationIsNotAGap() {
        assertTrue(Mine.gaps("Yes — no", setOf(1)).isEmpty())
        assertTrue(Mine.gaps("one two", setOf(7)).isEmpty())
    }

    @Test fun setIdsAreStudyNotes() {
        assertTrue(Recall.isStudy(Mine.id(null)))
        assertTrue(Notes.isNote(Mine.id(null)))
    }

    @Test fun pastedListOneCardPerLine() {
        val p = Mine.parseList("""
            der Hund - the dog
            la mesa	the table
            H2O; water
            Capital of France: Paris
            just a line
            • 2 + 2 = 4
        """.trimIndent())
        assertEquals(5, p.cards.size)
        assertEquals(1, p.skipped)
        assertEquals(Mine.QA("der Hund", "the dog"), p.cards[0])
        assertEquals(Mine.QA("la mesa", "the table"), p.cards[1])
        assertEquals(Mine.QA("Capital of France", "Paris"), p.cards[3])
        assertEquals(Mine.QA("2 + 2", "4"), p.cards[4])
    }

    @Test fun bothWays() {
        assertEquals(listOf(Mine.QA("a", "b"), Mine.QA("b", "a")), Mine.both(listOf(Mine.QA("a", "b"))))
    }

    @Test fun sharedListPastesBack() {
        val cards = listOf(
            com.lockedin.morning.data.Card(videoId = "x", kind = "flash", front = "Why; and how?", back = "Because - it is\nso"),
            com.lockedin.morning.data.Card(videoId = "x", kind = "flash", front = "2 + 2", back = "4"),
        )
        val back = Mine.parseList(Mine.asList(cards))
        assertEquals(0, back.skipped)
        assertEquals(listOf(Mine.QA("Why, and how?", "Because - it is so"), Mine.QA("2 + 2", "4")), back.cards)
    }

    @Test fun listOrNotes() {
        assertTrue(Mine.looksLikeList("a - b\nc - d\ne - f"))
        assertTrue(!Mine.looksLikeList("Photosynthesis happens in leaves. It needs light.\nPlants are green."))
        assertTrue(!Mine.looksLikeList("a - b\nc - d"))
    }
}
