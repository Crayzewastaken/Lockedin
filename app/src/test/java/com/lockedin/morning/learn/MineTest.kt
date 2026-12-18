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
}
