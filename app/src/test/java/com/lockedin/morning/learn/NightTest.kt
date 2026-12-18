package com.lockedin.morning.learn

import com.lockedin.morning.guard.Night
import com.lockedin.morning.guard.Steps
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

class NightTest {
    private val z = ZoneId.of("Australia/Sydney")
    private fun t(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 12, d, h, m).atZone(z).toInstant().toEpochMilli()
    private fun span(now: Long) = Night.span(now, 22 * 60 + 30, 7 * 60, z)

    @Test fun `the night runs past midnight`() {
        val n = Night.Span(t(15, 22, 30), t(16, 7))
        assertNull(span(t(15, 22, 29)))
        assertEquals(n, span(t(15, 22, 30)))
        assertEquals(n, span(t(16, 3)))
        assertNull(span(t(16, 7)))
        assertNull(span(t(16, 12)))
    }

    @Test fun `a bedtime after midnight is the same day`() {
        assertEquals(Night.Span(t(16, 0, 30), t(16, 8)), Night.span(t(16, 2), 30, 8 * 60, z))
        assertNull(Night.span(t(16, 0, 10), 30, 8 * 60, z))
    }

    private fun rang(now: Long, next: Long, rang: Long) = Night.lastAlarmRang(now, span(now)!!, next, rang)

    @Test fun `opens at the alarm, a minute later`() {
        assertFalse(rang(t(16, 6, 30), 0, t(16, 6, 30)))
        assertTrue(rang(t(16, 6, 31), 0, t(16, 6, 30)))
        assertTrue(rang(t(16, 6, 31), t(17, 6, 30), t(16, 6, 30)))
    }

    @Test fun `with two alarms it waits for the last`() {
        assertFalse(rang(t(16, 5, 40), t(16, 6, 30), t(16, 5, 30)))
        assertTrue(rang(t(16, 6, 31), 0, t(16, 6, 30)))
    }

    @Test fun `an alarm early in the night does not open it`() {
        assertFalse(rang(t(15, 23, 5), 0, t(15, 23)))
        assertFalse(rang(t(16, 1), t(16, 6, 30), t(16, 0, 30)))
    }

    @Test fun `an alarm from the day before does not open it`() = assertFalse(rang(t(16, 6), 0, t(15, 6, 30)))

    // 50 readings a second.
    private fun feed(sec: Int, f: (Double) -> Double): Int {
        val s = Steps()
        for (i in 0 until sec * 50) s.feed(f(i / 50.0), 1000L + i * 20L)
        return s.count
    }

    @Test fun `walking counts about one step for each bump`() {
        val n = feed(20) { 9.81 + 2.5 * sin(2 * PI * 1.8 * it) }
        assertTrue("$n", n in 32..37)
    }

    @Test fun `a phone on the table has no steps`() {
        val r = Random(1)
        assertEquals(0, feed(60) { 9.81 + r.nextDouble(-0.3, 0.3) })
    }

    @Test fun `fast shaking and single bumps do not count`() {
        assertEquals(0, feed(20) { 9.81 + 8 * sin(2 * PI * 6 * it) })
        assertEquals(0, feed(60) { if (it % 5 < 0.1) 20.0 else 9.81 })
    }

    @Test fun cardsBeforeSleepOnlyInTheFirstHourOnce() {
        val n = com.lockedin.morning.guard.Night.Span(1_000_000L, 1_000_000L + 8 * 3_600_000L)
        assertTrue(com.lockedin.morning.guard.Night.cardsNow(n.start + 10 * 60_000L, n, 0L))
        assertFalse(com.lockedin.morning.guard.Night.cardsNow(n.start + 61 * 60_000L, n, 0L))
        assertFalse(com.lockedin.morning.guard.Night.cardsNow(n.start + 10 * 60_000L, n, n.start + 60_000L))
        assertFalse(com.lockedin.morning.guard.Night.cardsNow(n.start + 10 * 60_000L, null, 0L))
    }

    @Test fun badTimesDoNotCrash() {
        val z = java.time.ZoneId.of("UTC")
        val now = java.time.LocalDateTime.of(2026, 12, 18, 23, 0).atZone(z).toInstant().toEpochMilli()
        // 1520 minutes is 25:20, which is 1:20 the next day.
        assertTrue(com.lockedin.morning.guard.Night.span(now, 22 * 60, 1520, z) != null)
    }
}
