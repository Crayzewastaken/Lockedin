package com.lockedin.morning.learn

import com.lockedin.morning.learn.Morning.Kind
import com.lockedin.morning.learn.Morning.Plan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExamMorningTest {
    private fun at(p: Plan, k: Kind) = Morning.steps(p, "Maths").firstOrNull { it.kind == k }?.minute

    @Test fun defaultPlanWorksBackwards() {
        val p = Plan()
        assertEquals(9 * 60, p.start)
        assertEquals(8 * 60 + 45, at(p, Kind.Arrive))
        assertEquals(8 * 60 + 25, at(p, Kind.Leave))
        assertEquals(8 * 60 + 5, at(p, Kind.Review))
        assertEquals(7 * 60 + 45, at(p, Kind.Eat))
        assertEquals(7 * 60 + 15, at(p, Kind.Ready))
        assertEquals(7 * 60 + 15, Morning.wake(p))
        assertEquals("07:15", Morning.clock(Morning.wake(p)))
    }

    @Test fun stepOrderAndTitles() {
        val s = Morning.steps(Plan(), "Maths")
        assertEquals(listOf(Kind.Wake, Kind.Ready, Kind.Eat, Kind.Review, Kind.Leave, Kind.Arrive, Kind.Exam), s.map { it.kind })
        assertEquals("Maths starts", s.last().title)
        assertEquals(9 * 60, s.last().minute)
        assertEquals("20 min with your hardest cards", s.first { it.kind == Kind.Review }.sub)
    }

    @Test fun stepMinutesIncrease() {
        val m = Morning.steps(Plan(start = 8 * 60 + 30, travel = 45, early = 10, review = 30, breakfast = 10, ready = 40), "x").map { it.minute }
        assertEquals(m.sorted(), m)
        assertEquals(m.size - 1, m.toSet().size) // Wake up and Get ready are the same minute
    }

    @Test fun reviewZeroSkipsReview() {
        val p = Plan(review = 0)
        assertFalse(Morning.steps(p, "x").any { it.kind == Kind.Review })
        assertEquals(Plan().let { Morning.wake(it) } + 20, Morning.wake(p))
    }

    @Test fun breakfastZeroSkipsEat() {
        val p = Plan(breakfast = 0)
        assertFalse(Morning.steps(p, "x").any { it.kind == Kind.Eat })
        assertTrue(Morning.steps(p, "x").any { it.kind == Kind.Review })
        assertEquals(Morning.wake(Plan()) + 20, Morning.wake(p))
    }

    @Test fun clockWrapsAroundMidnight() {
        assertEquals("23:30", Morning.clock(-30))
        assertEquals("00:00", Morning.clock(0))
        assertEquals("00:00", Morning.clock(1440))
        assertEquals("09:05", Morning.clock(545))
        assertEquals("00:05", Morning.clock(-1435))
        assertEquals(23, Morning.hourOf(-30))
        assertEquals(30, Morning.minuteOf(-30))
    }

    @Test fun wakeBeforeMidnightIsKeptNegative() {
        val p = Plan(start = 60)
        assertTrue(Morning.wake(p) < 0)
        assertEquals(Morning.wake(p), Morning.steps(p, "x").first().minute)
        assertEquals("23:15", Morning.clock(Morning.wake(p)))
    }

    @Test fun jsonRoundTrip() {
        val p = Plan(start = 8 * 60 + 15, travel = 35, early = 10, review = 0, breakfast = 30, ready = 45)
        val j = Morning.put("", "a", p)
        assertEquals(p, Morning.planOf(j, "a"))
        assertEquals(Plan(), Morning.planOf(j, "b"))
        val j2 = Morning.put(j, "b", Plan(start = 600))
        assertEquals(p, Morning.planOf(j2, "a"))
        assertEquals(600, Morning.planOf(j2, "b").start)
    }

    @Test fun saveAgainReplacesThePlan() {
        var j = Morning.put("", "a", Plan(start = 500))
        j = Morning.put(j, "a", Plan(start = 700))
        assertEquals(700, Morning.planOf(j, "a").start)
        assertEquals(1, org.json.JSONArray(j).length())
    }

    @Test fun badJsonGivesDefault() {
        for (bad in listOf("", "{", "not json", "{}", "[1,2]", "[{\"s\":5}]", "null", "{\"a\":{\"s\":500}}")) {
            assertEquals(bad, Plan(), Morning.planOf(bad, "a"))
            assertFalse(bad, Morning.has(bad, "a"))
        }
        // New plans can still be saved over bad text.
        assertEquals(700, Morning.planOf(Morning.put("{", "a", Plan(start = 700)), "a").start)
    }

    @Test fun valuesOutsideTheLimitsAreClamped() {
        val j = "[{\"id\":\"a\",\"s\":5000,\"t\":-4,\"e\":999,\"r\":70,\"b\":-1,\"y\":0}]"
        assertEquals(Plan(start = 1439, travel = 0, early = 60, review = 60, breakfast = 0, ready = 10), Morning.planOf(j, "a"))
    }

    @Test fun hasKnowsSavedPlans() {
        assertFalse(Morning.has("", "a"))
        val j = Morning.put("", "a", Plan())
        assertTrue(Morning.has(j, "a"))
        assertFalse(Morning.has(j, "b"))
    }

    @Test fun capKeepsThe30NewestPlans() {
        var j = ""
        for (i in 1..35) j = Morning.put(j, "e$i", Plan(start = i * 10))
        assertEquals(Morning.MAX_PLANS, org.json.JSONArray(j).length())
        for (i in 1..5) assertFalse("e$i", Morning.has(j, "e$i"))
        for (i in 6..35) assertTrue("e$i", Morning.has(j, "e$i"))
        assertEquals(350, Morning.planOf(j, "e35").start)
    }

    @Test fun bumpStaysInTheLimits() {
        assertEquals(1439, Morning.bump(1435, 5, Morning.START))
        assertEquals(0, Morning.bump(0, -5, Morning.START))
        assertEquals(10, Morning.bump(10, -5, Morning.READY))
        assertEquals(90, Morning.bump(90, 5, Morning.READY))
        assertEquals(30, Morning.bump(20, 10, Morning.REVIEW))
    }

    @Test fun sunIsLowerForAnEarlyWakeUp() {
        assertEquals(0f, Morning.sunHeight(3 * 60), 0f)
        assertEquals(0f, Morning.sunHeight(-30), 0f)
        assertEquals(1f, Morning.sunHeight(11 * 60), 0f)
        assertTrue(Morning.sunHeight(5 * 60) < Morning.sunHeight(7 * 60))
    }
}
