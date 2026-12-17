package com.lockedin.morning.learn

import com.lockedin.morning.learn.Exams.Chapter
import com.lockedin.morning.learn.Exams.Exam
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ExamsTest {
    private val d0 = LocalDate.of(2026, 12, 1)
    private fun exam(days: Long, n: Int, done: Map<Int, String> = emptyMap()) =
        Exam("x", "Biology", d0.plusDays(days).toString(), (1..n).map { Chapter("Chapter $it", done[it] ?: "") }, d0.toString())

    @Test fun chaptersFromText() {
        assertEquals(listOf("Chapter 1", "Chapter 2", "Chapter 3"), Exams.chapters(" 3 "))
        assertEquals(emptyList<String>(), Exams.chapters("0"))
        assertEquals(emptyList<String>(), Exams.chapters("500"))
        assertEquals(listOf("Cells", "Plants"), Exams.chapters("- Cells\n\n• Plants\nCells\n"))
    }

    @Test fun dividesTheWork() {
        val e = exam(12, 20)                          // 10 days to learn, 2 to review
        assertEquals(10, e.learnDays(d0))
        assertEquals(listOf("Chapter 1", "Chapter 2"), e.todo(d0).map { it.name })
        // One of two is done today: one is left. Both are done: nothing is left.
        assertEquals(1, exam(12, 20, mapOf(1 to d0.toString())).todo(d0).size)
        assertEquals(0, exam(12, 20, mapOf(1 to d0.toString(), 2 to d0.toString())).todo(d0).size)
        // Missed days make the next ones fuller.
        assertEquals(4, e.todo(d0.plusDays(5)).size)
        // In the review days, all that is open is for today.
        assertEquals(20, e.todo(d0.plusDays(11)).size)
        assertEquals(20, e.todo(d0.plusDays(12)).size)
        assertEquals(0, e.todo(d0.plusDays(13)).size)
    }

    /** If you do what it says each day, you finish before the review days. */
    @Test fun alwaysFinishes() {
        for (days in 0L..40L) for (n in listOf(1, 2, 7, 13, 30, 100)) {
            var e = exam(days, n)
            var day = d0
            while (!e.past(day)) {
                val t = e.todo(day).map { it.name }
                e = e.copy(chapters = e.chapters.map { if (it.name in t) it.copy(done = day.toString()) else it })
                assertTrue(e.todo(day).isEmpty())
                if (!day.isBefore(d0.plusDays(e.learnDays(d0) - 1L))) assertTrue("$days days, $n chapters, $day", e.open.isEmpty())
                day = day.plusDays(1)
            }
        }
    }

    @Test fun words() {
        val e = exam(12, 20)
        assertEquals("About 2 chapters a day, until 10 Dec. After that, you review.", Exams.summary(e, d0))
        assertEquals("Today: Chapter 1, Chapter 2", e.say(d0))
        assertEquals("Today: Chapter 1, Chapter 2 and 18 more", e.say(d0.plusDays(12)))
        assertEquals("🎓 Biology: Chapter 1", e.label())
        assertEquals("🎓 Biology is in 7 days", Exams.notice(d0.plusDays(5), listOf(e))!!.first)
        assertEquals("🎓 Biology is tomorrow", Exams.notice(d0.plusDays(11), listOf(e))!!.first)
        assertNull(Exams.notice(d0, listOf(e)))
        assertNull(Exams.notice(d0.plusDays(13), listOf(e)))
    }

    @Test fun reviewDays() {
        assertEquals(d0.plusDays(10), exam(12, 3).reviewFrom)
        assertEquals(d0.plusDays(4), exam(5, 3).reviewFrom)
        assertEquals(d0.plusDays(0), exam(1, 3).reviewFrom)
    }

    @Test fun store() {
        val l = listOf(exam(12, 3, mapOf(2 to "2026-12-01")).copy(notes = setOf("study-1", "study-2")))
        assertEquals(l, Exams.read(Exams.write(l)))
        assertEquals(emptyList<Exam>(), Exams.read("broken"))
    }

    @Test fun pageText() {
        assertEquals("Photosynthesis is the process.\nPlants use light.",
            Photo.join(listOf(listOf("Photosyn-", "thesis is the", "process."), listOf("42"), listOf("Plants use light."))))
        assertEquals("Anglo-Saxon", Photo.join(listOf(listOf("Anglo-", "Saxon"))).replace(" ", ""))
    }

    @Test fun longPageUsesAllOfTheText() {
        val text = (1..40).joinToString(" ") { "The animal number$it lives near the river today." }
        val c = Recall.builtIn(text)
        assertEquals(Recall.MAX_CARDS, c.size)
        assertTrue(c.last().back.filter(Char::isDigit).toInt() > 30)
    }
}
