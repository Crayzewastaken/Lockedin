package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CalmTest {
    private val box = Calm.PATTERNS.first { it.name == "Box" }
    private val p478 = Calm.PATTERNS.first { it.name == "4-7-8" }
    private val slow = Calm.PATTERNS.first { it.name == "Slow" }
    private val d0 = LocalDate.of(2026, 12, 1)

    @Test fun boxPhases() {
        assertEquals(Calm.Phase.In, Calm.phaseAt(box, 0).phase)
        val mid = Calm.phaseAt(box, 2000)
        assertEquals(Calm.Phase.In, mid.phase); assertEquals(0.5f, mid.progress, 0.001f); assertEquals(2, mid.left)
        assertEquals(Calm.Phase.Hold, Calm.phaseAt(box, 4000).phase)
        assertEquals(Calm.Phase.Out, Calm.phaseAt(box, 8000).phase)
        assertEquals(Calm.Phase.HoldOut, Calm.phaseAt(box, 12000).phase)
        val next = Calm.phaseAt(box, 16500)
        assertEquals(Calm.Phase.In, next.phase); assertEquals(1, next.cycle)
    }

    @Test fun skipsEmptyBeats() {
        assertEquals(Calm.Phase.Hold, Calm.phaseAt(p478, 4000).phase)
        assertEquals(Calm.Phase.Out, Calm.phaseAt(p478, 11000).phase)
        assertEquals(Calm.Phase.In, Calm.phaseAt(p478, 19000).phase)   // 4+7+8 = 19, no last hold
        assertEquals(1, Calm.phaseAt(p478, 19000).cycle)
        assertEquals(Calm.Phase.Out, Calm.phaseAt(slow, 5000).phase)
        assertEquals(Calm.Phase.In, Calm.phaseAt(slow, 10000).phase)
        assertEquals(Calm.Phase.In, Calm.phaseAt(slow, -50).phase)
    }

    @Test fun circleSize() {
        assertEquals(0.5f, Calm.sizeAt(Calm.phaseAt(box, 0)), 0.001f)
        assertEquals(0.75f, Calm.sizeAt(Calm.phaseAt(box, 2000)), 0.001f)
        assertEquals(1f, Calm.sizeAt(Calm.phaseAt(box, 5000)), 0.001f)
        assertEquals(0.75f, Calm.sizeAt(Calm.phaseAt(box, 10000)), 0.001f)
        assertEquals(0.5f, Calm.sizeAt(Calm.phaseAt(box, 13000)), 0.001f)
    }

    @Test fun sessionEndsOnWholeBreaths() {
        assertEquals(64_000L, Calm.sessionMs(box, 1))      // 4 cycles of 16 s
        assertEquals(60_000L, Calm.sessionMs(slow, 1))
        assertEquals(190_000L, Calm.sessionMs(p478, 3))    // 10 cycles of 19 s
    }

    @Test fun oneCheckInEachDay() {
        var j = Calm.put("", "2026-12-01", 2)
        j = Calm.put(j, "2026-12-01", 4)
        j = Calm.put(j, "2026-12-02", 1)
        assertEquals(mapOf("2026-12-01" to 4, "2026-12-02" to 1), Calm.parse(j))
        // Not a level: ignored.
        assertEquals(Calm.parse(j), Calm.parse(Calm.put(j, "2026-12-03", 9)))
        assertEquals(Calm.parse(j), Calm.parse(Calm.put(j, "not a day", 3)))
    }

    @Test fun keepsLast60Days() {
        var j = ""
        for (i in 0 until 70) j = Calm.put(j, d0.plusDays(i.toLong()).toString(), 3)
        val m = Calm.parse(j)
        assertEquals(60, m.size)
        assertNull(m[d0.toString()])
        assertEquals(3, m[d0.plusDays(69).toString()])
        assertEquals(d0.plusDays(10).toString(), m.keys.first())
    }

    @Test fun badJsonIsEmpty() {
        assertTrue(Calm.parse("").isEmpty())
        assertTrue(Calm.parse("{oops").isEmpty())
        assertTrue(Calm.parse("[1,2]").isEmpty())
        assertEquals(mapOf("2026-12-01" to 2), Calm.parse("""{"2026-12-01":2,"2026-12-02":7,"x":3}"""))
        assertEquals("""{"2026-12-05":5}""", Calm.put("{oops", "2026-12-05", 5))
    }

    @Test fun lastDays() {
        val j = Calm.put(Calm.put("", "2026-12-14", 5), "2026-12-12", 2)
        val l = Calm.last(j, LocalDate.of(2026, 12, 14), 4)
        assertEquals(listOf(null, 2, null, 5), l)
        assertEquals(14, Calm.last("", d0).size)
    }

    private fun exam(days: Long) = Exams.Exam("x", "Maths", d0.plusDays(days).toString(), emptyList(), d0.toString())

    @Test fun dueNearAnExam() {
        assertTrue(Calm.due(d0, listOf(exam(14)), false))
        assertTrue(Calm.due(d0, listOf(exam(0)), false))
        assertFalse(Calm.due(d0, listOf(exam(15)), false))
        assertFalse(Calm.due(d0, listOf(exam(-1)), false))
        assertFalse(Calm.due(d0, emptyList(), false))
        assertFalse(Calm.due(d0, listOf(exam(3)), true))
        assertTrue(Calm.due(d0, listOf(exam(40), exam(5)), false))
    }
}
