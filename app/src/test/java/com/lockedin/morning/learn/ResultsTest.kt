package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResultsTest {
    @Test fun lineThroughPoints() {
        val f = Results.fit(listOf(1.0 to 60.0, 2.0 to 70.0, 3.0 to 80.0))!!
        assertEquals(10.0, f.slope, 1e-9)
        assertEquals(50.0, f.intercept, 1e-9)
    }

    @Test fun noLineWithFewOrFlatPoints() {
        assertNull(Results.fit(listOf(1.0 to 60.0, 2.0 to 70.0)))
        assertNull(Results.fit(listOf(2.0 to 60.0, 2.0 to 70.0, 2.0 to 80.0)))
    }

    @Test fun examJsonKeepsTheMark() {
        val e = Exams.Exam("a", "Maths", "2026-12-01", emptyList(), "2026-11-20", mark = 72)
        assertEquals(72, Exams.read(Exams.write(listOf(e))).single().mark)
        assertEquals(-1, Exams.read(Exams.write(listOf(e.copy(mark = -1)))).single().mark)
    }
}
