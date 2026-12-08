package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FsrsTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L
    private val fresh = Fsrs.Memory(0.0, 0.0, Fsrs.NEW, 0, 0, 0L)

    @Test fun retrievabilityIsNinetyPercentAtStability() {
        assertEquals(0.9, Fsrs.retrievability(10.0, 10.0), 1e-6)
        assertEquals(1.0, Fsrs.retrievability(0.0, 10.0), 1e-9)
    }

    @Test fun intervalEqualsStabilityAtNinetyPercent() {
        assertEquals(25.0, Fsrs.intervalDays(25.0, 0.9), 1e-6)
        assertTrue(Fsrs.intervalDays(25.0, 0.8) > 25.0)
    }

    @Test fun newCardRatingsOrderIntervals() {
        val g = Fsrs.review(fresh, Fsrs.GOOD, t0)
        val e = Fsrs.review(fresh, Fsrs.EASY, t0)
        val a = Fsrs.review(fresh, Fsrs.AGAIN, t0)
        assertTrue(e.due > g.due)
        assertTrue(g.due > a.due)
        assertEquals(t0 + 10 * 60_000L, a.due)
        assertEquals(Fsrs.REVIEW, g.memory.state)
    }

    @Test fun successfulReviewsGrowStability() {
        var m = Fsrs.review(fresh, Fsrs.GOOD, t0)
        var t = m.due
        var lastS = m.memory.stability
        repeat(5) {
            m = Fsrs.review(m.memory, Fsrs.GOOD, t)
            assertTrue("stability should grow", m.memory.stability > lastS)
            lastS = m.memory.stability
            t = m.due
        }
        assertTrue(m.intervalDays > 30)
    }

    @Test fun lapseShrinksStabilityAndCounts() {
        val first = Fsrs.review(fresh, Fsrs.GOOD, t0)
        val second = Fsrs.review(first.memory, Fsrs.GOOD, first.due)
        val lapse = Fsrs.review(second.memory, Fsrs.AGAIN, second.due)
        assertTrue(lapse.memory.stability < second.memory.stability)
        assertEquals(1, lapse.memory.lapses)
        assertEquals(Fsrs.RELEARNING, lapse.memory.state)
        assertEquals(second.due + 10 * 60_000L, lapse.due)
    }

    @Test fun difficultyStaysInRange() {
        var m = fresh
        var t = t0
        repeat(20) {
            val r = Fsrs.review(m, Fsrs.AGAIN, t)
            m = r.memory; t += day
            assertTrue(m.difficulty in 1.0..10.0)
        }
    }
}
