package com.lockedin.morning.learn

import com.lockedin.morning.data.ReviewMark
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Study
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class HoursTest {
    private val zone = ZoneOffset.UTC
    private fun ms(hour: Int, min: Int = 0, day: Int = 10) =
        ZonedDateTime.of(2026, 12, day, hour, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test fun splitsSessionCrossingHourAndIgnoresShortSessions() {
        val sessions = listOf(
            // Ends at 10:30, lasts 60 min -> 30 min in hour 9, 30 min in hour 10; 2 stops split 1 and 1.
            StudySession(day = "2026-12-10", t = ms(10, 30), subject = "Maths", kind = Study.SILENT, sec = 3600, stops = 2, reached = true),
            // Under 60 seconds -> ignored.
            StudySession(day = "2026-12-10", t = ms(12, 5), subject = "Maths", kind = Study.SILENT, sec = 45, stops = 3, reached = false),
        )
        val hours = Hours.of(sessions, emptyList(), zone)
        assertEquals(24, hours.size)
        assertEquals(30, hours[9].min)
        assertEquals(30, hours[9].quiet)
        assertEquals(1f, hours[9].stops, 0.01f)
        assertEquals(30, hours[10].min)
        assertEquals(1f, hours[10].stops, 0.01f)
        assertEquals(0, hours[12].min)
        assertNotNull(hours[9].score)
        assertEquals(1f / (1f + 0.5f), hours[9].score!!, 0.01f)
    }

    @Test fun bestNeedsThreeComparableHoursAndEnoughSpread() {
        val reviews = mutableListOf<ReviewMark>()
        // Only 2 hours with >= 15 reviews -> null.
        repeat(20) { reviews += ReviewMark(t = ms(9, it), rating = Fsrs.GOOD) }
        repeat(20) { reviews += ReviewMark(t = ms(14, it), rating = Fsrs.AGAIN) }
        assertNull(Hours.best(Hours.of(emptyList(), reviews, zone)))

        // Add a 3rd hour, all equal (100% right) -> null (no meaningful spread).
        val flat = (listOf(9, 14, 20)).flatMap { h -> (0 until 20).map { ReviewMark(t = ms(h, it), rating = Fsrs.GOOD) } }
        assertNull(Hours.best(Hours.of(emptyList(), flat, zone)))

        // Make hour 9 best (19/20), hour 14 mid (15/20), hour 20 worst (10/20).
        val varied = buildList {
            repeat(19) { add(ReviewMark(t = ms(9, it), rating = Fsrs.GOOD)) }
            add(ReviewMark(t = ms(9, 19), rating = Fsrs.AGAIN))
            repeat(15) { add(ReviewMark(t = ms(14, it), rating = Fsrs.GOOD)) }
            repeat(5) { add(ReviewMark(t = ms(14, 15 + it), rating = Fsrs.AGAIN)) }
            repeat(10) { add(ReviewMark(t = ms(20, it), rating = Fsrs.GOOD)) }
            repeat(10) { add(ReviewMark(t = ms(20, 10 + it), rating = Fsrs.AGAIN)) }
        }
        val h = Hours.of(emptyList(), varied, zone)
        assertEquals(9, Hours.best(h))
        val msg = Hours.say(h) { "${it / 60}:00" }
        assertEquals("You remember 95% of your cards at 9:00, and 50% at 20:00.", msg)
    }

    @Test fun sayFallsBackToQuietMessageWhenNoReviews() {
        val sessions = listOf(
            StudySession(day = "2026-12-10", t = ms(8, 40), subject = "Bio", kind = Study.SILENT, sec = 2400, stops = 0, reached = true),
            StudySession(day = "2026-12-10", t = ms(15, 40), subject = "Bio", kind = Study.SILENT, sec = 2400, stops = 3, reached = true),
            StudySession(day = "2026-12-10", t = ms(21, 40), subject = "Bio", kind = Study.SILENT, sec = 2400, stops = 6, reached = true),
        )
        val h = Hours.of(sessions, emptyList(), zone)
        assertEquals(8, Hours.best(h))
        assertTrue(Hours.say(h) { "${it / 60}:00" }!!.contains("voices stop your study the least"))
    }
}
