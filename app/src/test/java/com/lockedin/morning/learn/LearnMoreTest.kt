package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Noise
import com.lockedin.morning.guard.Study
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.random.Random

class LearnMoreTest {
    private fun flash(id: Long, f: String, b: String, v: String = "a") = Card(id = id, videoId = v, kind = CardKind.FLASH, front = f, back = b)

    // ---- practice test

    @Test fun testQuestions() {
        val pool = (1L..8L).map { flash(it, "Q$it", "Answer $it") } +
            Card(id = 9, videoId = "b", kind = CardKind.MCQ, front = "M", back = "two", options = "one\ntwo\nall of the above", answer = 1)
        val q = Practice.build(pool, mapOf("a" to "Cells"), 50, Random(1))
        assertEquals(9, q.size)
        for (x in q) {
            assertEquals(if (x.card.kind == CardKind.MCQ) "two" else x.card.back, x.options[x.answer])
            assertEquals(x.options.size, x.options.distinct().size)
        }
        assertEquals(listOf("one", "two", "all of the above"), q.first { it.card.id == 9L }.options)
        assertEquals(3, Practice.build(pool, emptyMap(), 3).size)
        assertEquals(setOf("Cells", "Other cards"), q.map { it.set }.toSet())
    }

    @Test fun noFalseWrongAnswers() {
        // The same answer, and another card with the same question, cannot be wrong answers.
        val pool = listOf(flash(1, "Capital of France", "Paris"), flash(2, "Largest city of France", "paris."), flash(3, "capital of France ", "The city on the Seine"), flash(4, "Capital of Spain", "Madrid"))
        val q = Practice.build(pool, emptyMap(), 9, Random(2)).first { it.card.id == 1L }
        assertEquals(setOf("Paris", "Madrid"), q.options.toSet())
        assertTrue(Practice.build(listOf(pool[0]), emptyMap(), 9).isEmpty())
    }

    @Test fun weakSetsFirst() {
        val q = Practice.build((1L..4L).map { flash(it, "Q$it", "A$it", if (it < 3) "x" else "y") }, mapOf("x" to "X", "y" to "Y"), 9, Random(3))
        val picks = q.map { if (it.set == "Y") it.answer else -1 }
        assertEquals(listOf(Triple("X", 0, 2), Triple("Y", 2, 2)), Practice.sets(q, picks))
        val l = listOf(Practice.Score("e", 5L, 3, 4))
        assertEquals(l, Practice.read(Practice.write(l))); assertEquals(75, l[0].percent)
        assertEquals(emptyList<Any>(), Practice.read("x"))
    }

    // ---- by heart

    @Test fun partsAndSteps() {
        assertEquals(1, Texts.parts("I can do all things through Christ, who strengthens me.").size)
        for ((name, v) in Texts.VERSES) {
            val p = Texts.parts(v)
            assertEquals(name, Texts.words(v), Texts.words(p.joinToString(" ")))
            assertTrue(name, p.all { Texts.words(it).size in 1..30 })
        }
        val long = (1..100).joinToString(" ") { "w$it" }
        assertEquals(listOf(30, 30, 30, 10), Texts.parts(long).map { Texts.words(it).size })
        assertEquals(5, Texts.steps(1).size); assertTrue(Texts.steps(1).all { it.part == -1 })
        assertEquals(Texts.Step(Texts.Show.NONE, -1), Texts.steps(3).last()); assertEquals(14, Texts.steps(3).size)
    }

    @Test fun gapsGrow() {
        val w = Texts.words(Texts.VERSES[1].second)
        val some = Texts.hidden(w, Texts.Show.SOME); val most = Texts.hidden(w, Texts.Show.MOST)
        assertEquals(0, Texts.hidden(w, Texts.Show.READ).count { it })
        assertTrue(some.count { it } in 1 until most.count { it })
        assertTrue(w.indices.all { !some[it] || most[it] })
        assertTrue(Texts.hidden(w, Texts.Show.LETTERS).all { it })
    }

