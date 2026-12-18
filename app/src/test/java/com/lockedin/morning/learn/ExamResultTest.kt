package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Test

class ExamResultTest {
    @Test fun moodAndLessonRoundTrip() {
        val e = Exams.Exam("a", "Biology", "2026-12-18", listOf(Exams.Chapter("Cells", "2026-12-12")), "2026-12-01", setOf("v1"), mood = 2, lesson = "Start \"early\"")
        val back = Exams.read(Exams.write(listOf(e))).single()
        assertEquals(e, back)
    }

    @Test fun oldJsonHasNoMood() {
        val old = "[{\"id\":\"a\",\"title\":\"B\",\"date\":\"2026-12-18\",\"created\":\"\",\"chapters\":[]}]"
        val e = Exams.read(old).single()
        assertEquals(0, e.mood); assertEquals("", e.lesson)
    }
}
