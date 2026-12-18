package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.ReviewMark
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Study
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class HomeworkTest {
    private val day = LocalDate.of(2026, 12, 21)
    private fun task(due: String, min: Int = 60, did: Int = 0, done: String = "") = Homework.Task("a", "Page 12", "Maths", due, min, did, done)

    @Test fun `work is divided over the days before the deadline`() {
        assertEquals(20, task("2026-12-24").today(day))
        assertEquals(60, task("2026-12-22").today(day))
        assertEquals("on the last day all of it", 60, task("2026-12-21").today(day))
        assertEquals("late: all of it", 60, task("2026-12-19").today(day))
        assertEquals("not less than 15 minutes", 15, task("2027-01-10").today(day))
        assertEquals("but not more than the work", 10, task("2027-01-10", 10).today(day))
        assertEquals(0, task("2026-12-24", done = "2026-12-20").today(day))
    }

    @Test fun `minutes of today count once`() {
        // 60 minutes in 3 days = 20 today. 10 of them are done.
        assertEquals(10, task("2026-12-24", did = 10).today(day, 10))
        assertEquals(0, task("2026-12-24", did = 20).today(day, 20))
        assertEquals(0, task("2026-12-24", did = 60).today(day))
    }

    @Test fun `the list survives a round trip`() {
        val l = listOf(task("2026-12-24", did = 5).copy(paid = true, title = "Say \"hi\""))
        assertEquals(l, Homework.read(Homework.write(l)))
        assertTrue(Homework.read("").isEmpty())
    }

    @Test fun `the notice is for tomorrow, today and late`() {
        assertNull(Homework.notice(day, listOf(task("2026-12-23"), task("2026-12-22", done = "2026-12-20"))))
        val n = Homework.notice(day, listOf(task("2026-12-22"), task("2026-12-20")))!!
        assertEquals("📝 Page 12: due yesterday", n.first)
        assertTrue(n.second.endsWith("And 1 more."))
    }

    @Test fun `homework counts for its subject`() {
        assertEquals("✏️ Maths", Subjects.of(task("2026-12-24").label()))
        assertEquals("📝 Homework", Subjects.of(task("2026-12-24").copy(subject = "").label()))
        assertEquals("✏️ Maths", Subjects.of("✏️ Maths"))
    }

    @Test fun `homework is in the needs of the day`() {
        val t = task("2026-12-24")
        val n = Timetable.needs(day, emptyList(), emptyList(), emptyMap(), emptyMap(), emptyMap(), emptyMap(), listOf(t))
        assertEquals(listOf("task:a"), n.map { it.key })
        assertEquals(20, n[0].min)
        assertTrue(Timetable.needs(day, emptyList(), emptyList(), emptyMap(), emptyMap(), mapOf(t.label() to 20), emptyMap(), listOf(t.copy(did = 20))).isEmpty())
    }

    private val hard = Timetable.Need("task:a", "Maths", 60, "")
    private val easy = Timetable.Need("x", "Art", 30, "")

    @Test fun `hard work goes to the best hour`() {
        val p = Timetable.fitPeak(listOf(easy, hard), 15 * 60, 21 * 60, emptyList(), 180, 18)
        val b = p.blocks.first { it.need.key == "task:a" && it.start == 18 * 60 }
        assertEquals(45, b.min)
        assertEquals(90, p.blocks.sumOf { it.min } + p.left)
        p.blocks.zipWithNext().forEach { (a, c) -> assertTrue(a.end <= c.start) }
    }

    @Test fun `a full best hour changes nothing`() {
        val busy = listOf(18 * 60 to 19 * 60)
        assertEquals(Timetable.fit(listOf(easy, hard), 900, 1260, busy, 180), Timetable.fitPeak(listOf(easy, hard), 900, 1260, busy, 180, 18))
        assertEquals("the hour is over", Timetable.fit(listOf(hard), 1200, 1300, emptyList(), 180), Timetable.fitPeak(listOf(hard), 1200, 1300, emptyList(), 180, 18))
        assertEquals(Timetable.fit(listOf(easy), 900, 1260, emptyList(), 180), Timetable.fitPeak(listOf(easy), 900, 1260, emptyList(), 180, 18))
    }

    private val utc = ZoneId.of("UTC")
    private fun at(h: Int, m: Int = 0) = day.atTime(h, m).atZone(utc).toInstant().toEpochMilli()

    @Test fun `a session over a full hour counts in both`() {
        val l = Hours.of(listOf(StudySession(day = "2026-12-21", t = at(10, 20), subject = "x", kind = Study.SILENT, sec = 3600, stops = 6, reached = true)), emptyList(), utc)
        assertEquals(40, l[9].min); assertEquals(20, l[10].min)
        assertEquals(4f, l[9].stops, 0.01f)
        assertNull("20 minutes are not enough", l[10].score)
        assertTrue(l[9].score!! in 0.3f..0.5f)
    }

    @Test fun `the best hour needs three hours and a difference`() {
        fun marks(h: Int, right: Int) = List(20) { ReviewMark(at(h), if (it < right) Fsrs.GOOD else Fsrs.AGAIN) }
        assertNull(Hours.best(Hours.of(emptyList(), marks(8, 19) + marks(20, 10), utc)))
        assertNull(Hours.best(Hours.of(emptyList(), marks(8, 15) + marks(12, 15) + marks(20, 15), utc)))
        val l = Hours.of(emptyList(), marks(8, 19) + marks(12, 15) + marks(20, 10), utc)
        assertEquals(8, Hours.best(l))
        assertEquals("You remember 95% of your cards at 480, and 50% at 1200.", Hours.say(l) { "$it" })
    }

    private fun card(back: String, kind: String = CardKind.FLASH) = Card(videoId = "v", kind = kind, front = "What is it?", back = back)

    @Test fun `explain back finds the points without AI`() {
        val said = Explain.words("The mitochondria makes the energy that a cell needs, and cells are dividing in 2 steps")
        assertTrue(Explain.covers(said, card("Mitochondria: they make energy for cells")))
        assertTrue("another form of the word", Explain.covers(said, card("To divide")))
        assertFalse(Explain.covers(said, card("The ribosome builds proteins")))
        assertFalse("a number must be the same", Explain.covers(said, card("23")))
        assertTrue(Explain.covers(Explain.words("there are 23 pairs"), card("23")))
    }
}