    @Test fun checkWords() {
        val t = "I can do all things through Christ, who strengthens me."
        assertEquals(100, Texts.percent(Texts.check(t, "i can do all things through christ who strengthens me")))
        assertEquals(listOf(4), Texts.check(t, "I can do all through Christ who strengthens me").withIndex().filter { !it.value }.map { it.index })
        assertEquals(100, Texts.percent(Texts.check("don’t be afraid", "Don't be afraid")))
        assertEquals(0, Texts.percent(Texts.check(t, "nothing here")))
        assertTrue(Texts.percent(Texts.check("a b c d", "d c b a")) < 50) // the order counts
        assertEquals(100, Texts.percent(Texts.check("one — two", "one two")))
        val l = listOf(Texts.Text("1", "T", "a \"b\"\nc", 2, "2026-12-17"))
        assertEquals(l, Texts.read(Texts.write(l)))
    }

    // ---- subjects

    private fun s(day: String, subject: String, min: Int) = StudySession(day = day, t = 0, subject = subject, kind = "timer", sec = min * 60, stops = 0, reached = true)

    @Test fun subjectWeek() {
        assertEquals("📖 Bible", Subjects.of("📖 John 3")); assertEquals("🎓 Biology", Subjects.of("🎓 Biology: Cells"))
        assertEquals("📘 War, page by page", Subjects.of("📘 War, page by page, pages 3–4")); assertEquals("📘 Maths", Subjects.of("📘 Maths, page 4")); assertEquals("✏️ Art", Subjects.of("✏️ Art"))
        val thu = LocalDate.of(2026, 12, 17)
        val mon = Subjects.monday(thu); assertEquals(LocalDate.of(2026, 12, 14), mon)
        val w = Subjects.week(listOf(s("2026-12-14", "📖 John 3", 20), s("2026-12-17", "📖 Bible", 10), s("2026-12-13", "📖 Bible", 99), s("2026-12-15", "✏️ Art", 50)), mon)
        assertEquals(mapOf("📖 Bible" to 30, "✏️ Art" to 50), w)
        val r = Subjects.rows(w, mapOf("📖 Bible" to 30, "✏️ Maths" to 100, "gone" to 0))
        assertEquals(listOf("✏️ Maths", "📖 Bible", "✏️ Art"), r.map { it.name })
        assertEquals("About 25 min a day until Sunday", Subjects.say(r[0], thu)); assertEquals("Done for this week", Subjects.say(r[1], thu)); assertNull(Subjects.say(r[2], thu))
        assertEquals("100 min left, today is the last day", Subjects.say(r[0], LocalDate.of(2026, 12, 20)))
    }

    // ---- breaks and sounds

    @Test fun breaks() {
        assertEquals(0, Study.breaksIn(60, 0)); assertEquals(0, Study.breaksIn(25, 25)); assertEquals(1, Study.breaksIn(45, 25))
        assertEquals(1, Study.breaksIn(50, 25)); assertEquals(0, Study.breaksIn(26, 25)); assertEquals(3, Study.breaksIn(90, 25)); assertEquals(5, Study.breaksIn(90, 15))
        assertEquals(5, Study.breakMin(25)); assertEquals(10, Study.breakMin(50))
    }

    @Test fun noise() {
        for ((k, _, _) in Noise.ALL) {
            val p = Noise.make(k)
            assertEquals(k, 12 * Noise.RATE, p.size)
            val rms = sqrt(p.sumOf { (it / 32768.0) * (it / 32768.0) } / p.size)
            assertTrue("$k loud $rms", rms in 0.05..0.2)
            assertTrue("$k clips", p.maxOf { abs(it.toInt()) } < 32000)
            assertTrue("$k offset", abs(p.average()) < 400)
            // The step from the end to the start is not larger than the steps inside.
            val inside = (1 until p.size).maxOf { abs(p[it] - p[it - 1]) }
            assertTrue("$k seam", abs(p[0] - p.last()) <= inside)
            assertFalse(p.take(1000).all { it.toInt() == 0 })
        }
    }
}
