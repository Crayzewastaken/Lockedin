package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RereadTest {
    private val d0 = LocalDate.of(2026, 12, 1)

    @Test fun expandingGapsWithoutExamCap() {
        val p0 = Reread.nextDue(d0, emptyList(), null)
        assertEquals(d0.plusDays(1), p0.first)
        assertEquals(1, p0.second)

        val p1 = Reread.nextDue(d0, listOf(d0.plusDays(1)), null)
        assertEquals(d0.plusDays(4), p1.first)
        assertEquals(3, p1.second)

        val p2 = Reread.nextDue(d0, listOf(d0.plusDays(1), d0.plusDays(4)), null)
        assertEquals(d0.plusDays(11), p2.first)
        assertEquals(7, p2.second)

        val p3 = Reread.nextDue(d0, listOf(d0.plusDays(1), d0.plusDays(4), d0.plusDays(11)), null)
        assertEquals(d0.plusDays(25), p3.first)
        assertEquals(14, p3.second)

        val p4 = Reread.nextDue(d0, listOf(d0.plusDays(1), d0.plusDays(4), d0.plusDays(11), d0.plusDays(25)), null)
        assertEquals(d0.plusDays(55), p4.first)
        assertEquals(30, p4.second)
    }

    @Test fun nextDuePullsForwardToDayBeforeExam() {
        val exam = d0.plusDays(10) // eve = d0 + 9
        val p1 = Reread.nextDue(d0, listOf(d0.plusDays(1), d0.plusDays(4)), exam)
        // Gap 7 would land on d0 + 11 (after exam), so it pulls to d0 + 9.
        assertEquals(d0.plusDays(9), p1.first)
        assertEquals(5, p1.second)
    }

    @Test fun chapterReadOrRereadOnEveIsReady() {
        val exam = d0.plusDays(5)
        val eve = exam.minusDays(1)
        assertNull(Reread.nextDue(eve, emptyList(), exam).first)
        assertNull(Reread.nextDue(d0, listOf(eve), exam).first)
        assertNull(Reread.nextDue(d0, listOf(exam), exam).first)
    }

    @Test fun itemsClassifyUnreadDueSoonAndReady() {
        val e = Exams.Exam(
            id = "bio", title = "Biology", date = "2026-12-20", created = "2026-12-01",
            chapters = listOf(
                Exams.Chapter("Cells", "2026-12-01"),        // due 2026-12-02 -> late on 12-05
                Exams.Chapter("Enzymes", "2026-12-04"),      // pass 12-05 -> next 12-08 (soon)
                Exams.Chapter("Genetics", "2026-12-19"),     // read on eve -> ready
                Exams.Chapter("Ecology", ""),                // unread
            ),
        )
        val json = Reread.mark("", "bio", "Enzymes", LocalDate.of(2026, 12, 5))
        val items = Reread.items(e, json, LocalDate.of(2026, 12, 5))
        assertEquals(Reread.State.Due, items[0].state)
        assertEquals(-3, items[0].daysUntil)
        assertEquals(Reread.State.Soon, items[1].state)
        assertEquals(3, items[1].daysUntil)
        assertEquals(Reread.State.Ready, items[2].state)
        assertEquals(Reread.State.Unread, items[3].state)
        assertEquals(1, Reread.dueCount(e, json, LocalDate.of(2026, 12, 5)))
    }

    @Test fun markIsIdempotentAndUnmarkRestores() {
        var j = Reread.mark("", "bio", "Cells", d0.plusDays(1))
        j = Reread.mark(j, "bio", "Cells", d0.plusDays(1))
        assertEquals(listOf(d0.plusDays(1)), Reread.passesOf(j, "bio")["Cells"])

        j = Reread.mark(j, "bio", "Cells", d0.plusDays(4))
        assertEquals(listOf(d0.plusDays(1), d0.plusDays(4)), Reread.passesOf(j, "bio")["Cells"])

        j = Reread.unmark(j, "bio", "Cells", d0.plusDays(4))
        assertEquals(listOf(d0.plusDays(1)), Reread.passesOf(j, "bio")["Cells"])

        j = Reread.unmark(j, "bio", "Cells", d0.plusDays(1))
        assertTrue(Reread.passesOf(j, "bio").isEmpty())
    }

    @Test fun passesBeforeFirstDoneAreIgnored() {
        val e = Exams.Exam(
            id = "bio", title = "Biology", date = "2026-12-20", created = "2026-12-01",
            chapters = listOf(Exams.Chapter("Cells", "2026-12-10")),
        )
        val json = Reread.mark("", "bio", "Cells", LocalDate.of(2026, 12, 3))
        val item = Reread.items(e, json, LocalDate.of(2026, 12, 10)).first()
        assertTrue(item.passes.isEmpty())
        assertEquals(LocalDate.of(2026, 12, 11), item.next)
    }

    @Test fun badJsonAndCapAreHandledSafely() {
        for (bad in listOf("", "{", "null", "[]", "[{\"c\":{}}]")) {
            assertTrue(Reread.passesOf(bad, "bio").isEmpty())
        }
        var j = ""
        for (i in 1..35) j = Reread.mark(j, "e$i", "Ch 1", d0)
        assertEquals(Reread.MAX_EXAMS, org.json.JSONArray(j).length())
        assertTrue(Reread.passesOf(j, "e1").isEmpty())
        assertEquals(listOf(d0), Reread.passesOf(j, "e35")["Ch 1"])
    }

    @Test fun curveDropsThenBouncesAtStops() {
        assertEquals(1f, Reread.curve(0f), 0.01f)
        assertTrue(Reread.curve(0.9f) < Reread.curve(0f))
        assertTrue(Reread.curve(1f) > Reread.curve(0.9f))
        // After 1 day the curve drops faster than after the 3-day re-read.
        assertTrue(Reread.curve(1f + 0.5f) > Reread.curve(0.5f))
    }
}
