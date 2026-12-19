package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportTest {
    private fun totals(learnSec: Int = 3600, distractSec: Int = 1800, lessons: Int = 3, backOuts: Int = 4, xp: Int = 120, activeDays: Int = 5) =
        Report.Totals(
            learnSec = learnSec, watchSec = learnSec, reviews = 0, lessons = lessons, focusMin = 60,
            distractSec = distractSec, backOuts = backOuts, gateOpens = 2, xp = xp, activeDays = activeDays,
        )

    private fun week(now: Report.Totals, before: Report.Totals, apps: List<Report.AppUse> = listOf(Report.AppUse("Instagram", 900, 3))) =
        Report.Week(now, before, emptyList(), apps, emptyList(), null)

    @Test fun changeHandlesZeroAndRounds() {
        assertNull(Report.change(100, 0))
        assertNull(Report.change(100, -10))
        assertEquals(-25, Report.change(75, 100))
        assertEquals(50, Report.change(150, 100))
        assertEquals(0, Report.change(100, 100))
    }

    @Test fun shareTextOmitsAppNamesAndShowsDropWhenSignificant() {
        val dropped = Report.shareText(week(totals(distractSec = 1200), totals(distractSec = 2000)))
        assertTrue(dropped.contains("1h learning · 3 lessons"))
        assertTrue(dropped.contains("20m distracting (40% less)"))
        assertTrue(dropped.contains("4 back-outs · ⚡ 120 XP · 5/7 good days"))
        assertFalse(dropped.contains("Instagram"))

        val flat = Report.shareText(week(totals(distractSec = 1960), totals(distractSec = 2000)))
        assertFalse(flat.contains("less)"))
    }

    @Test fun headlineCoversNullLessMoreAndSameTrend() {
        assertEquals(
            "You learned for 1h and spent 30m in distracting apps.",
            Report.headline(week(totals(), totals(distractSec = 0))),
        )
        assertTrue(Report.headline(week(totals(distractSec = 900), totals(distractSec = 1800))).contains("50% less screen time"))
        assertTrue(Report.headline(week(totals(distractSec = 2700), totals(distractSec = 1800))).contains("50% more screen time"))
        assertTrue(Report.headline(week(totals(distractSec = 1820), totals(distractSec = 1800))).contains("About the same screen time"))
    }
}
