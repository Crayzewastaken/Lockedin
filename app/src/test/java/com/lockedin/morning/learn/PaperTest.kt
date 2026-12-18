package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperTest {
    @Test fun paceIsMinutesPerMark() {
        assertEquals(1.0, Paper.pace(60, 60, 0), 1e-9)
        assertEquals(0.5, Paper.pace(60, 100, 10), 1e-9)
        assertEquals(0.0, Paper.pace(60, 0, 0), 1e-9)
    }

    @Test fun expectedWithoutReading() {
        assertEquals(0.0, Paper.expected(0, 60, 60, 0), 1e-9)
        assertEquals(30.0, Paper.expected(1800, 60, 60, 0), 1e-9)
        assertEquals(60.0, Paper.expected(3600, 60, 60, 0), 1e-9)
    }

    @Test fun expectedIsZeroInReadingTimeAndStopsAtTheEnd() {
        assertEquals(0.0, Paper.expected(300, 60, 55, 10), 1e-9)
        assertEquals(0.0, Paper.expected(600, 60, 55, 10), 1e-9)
        assertEquals(27.5, Paper.expected(600 + 1500, 60, 55, 10), 1e-9)
        assertEquals(55.0, Paper.expected(3600, 60, 55, 10), 1e-9)
        assertEquals(55.0, Paper.expected(9999, 60, 55, 10), 1e-9)
    }

    @Test fun checkpoints() {
        val c = Paper.checkpoints(60, 60, 0)
        assertEquals(listOf(25, 50, 75), c.map { it.percent })
        assertEquals(listOf(15, 30, 45), c.map { it.marks })
        assertEquals(listOf(900, 1800, 2700), c.map { it.atSec })
        val r = Paper.checkpoints(70, 40, 10)
        assertEquals(listOf(10 * 60 + 900, 10 * 60 + 1800, 10 * 60 + 2700), r.map { it.atSec })
        assertEquals(listOf(10, 20, 30), r.map { it.marks })
    }

    @Test fun validity() {
        assertTrue(Paper.valid(60, 60, 0))
        assertFalse(Paper.valid(20, 60, 0))
        assertFalse(Paper.valid(60, 0, 0))
        assertFalse(Paper.valid(60, 301, 0))
        assertFalse(Paper.valid(60, 60, 21))
    }

    @Test fun clockAndPercent() {
        assertEquals("5:09", Paper.clock(309))
        assertEquals("1:05:09", Paper.clock(3909))
        assertEquals("0:00", Paper.clock(-4))
        assertEquals(72, Paper.percent(43, 60))
        assertEquals(0, Paper.percent(3, 0))
    }

    @Test fun historyAddsNewestLast() {
        var j = ""
        j = Paper.add(j, "a", Paper.Attempt("2026-01-01", 60, 40, 60))
        j = Paper.add(j, "a", Paper.Attempt("2026-01-08", 58, 45, 60))
        j = Paper.add(j, "b", Paper.Attempt("2026-01-09", 30, 10, 20))
        val a = Paper.parse(j, "a")
        assertEquals(listOf("2026-01-01", "2026-01-08"), a.map { it.date })
        assertEquals(75, a.last().percent)
        assertEquals(1, Paper.parse(j, "b").size)
        assertTrue(Paper.parse(j, "c").isEmpty())
    }

    @Test fun historyKeepsLastAttemptsAndClampsScore() {
        var j = ""
        repeat(Paper.MAX_ATTEMPTS + 5) { j = Paper.add(j, "a", Paper.Attempt("d$it", 60, 1, 10)) }
        val l = Paper.parse(j, "a")
        assertEquals(Paper.MAX_ATTEMPTS, l.size)
        assertEquals("d${Paper.MAX_ATTEMPTS + 4}", l.last().date)
        assertEquals(10, Paper.parse(Paper.add("", "a", Paper.Attempt("d", 60, 99, 10)), "a").single().score)
        assertEquals("", Paper.add("", "a", Paper.Attempt("d", 60, 5, 0)))
    }

    @Test fun badJsonFallsBackToEmpty() {
        assertTrue(Paper.parse("not json", "a").isEmpty())
        assertTrue(Paper.parse("", "a").isEmpty())
        assertTrue(Paper.parse("{\"a\":5}", "a").isEmpty())
        assertEquals(1, Paper.parse(Paper.add("{{bad", "a", Paper.Attempt("d", 60, 5, 10)), "a").size)
    }
}
