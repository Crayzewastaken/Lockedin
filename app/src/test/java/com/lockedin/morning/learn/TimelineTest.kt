package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TimelineTest {
    private val today = LocalDate.of(2026, 12, 19)

    @Test fun buildFiltersPastExamsAndFlagsCloseOnes() {
        val exams = listOf(
            Exams.Exam("old", "History", "2026-12-10", listOf(Exams.Chapter("Ch 1", "2026-12-01")), "2026-12-01"),
            Exams.Exam("bio", "Biology", "2026-12-25", listOf(Exams.Chapter("Cells", "2026-12-15"), Exams.Chapter("DNA")), "2026-12-10"),
            Exams.Exam("chem", "Chemistry", "2026-12-27", listOf(Exams.Chapter("Atoms")), "2026-12-12"),
            Exams.Exam("math", "Maths", "2027-01-10", listOf(Exams.Chapter("Algebra")), "2026-12-15"),
        )
        val s = Timeline.build(exams, emptyList(), today, 150, "Zack")
        assertEquals("Zack’s study timeline", s.heading)
        assertEquals(listOf("bio", "chem", "math"), s.bars.map { it.id })
        assertEquals(setOf("bio", "chem"), s.closeExamIds)
        assertEquals(1, s.chaptersDone)
        assertEquals(4, s.chaptersTotal)
        assertEquals(150, s.weekStudyMin)
        assertTrue(s.todayAt in 0f..1f)
    }

    @Test fun buildHandlesEmptyExamListSafely() {
        val s = Timeline.build(emptyList(), emptyList(), today, -5, "  ")
        assertEquals("Study timeline", s.heading)
        assertTrue(s.bars.isEmpty())
        assertEquals(0, s.weekStudyMin)
        assertEquals(0.5f, s.todayAt, 0f)
    }

    @Test fun shortDurationFormatsCleanly() {
        assertEquals("0m", Timeline.shortDuration(0))
        assertEquals("45m", Timeline.shortDuration(45))
        assertEquals("2h", Timeline.shortDuration(120))
        assertEquals("1h 30m", Timeline.shortDuration(90))
    }

    @Test fun plainTextRespectsShowDetailsAndIncludesWeek() {
        val exams = listOf(
            Exams.Exam("bio", "Biology", "2026-12-31", listOf(Exams.Chapter("Cells", "2026-12-15"), Exams.Chapter("DNA")), "2026-12-10"),
        )
        val week = listOf(
            Week.Day(today, emptyList(), listOf(Week.Slot(960, 1020, "Biology: DNA", "exam:bio"))),
            Week.Day(today.plusDays(1), emptyList(), emptyList()),
        )
        val s = Timeline.build(exams, week, today, 90, "Zack")

        val full = Timeline.plainText(s, showDetails = true)
        assertTrue(full.contains("Zack’s study timeline"))
        assertTrue(full.contains("Biology — in 12 days (31 Dec) · 1/2 chapters"))
        assertTrue(full.contains("This week: Sat 1h"))
        assertTrue(full.contains("1 of 2 chapters done · 1h 30m studied in 7 days"))

        val datesOnly = Timeline.plainText(s, showDetails = false)
        assertTrue(datesOnly.contains("Biology — in 12 days (31 Dec)"))
        assertFalse(datesOnly.contains("1/2 chapters"))
        assertFalse(datesOnly.contains("studied in 7 days"))
    }
}
