package com.lockedin.morning.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime

class TimeTest {
    @Test fun parseAndFormatRoundTrip() {
        val d = LocalDate.of(2026, 12, 19)
        assertEquals("2026-12-19", Time.format(d))
        assertEquals(d, Time.parse("2026-12-19"))
        assertNull(Time.parse(""))
        assertNull(Time.parse("not-a-date"))
        assertNull(Time.parse("19-12-2026"))
        assertNull(Time.parse("2026-02-30"))
    }

    @Test fun dayOfUsesLocalZone() {
        val noon = ZonedDateTime.of(2026, 7, 4, 12, 0, 0, 0, Time.zone()).toInstant().toEpochMilli()
        assertEquals("2026-07-04", Time.dayOf(noon))
    }

    @Test fun weekStartIsMonday() {
        val w0 = Time.weekStart(0)
        val w1 = Time.weekStart(1)
        assertEquals(DayOfWeek.MONDAY, w0.dayOfWeek)
        assertEquals(DayOfWeek.MONDAY, w1.dayOfWeek)
        assertEquals(w0.minusDays(7), w1)
        assertTrue(!w0.isAfter(Time.todayDate()))
        assertTrue(w0.plusDays(6) >= Time.todayDate())
    }

    @Test fun clockFormatsSecondsAndClampsNegative() {
        assertEquals("0:00", Time.clock(-10))
        assertEquals("0:00", Time.clock(0))
        assertEquals("0:05", Time.clock(5))
        assertEquals("5:09", Time.clock(309))
        assertEquals("59:59", Time.clock(3599))
        assertEquals("1:00:00", Time.clock(3600))
        assertEquals("1:05:09", Time.clock(3909))
    }

    @Test fun hmFormatsMinutesAndHours() {
        assertEquals("0m", Time.hm(0))
        assertEquals("0m", Time.hm(59))
        assertEquals("1m", Time.hm(60))
        assertEquals("45m", Time.hm(45 * 60L))
        assertEquals("1h", Time.hm(3600))
        assertEquals("1h 20m", Time.hm(80 * 60L))
        assertEquals("3h", Time.hm(180 * 60L))
    }

    @Test fun hhmmFormatsTwelveHourClock() {
        assertEquals("12am", Time.hhmm(0))
        assertEquals("12:05am", Time.hhmm(5))
        assertEquals("6:30am", Time.hhmm(6 * 60 + 30))
        assertEquals("11:59am", Time.hhmm(11 * 60 + 59))
        assertEquals("12pm", Time.hhmm(12 * 60))
        assertEquals("12:30pm", Time.hhmm(12 * 60 + 30))
        assertEquals("7pm", Time.hhmm(19 * 60))
        assertEquals("11:59pm", Time.hhmm(23 * 60 + 59))
        assertEquals("12am", Time.hhmm(24 * 60))
        assertEquals("11:30pm", Time.hhmm(-30))
        assertEquals("12:05am", Time.hhmm(-1435))
    }
}
