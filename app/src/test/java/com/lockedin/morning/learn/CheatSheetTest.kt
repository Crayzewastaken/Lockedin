package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CheatSheetTest {
    @Test fun addFilterPinAndRemoveRoundTrip() {
        var j = CheatSheet.add("", "bio", "ATP", "Energy currency of the cell", "Key fact")
        j = CheatSheet.add(j, "bio", "Photosynthesis", "6CO2 + 6H2O -> C6H12O6 + 6O2", "Formula")
        j = CheatSheet.add(j, "bio", "   ", "   ", "Date") // ignored
        val list = CheatSheet.notesOf(j, "bio")
        assertEquals(2, list.size)
        assertEquals("Formula", list[1].kind)

        j = CheatSheet.togglePin(j, "bio", 1)
        val ordered = CheatSheet.ordered(CheatSheet.notesOf(j, "bio"))
        assertTrue(ordered[0].pinned)
        assertEquals("Photosynthesis", ordered[0].title)
        assertFalse(ordered[1].pinned)

        assertEquals(1, CheatSheet.filter(ordered, "Formula").size)
        assertEquals(2, CheatSheet.filter(ordered, "All").size)

        j = CheatSheet.remove(j, "bio", 0)
        assertEquals(listOf("Photosynthesis"), CheatSheet.notesOf(j, "bio").map { it.title })
    }

    @Test fun badJsonAndUnknownKindFallBackSafely() {
        assertTrue(CheatSheet.notesOf("{broken", "bio").isEmpty())
        val j = CheatSheet.add("", "bio", "Rule", "Remember units", "NotAKind")
        assertEquals(CheatSheet.KINDS[0], CheatSheet.notesOf(j, "bio").first().kind)
    }

    @Test fun capsNotesPerExam() {
        var j = ""
        for (i in 1..45) j = CheatSheet.add(j, "bio", "Item $i", "Body $i", "Key fact")
        assertEquals(CheatSheet.MAX_ITEMS, CheatSheet.notesOf(j, "bio").size)
    }
}
