package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class GrowTest {
    private val mon = LocalDate.of(2026, 12, 14)

    @Test fun stepSizeFollowsTheWeek() {
        assertEquals(13, Grow.nextMinutes(10, 5, 0, 5))
        assertEquals(10, Grow.nextMinutes(10, 3, 0, 5))
        assertEquals(5, Grow.nextMinutes(10, 1, 0, 5))
        assertEquals(5, Grow.nextMinutes(5, 1, 2, 5)) // already halved by "too hard"
        assertEquals(2, Grow.nextMinutes(2, 0, 0, 5))
        assertEquals(3, Grow.nextMinutes(2, 7, 0, 7))
        assertEquals(60, Grow.nextMinutes(60, 7, 0, 7))
    }

    @Test fun habitStreakSkipsFreeDaysAndOpenToday() {
        val weekdays = 0b0011111
        val created = mon.minusDays(30)
        // Friday and Thursday done, weekend free, Monday (today) still open.
        assertEquals(2, Grow.habitStreak(weekdays, created, setOf(mon.minusDays(3), mon.minusDays(4)), mon))
        assertEquals(3, Grow.habitStreak(weekdays, created, setOf(mon, mon.minusDays(3), mon.minusDays(4)), mon))
        // Every day: a missed Sunday ends it.
        assertEquals(1, Grow.habitStreak(127, created, setOf(mon, mon.minusDays(2)), mon))
        assertEquals(0, Grow.habitStreak(127, mon, emptySet(), mon))
    }

    @Test fun experimentVerdicts() {
        val m = Grow.Metric.SCROLL
        assertEquals(Grow.Verdict.HELPED, Grow.judge(m, listOf(60.0, 60.0, 60.0), listOf(30.0, 30.0, 30.0)).verdict)
        assertEquals(Grow.Verdict.WORSE, Grow.judge(m, listOf(30.0, 30.0, 30.0), listOf(60.0, 60.0, 60.0)).verdict)
        assertEquals(Grow.Verdict.NO_CHANGE, Grow.judge(m, listOf(60.0, 60.0, 60.0), listOf(58.0, 58.0, 58.0)).verdict)
        assertEquals(Grow.Verdict.UNKNOWN, Grow.judge(m, listOf(60.0, 60.0), listOf(30.0, 30.0, 30.0)).verdict)
        assertEquals(Grow.Verdict.HELPED, Grow.judge(Grow.Metric.MOOD, listOf(3.0, 3.0, 3.0), listOf(4.0, 3.0, 4.0)).verdict)
    }

    @Test fun moodGapNeedsEnoughDays() {
        val yes = List(4) { true to 4 }
        assertEquals(2.0, Grow.moodGap(yes + List(4) { false to 2 })!!, 1e-9)
        assertNull(Grow.moodGap(yes + List(3) { false to 2 }))
    }

    @Test fun builtInPlanHasAStepForEachDay() {
        for (w in 1..9) for (n in listOf(3, 5, 7)) assertEquals(n, Grow.builtInSteps(w, n).distinct().size)
    }
}
