package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadyTest {
    @Test fun emptySignalsScoreZeroAndSuggestStudyStep() {
        val r = Ready.evaluate(
            "bio",
            Ready.Signals(
                chaptersDone = 0, chaptersTotal = 10, rereadDue = 0, cardCount = 0,
                cardMemoryPercent = null, bestCheckPercent = null, kitPacked = 0, kitTotal = 7,
                morningPlanned = false, daysLeft = 10,
            ),
        )
        assertEquals(0, r.score)
        assertEquals("Just getting started", r.label)
        assertEquals("chapters", r.next?.id)
        assertEquals("photo/bio", r.parts.first { it.id == "memory" }.route)
    }

    @Test fun fullPrepScoresHundredAndHasNoNextAction() {
        val r = Ready.evaluate(
            "bio",
            Ready.Signals(
                chaptersDone = 10, chaptersTotal = 10, rereadDue = 0, cardCount = 25,
                cardMemoryPercent = 100, bestCheckPercent = 100, checkSource = "blurt",
                kitPacked = 7, kitTotal = 7, morningPlanned = true, daysLeft = 1,
            ),
        )
        assertEquals(100, r.score)
        assertEquals("Ready to go", r.label)
        assertNull(r.next)
        assertTrue(r.parts.all { it.done })
    }

    @Test fun dayBeforeExamPrioritizesLogisticsWhenIncomplete() {
        val r = Ready.evaluate(
            "bio",
            Ready.Signals(
                chaptersDone = 8, chaptersTotal = 10, rereadDue = 0, cardCount = 20,
                cardMemoryPercent = 80, bestCheckPercent = 75, checkSource = "practice test",
                kitPacked = 3, kitTotal = 7, morningPlanned = false, daysLeft = 1,
            ),
        )
        assertEquals("prep", r.next?.id)
        assertEquals("morning/bio", r.next?.route)
        assertTrue(r.score in 65..85)
    }

    @Test fun overdueRereadsLowerScoreAndBestCheckPicksHighest() {
        val best = Ready.bestCheck(listOf("practice test" to 62, "blurt" to null, "past paper" to 84, "teach it back" to 71))
        assertEquals("past paper" to 84, best)
        assertNull(Ready.bestCheck(listOf("blurt" to null)))

        val clean = Ready.evaluate(
            "bio",
            Ready.Signals(5, 5, 0, 10, 90, 80, "blurt", 7, 7, true, 5),
        )
        val overdue = Ready.evaluate(
            "bio",
            Ready.Signals(5, 5, 3, 10, 90, 80, "blurt", 7, 7, true, 5),
        )
        assertTrue(overdue.score < clean.score)
        assertEquals("reread/bio", overdue.parts.first { it.id == "reread" }.route)
    }
}
