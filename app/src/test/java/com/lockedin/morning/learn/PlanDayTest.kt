package com.lockedin.morning.learn

import com.lockedin.morning.core.Listen
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.data.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

class PlanDayTest {
    private fun need(n: String, min: Int) = Timetable.Need(n, n, min, "")
    private fun line(p: Timetable.Plan) = p.blocks.map { "${it.need.name} ${it.start}+${it.min}" }

    @Test fun freeTime() {
        assertEquals(listOf(960 to 1260), Timetable.free(960, 1260, emptyList()))
        assertEquals(listOf(960 to 1010, 1090 to 1260), Timetable.free(960, 1260, listOf(1020 to 1080)))
        assertEquals(listOf(1030 to 1260), Timetable.free(960, 1260, listOf(900 to 1020, 965 to 980)))
        assertTrue(Timetable.free(960, 1260, listOf(0 to 1440)).isEmpty())
    }

    @Test fun blocksWithRest() {
        val p = Timetable.fit(listOf(need("a", 90), need("b", 30)), 960, 1260, emptyList(), 300)
        assertEquals(listOf("a 960+45", "a 1015+45", "b 1070+30"), line(p)); assertEquals(0, p.left)
        // 50 minutes are not 45 and a useless 5.
        assertEquals(listOf("a 960+30", "a 1000+20"), line(Timetable.fit(listOf(need("a", 50)), 960, 1260, emptyList(), 300)))
        // The most a day, and no time left.
        val q = Timetable.fit(listOf(need("a", 60), need("b", 60)), 960, 1260, emptyList(), 60)
        assertEquals(60, q.blocks.sumOf { it.min }); assertEquals(60, q.left)
        assertEquals(30, Timetable.fit(listOf(need("a", 30)), 1260, 1260, emptyList(), 300).left)
    }

    @Test fun neverOverlaps() {
        val r = Random(5)
        repeat(500) {
            val busy = List(r.nextInt(5)) { val a = r.nextInt(900, 1200); a to a + r.nextInt(10, 120) }
            val needs = List(r.nextInt(6)) { need("n$it", r.nextInt(5, 100)) }
            val p = Timetable.fit(needs, 900, 1300, busy, r.nextInt(0, 240))
            p.blocks.zipWithNext().forEach { (a, b) -> assertTrue(b.start >= a.end + 10) }
            for (b in p.blocks) { assertTrue(b.min >= 5 && b.start >= 900 && b.end <= 1300); assertTrue(busy.none { it.first < b.end && it.second > b.start }) }
        }
    }

    @Test fun needsOfADay() {
        val thu = LocalDate.of(2026, 12, 17)
        val maths = Timetable.Lesson("1", "Maths", 0b0001000, 540, 600); val art = Timetable.Lesson("2", "Art", 0b0000001, 540, 600); val bio = Timetable.Lesson("3", "biology", 0b0001000, 600, 660)
        val exam = Exams.Exam("x", "Biology", "2026-12-19", listOf(Exams.Chapter("Cells")), "2026-12-01")
        val keys = mapOf("📖 Bible" to "📖 Bible", "✏️ Maths" to "✏️ Maths")
        val n = Timetable.needs(thu, listOf(maths, art, bio), listOf(exam), mapOf("📖 Bible" to 120), mapOf("📖 Bible" to 40), mapOf("📖 Bible" to 10), keys)
        // Biology comes from the exam, not twice. The Bible: 90 left over 4 days = 25 today, and 10 are done.
        assertEquals(listOf("🎓 Biology" to 60, "📖 Bible" to 15, "✏️ Maths" to 15), n.map { it.name to it.min })
        assertEquals("exam:x", n[0].key); assertTrue(n[0].why, n[0].why.contains("Cells"))
        val done = Timetable.needs(thu, listOf(maths), emptyList(), mapOf("📖 Bible" to 60), mapOf("📖 Bible" to 60), emptyMap(), keys)
        assertEquals(listOf("✏️ Maths"), done.map { it.name })
        assertEquals(listOf(maths), Timetable.read(Timetable.write(listOf(maths))))
    }

    @Test fun year() {
        fun d(day: String, xp: Int, rev: Int = 10, focus: Int = 0) = DayStat(day, xp = xp, reviews = rev, focusMin = focus)
        val s = Year.sum(2026, listOf(d("2025-12-31", 999), d("2026-01-01", 50), d("2026-01-02", 100, focus = 130), d("2026-01-03", 0, 0).copy(frozen = true), d("2026-01-04", 20), d("2026-03-01", 10, 3)),
            listOf(StudySession(day = "2026-01-02", t = 0, subject = "📖 John 3", kind = "timer", sec = 7200, stops = 0, reached = true)))
        assertEquals(365, s.days.size); assertEquals(4, s.active); assertEquals(3, s.streak)
        assertEquals("2 h", s.facts[0].value); assertEquals("📖 Bible" to 120, s.subject)
        assertEquals(1f, s.days[1]); assertEquals(0f, s.days[2])
        assertTrue(Year.sum(2024, emptyList(), emptyList()).let { it.days.size == 366 && it.facts.isEmpty() && it.active == 0 })
        assertEquals(2026, Year.season(LocalDate.of(2027, 1, 3))); assertEquals(2026, Year.season(LocalDate.of(2026, 12, 17))); assertNull(Year.season(LocalDate.of(2026, 6, 1)))
    }

    @Test fun voice() {
        assertEquals("blank is the green pigment", Listen.speakable("_____ is the green pigment"))
        assertEquals("Cells and tissue", Listen.speakable("🎓 **Cells** & tissue"))
        assertEquals("don’t 3:16 é ß 日本", Listen.speakable("don’t 3:16 é ß 日本"))
        val q = Card(videoId = "v", kind = CardKind.MCQ, front = "f", back = "", options = "a\nb", answer = 1)
        assertEquals("b", Listen.answer(q)); assertEquals(5000L, Listen.thinkMs(q, 5))
        assertEquals(5900L, Listen.thinkMs(q.copy(videoId = "text-1", back = "two words"), 5))
    }
}
