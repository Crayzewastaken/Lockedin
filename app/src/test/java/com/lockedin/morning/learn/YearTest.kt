package com.lockedin.morning.learn

import com.lockedin.morning.data.DayStat
import com.lockedin.morning.data.StudySession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class YearTest {
    private fun stat(day: String, xp: Int = 0, lessons: Int = 0, reviews: Int = 0, focusMin: Int = 0, watchSec: Int = 0, backOuts: Int = 0, frozen: Boolean = false) =
        DayStat(day = day, xp = xp, lessons = lessons, reviews = reviews, focusMin = focusMin, watchSec = watchSec, backOuts = backOuts, frozen = frozen)

    private fun study(day: String, subject: String, min: Int) =
        StudySession(day = day, t = 0L, subject = subject, kind = "timer", sec = min * 60, stops = 0, reached = true)

    @Test fun seasonMatchesDecemberAndJanuaryWindows() {
        assertNull(Year.season(LocalDate.of(2026, 6, 15)))
        assertNull(Year.season(LocalDate.of(2026, 12, 9)))
        assertEquals(2026, Year.season(LocalDate.of(2026, 12, 10)))
        assertEquals(2026, Year.season(LocalDate.of(2026, 12, 31)))
        assertEquals(2026, Year.season(LocalDate.of(2027, 1, 1)))
        assertEquals(2026, Year.season(LocalDate.of(2027, 1, 15)))
        assertNull(Year.season(LocalDate.of(2027, 1, 16)))
    }

    @Test fun sumComputesLeapYearStreakFactsSubjectAndBestMonth() {
        val stats = listOf(
            stat("2024-03-01", xp = 40, lessons = 1, watchSec = 900, reviews = 10),
            stat("2024-03-02", xp = 0, frozen = true), // freeze preserves the streak
            stat("2024-03-03", xp = 60, reviews = 12, focusMin = 30),
            stat("2024-04-01", xp = 20, reviews = 10, backOuts = 2),
            stat("2023-12-31", xp = 999, lessons = 9), // wrong year, ignored
        )
        val sessions = listOf(
            study("2024-03-01", "🎓 Biology: Cells", 40),
            study("2024-03-03", "🎓 Biology: DNA", 25),
            study("2024-04-01", "✏️ Maths", 30),
            study("2023-12-31", "✏️ History", 500), // wrong year, ignored
        )
        val s = Year.sum(2024, stats, sessions)
        assertEquals(2024, s.year)
        assertEquals(366, s.days.size) // leap year
        assertEquals(3, s.active) // days with xp > 0
        assertEquals(2, s.streak) // Mar 1 + freeze + Mar 3
        assertEquals("🎓 Biology" to 65, s.subject)
        assertEquals(4, s.facts.size) // capped at 4
        assertEquals("March", s.month)
        assertTrue(s.days.all { it in 0f..1f })
    }

    @Test fun sumHandlesOutlierAndMinimumThresholds() {
        // 11 active days so index (11 * 9 / 10 = 9) excludes the single outlier day at index 10.
        val stats = (1..11).map { d -> stat("2026-05-%02d".format(d), xp = if (d == 11) 10_000 else 50) }
        val sessions = listOf(study("2026-05-01", "✏️ Short", 5)) // under 10 min threshold
        val s = Year.sum(2026, stats, sessions)
        assertEquals(365, s.days.size)
        assertNull(s.subject) // < 10 min
        assertNull(s.month) // only one month has xp > 0
        // Outlier should not flatten normal days to near zero.
        val may1 = s.days[LocalDate.of(2026, 5, 1).dayOfYear - 1]
        assertTrue("Normal day ray should stay visible, got $may1", may1 >= 0.5f)
        assertEquals(1f, s.days[LocalDate.of(2026, 5, 11).dayOfYear - 1], 0f)
    }

    @Test fun emptyYearHasZeroActiveAndNoExtras() {
        val s = Year.sum(2026, emptyList(), emptyList())
        assertEquals(0, s.active)
        assertEquals(0, s.streak)
        assertTrue(s.facts.isEmpty())
        assertNull(s.subject)
        assertNull(s.month)
        assertTrue(s.days.all { it == 0f })
    }
}
