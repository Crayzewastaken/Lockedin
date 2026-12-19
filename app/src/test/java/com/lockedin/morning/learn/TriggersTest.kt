package com.lockedin.morning.learn

import com.lockedin.morning.data.Event
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.time.ZonedDateTime

class TriggersTest {
    private val zone = ZoneOffset.UTC
    private fun ev(hour: Int, day: Int = 15) =
        Event(t = ZonedDateTime.of(2026, 12, day, hour, 20, 0, 0, zone).toInstant().toEpochMilli(), kind = "gate_open", text = "Bored")

    @Test fun needsMinimumEventsBeforeDeclaringPeak() {
        val s = Triggers.of(listOf(ev(22), ev(22)), zone)
        assertEquals(2, s.total)
        assertNull(s.peakHour)
        assertFalse(s.hasEnough)
        assertEquals("", Triggers.tip(s.peakHour))
    }

    @Test fun bucketsHoursAndFindsPeak() {
        val events = listOf(
            ev(7),
            ev(14), ev(14),
            ev(19),
            ev(22), ev(22), ev(22), ev(22),
            ev(1),
        )
        val s = Triggers.of(events, zone)
        assertTrue(s.hasEnough)
        assertEquals(9, s.total)
        assertEquals(22, s.peakHour)
        assertEquals(1, s.morning)
        assertEquals(2, s.afternoon)
        assertEquals(1, s.evening)
        assertEquals(5, s.night)
        assertEquals("Most tempting around 10pm", Triggers.headline(s))
        assertTrue(Triggers.tip(s.peakHour).contains("Night lock"))
    }

    @Test fun tipCoversAllTimeWindows() {
        assertTrue(Triggers.tip(6).contains("Morning lock"))
        assertTrue(Triggers.tip(13).contains("Focus"))
        assertTrue(Triggers.tip(19).contains("schedule"))
        assertTrue(Triggers.tip(2).contains("Night lock"))
    }
}
