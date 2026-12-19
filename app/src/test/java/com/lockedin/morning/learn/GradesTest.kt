package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GradesTest {
    @Test fun emptyPlanNeedsTargetOnFinal() {
        val c = Grades.calc(Grades.Plan(target = 80))
        assertEquals(0, c.weightDone)
        assertEquals(100, c.weightLeft)
        assertNull(c.currentAverage)
        assertEquals(80, c.neededOnFinal)
        assertEquals(100, c.maxPossible)
        assertFalse(c.lockedIn)
        assertFalse(c.impossible)
    }

    @Test fun calculatesExactMarkNeededAndRoundsUp() {
        // 30% * 72 + 20% * 85 = 21.6 + 17.0 = 38.6 earned out of 50%.
        // To reach 80% with 50% left: (80 - 38.6) / 0.5 = 82.8 -> ceil = 83%.
        val p = Grades.Plan(
            target = 80,
            items = listOf(Grades.Item("Midterm", 30, 72), Grades.Item("Lab", 20, 85)),
        )
        val c = Grades.calc(p)
        assertEquals(50, c.weightDone)
        assertEquals(50, c.weightLeft)
        assertEquals(77, c.currentAverage)
        assertEquals(83, c.neededOnFinal)
        assertEquals(89, c.maxPossible)
        assertEquals("Need 83% on the final for 80%", Grades.summary(p))
        assertEquals(79, Grades.finalWith(p, 80))
        assertEquals(89, Grades.finalWith(p, 100))
    }

    @Test fun detectsLockedInImpossibleCompleteAndOverWeight() {
        val locked = Grades.Plan(target = 50, items = listOf(Grades.Item("Coursework", 60, 90)))
        assertTrue(Grades.calc(locked).lockedIn)
        assertTrue(Grades.summary(locked)!!.contains("locked in"))

        val hard = Grades.Plan(target = 95, items = listOf(Grades.Item("Midterm", 50, 60)))
        assertTrue(Grades.calc(hard).impossible)
        assertEquals(80, Grades.calc(hard).maxPossible)

        val done = Grades.Plan(target = 75, items = listOf(Grades.Item("Part 1", 40, 80), Grades.Item("Part 2", 60, 75)))
        assertTrue(Grades.calc(done).complete)
        assertNull(Grades.calc(done).neededOnFinal)
        assertEquals(77, Grades.calc(done).currentAverage)

        val over = Grades.Plan(target = 75, items = listOf(Grades.Item("A", 60, 80), Grades.Item("B", 50, 90)))
        assertTrue(Grades.calc(over).overWeight)
        assertTrue(Grades.summary(over)!!.contains("over 100%"))
    }

    @Test fun jsonRoundTripAddRemoveAndBadJson() {
        assertEquals(Grades.Plan(), Grades.planOf("{bad", "bio"))
        var j = Grades.addItem("", "bio", "Midterm", 30, 72)
        j = Grades.addItem(j, "bio", "Lab", 20, 85)
        j = Grades.addItem(j, "bio", "Invalid", 0, 50) // ignored
        val p = Grades.planOf(j, "bio")
        assertEquals(2, p.items.size)
        assertEquals(Grades.Item("Midterm", 30, 72), p.items[0])

        j = Grades.removeItem(j, "bio", 0)
        assertEquals(listOf(Grades.Item("Lab", 20, 85)), Grades.planOf(j, "bio").items)
    }
}
