package com.lockedin.morning.learn

import com.lockedin.morning.learn.Exams.Chapter
import com.lockedin.morning.learn.Exams.Exam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class WeekTest {
    private val d0 = LocalDate.of(2026, 12, 14) // a Monday
    private fun exam(id: String, title: String, inDays: Long, n: Int) =
        Exam(id, title, d0.plusDays(inDays).toString(), (1..n).map { Chapter("Chapter $it") }, d0.minusDays(5).toString())
    private val near = exam("a", "Biology", 3, 8)
    private val far = exam("b", "History", 20, 8)
    private val classes = listOf(Timetable.Lesson("1", "Maths", 0b0011111, 9 * 60, 15 * 60 + 30), Timetable.Lesson("2", "Art", 0b0000001, 17 * 60, 18 * 60))
    private fun plan(exams: List<Exam> = listOf(near, far)) = Week.days(d0, classes, exams, from = 8 * 60, to = 21 * 60, most = 240)

    @Test fun sevenDays() {
        val d = plan()
        assertEquals(7, d.size)
        assertEquals((0L..6L).map { d0.plusDays(it) }, d.map { it.date })
        assertTrue(d.sumOf { it.blocks.size } > 0)
    }

    @Test fun nothingAfterTheExam() {
        for (day in plan()) for (b in day.blocks) if (b.key == near.key) assertTrue("${day.date}", day.date.isBefore(near.day))
        assertTrue(plan().any { d -> d.blocks.any { it.key == near.key } })
    }

    @Test fun noOverlapWithClasses() {
        for (day in plan()) for (b in day.blocks) for (c in day.classes) assertFalse("${day.date} ${b.title}", b.start < c.end && c.start < b.end)
        // Monday has classes, so study stays out of them.
        assertTrue(plan()[0].classes.isNotEmpty())
    }

    @Test fun urgentGetsMore() {
        val d = plan()
        // On each day before the near exam, the near exam gets at least as many blocks as the far one.
        for (day in d.filter { it.date.isBefore(near.day) }) {
            val a = day.blocks.count { it.key == near.key }; val b = day.blocks.count { it.key == far.key }
            assertTrue("${day.date}: $a vs $b", a >= b)
        }
        assertTrue(d[0].blocks.count { it.key == near.key } > 0)
        assertEquals(0, Week.days(d0, classes, listOf(far.copy(date = d0.minusDays(1).toString())), 8 * 60, 21 * 60, 240).sumOf { it.blocks.size })
    }

    @Test fun noExamsNoBlocks() = assertEquals(0, plan(emptyList()).sumOf { it.blocks.size })

    @Test fun todayStartsAtNow() {
        val d = Week.days(d0, emptyList(), listOf(near), 8 * 60, 21 * 60, 240, nowMin = 12 * 60 + 1)
        assertTrue(d[0].blocks.all { it.start >= 12 * 60 + 5 })
    }

    private val z = ZoneId.of("UTC")
    private val now = Instant.parse("2026-12-14T08:00:00Z")

    @Test fun icsFormat() {
        val days = plan()
        val text = Week.ics(days, z, now)
        val n = days.sumOf { it.blocks.size }
        assertTrue(text.startsWith("BEGIN:VCALENDAR\r\nVERSION:2.0\r\nPRODID:"))
        assertTrue(text.endsWith("END:VCALENDAR\r\n"))
        assertFalse(text.replace("\r\n", "").contains("\n"))
        assertEquals(n, Regex("BEGIN:VEVENT").findAll(text).count())
        assertEquals(n, Regex("END:VEVENT").findAll(text).count())
        assertEquals(n, Regex("UID:").findAll(text).count())
        assertTrue(text.contains("DTSTAMP:20261214T080000Z"))
        val b = days.first { it.blocks.isNotEmpty() }.let { it.date to it.blocks.first() }
        val h = b.second.start / 60; val m = b.second.start % 60
        assertTrue(text.contains("DTSTART:%s%02d%02d00Z".format(b.first.toString().replace("-", "") + "T", h, m)))
    }

    @Test fun icsUsesTheZone() {
        val s = Week.Slot(9 * 60, 10 * 60, "Math", "exam:x")
        val text = Week.ics(listOf(Week.Day(LocalDate.of(2026, 7, 1), emptyList(), listOf(s))), ZoneId.of("Europe/Berlin"), now)
        assertTrue(text, text.contains("DTSTART:20260701T070000Z"))
        assertTrue(text.contains("DTEND:20260701T080000Z"))
    }

    @Test fun icsEscapes() {
        assertEquals("a\\,b\\;c\\\\d\\ne\\nf", Week.escape("a,b;c\\d\ne\r\nf"))
        val s = Week.Slot(600, 660, "Bio, part 1; cells\nok", "exam:x")
        val text = Week.ics(listOf(Week.Day(d0, emptyList(), listOf(s))), z, now)
        assertTrue(text, text.contains("SUMMARY:Study: Bio\\, part 1\\; cells\\nok\r\n"))
    }

    @Test fun longLinesFold() {
        val s = Week.Slot(600, 660, "x".repeat(200), "exam:x")
        val text = Week.ics(listOf(Week.Day(d0, emptyList(), listOf(s))), z, now)
        assertTrue(text.split("\r\n").all { it.toByteArray().size <= 75 })
    }
}
