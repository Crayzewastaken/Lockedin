package com.lockedin.morning.learn

import com.lockedin.morning.learn.Mistakes.Why
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MistakesTest {
    private fun add(j: String, t: String, w: Why = Why.Careless, n: String = "", e: String = "bio") =
        Mistakes.add(j, e, t, n, w, "2026-12-10")

    @Test fun addAndList() {
        var j = add("", "Cells", Why.Gap, "mitosis")
        j = add(j, "Osmosis")
        val l = Mistakes.list(j, "bio")
        assertEquals(listOf("Cells", "Osmosis"), l.map { it.topic })
        assertEquals("mitosis", l[0].note)
        assertEquals(Why.Gap, l[0].why)
        assertTrue(l[0].id != l[1].id)
        assertTrue(Mistakes.list(j, "chem").isEmpty())
    }

    @Test fun capsEntriesAndDropsOldest() {
        var j = ""
        repeat(205) { j = add(j, "Topic $it") }
        val l = Mistakes.list(j, "bio")
        assertEquals(200, l.size)
        assertEquals("Topic 5", l.first().topic)
        assertEquals("Topic 204", l.last().topic)
    }

    @Test fun capsExams() {
        var j = ""
        repeat(32) { j = add(j, "x", e = "e$it") }
        assertTrue(Mistakes.list(j, "e0").isEmpty())
        assertEquals(1, Mistakes.list(j, "e31").size)
    }

    @Test fun countsOnlyOpen() {
        var j = add("", "A", Why.Careless)
        j = add(j, "B", Why.Careless)
        j = add(j, "C", Why.Gap)
        j = Mistakes.toggleFixed(j, "bio", Mistakes.list(j, "bio")[0].id)
        val c = Mistakes.counts(j, "bio")
        assertEquals(1, c[Why.Careless])
        assertEquals(1, c[Why.Gap])
        assertEquals(0, c[Why.Time])
        assertEquals(2, Mistakes.openCount(j, "bio"))
    }

    @Test fun topReason() {
        assertNull(Mistakes.top("", "bio"))
        var j = add("", "A", Why.Misread)
        j = add(j, "B", Why.Time)
        j = add(j, "C", Why.Time)
        assertEquals(Why.Time, Mistakes.top(j, "bio"))
        j = Mistakes.toggleFixed(j, "bio", Mistakes.list(j, "bio")[1].id)
        j = Mistakes.toggleFixed(j, "bio", Mistakes.list(j, "bio")[2].id)
        assertEquals(Why.Misread, Mistakes.top(j, "bio"))
    }

    @Test fun toggleFixedFlipsAndShare() {
        var j = add("", "A")
        j = add(j, "B")
        val id = Mistakes.list(j, "bio")[0].id
        j = Mistakes.toggleFixed(j, "bio", id)
        assertTrue(Mistakes.list(j, "bio")[0].fixed)
        assertEquals(0.5f, Mistakes.fixedShare(j, "bio"), 0.001f)
        j = Mistakes.toggleFixed(j, "bio", id)
        assertFalse(Mistakes.list(j, "bio")[0].fixed)
        assertEquals(j, Mistakes.toggleFixed(j, "bio", 999L))
    }

    @Test fun removeDeletesOne() {
        var j = add("", "A")
        j = add(j, "B")
        j = Mistakes.remove(j, "bio", Mistakes.list(j, "bio")[0].id)
        assertEquals(listOf("B"), Mistakes.list(j, "bio").map { it.topic })
        assertEquals(j, Mistakes.remove(j, "bio", 999L))
    }

    @Test fun badJsonIsSafe() {
        assertTrue(Mistakes.list("not json", "bio").isEmpty())
        assertTrue(Mistakes.list("{}", "bio").isEmpty())
        assertEquals(0, Mistakes.openCount("[1,2", "bio"))
        assertEquals(0f, Mistakes.fixedShare("", "bio"), 0f)
        val j = add("garbage", "A")
        assertEquals(1, Mistakes.list(j, "bio").size)
    }

    @Test fun blankTopicRejected() {
        assertEquals("", add("", "   "))
        val j = add("", "A")
        assertEquals(j, add(j, ""))
    }

    @Test fun trimsTopicAndNote() {
        val j = Mistakes.add("", "bio", "  " + "t".repeat(100) + "  ", "n".repeat(400), Why.Method, "2026-12-10")
        val e = Mistakes.list(j, "bio")[0]
        assertEquals(60, e.topic.length)
        assertEquals(300, e.note.length)
    }

    @Test fun cardTextAndAdvice() {
        assertEquals("Cells?", Mistakes.cardFront(" Cells "))
        assertEquals("Why?", Mistakes.cardFront("Why?"))
        assertEquals("Review this topic", Mistakes.cardBack("  "))
        assertEquals("Study that topic again", Mistakes.advice(Why.Gap))
    }
}
