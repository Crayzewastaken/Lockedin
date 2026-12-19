package com.lockedin.morning.guard

import com.lockedin.morning.core.Time
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SchedulesAndVoiceTest {
    // ---- Schedules

    @Test fun daysLabelFormatsMasksAndIgnoresHighBits() {
        assertEquals("Every day", Schedules.daysLabel(0x7F))
        assertEquals("Every day", Schedules.daysLabel(0x1FF))
        assertEquals("Mon–Fri", Schedules.daysLabel(0x1F))
        assertEquals("Weekends", Schedules.daysLabel(0x60))
        assertEquals("No days", Schedules.daysLabel(0))
        assertEquals("Mon Wed Fri", Schedules.daysLabel(0b0010101))
        assertEquals("Sun", Schedules.daysLabel(1 shl 6))
    }

    @Test fun presetsHaveValidTimesAndDays() {
        assertTrue(Schedules.PRESETS.isNotEmpty())
        for (p in Schedules.PRESETS) {
            assertTrue(p.name.isNotBlank())
            assertTrue(p.startMin in 0..1439)
            assertTrue(p.endMin in 0..1439)
            assertTrue(p.startMin != p.endMin)
            assertTrue((p.days and 0x7F) != 0)
        }
    }

    @Test fun inRangeHandlesSameDayPastMidnightAndEmptyRange() {
        val m = Time.minuteOfDay()
        val dow = Time.todayDate().dayOfWeek.value - 1
        val todayMask = 1 shl dow
        val yesterdayMask = 1 shl ((dow + 6) % 7)
        val otherMask = 0x7F xor todayMask

        // Equal start and end is never active.
        assertFalse(Schedules.inRange(m, m, 0x7F))

        // Inside same-day range on today's bit vs wrong day.
        if (m in 5..1430) {
            assertTrue(Schedules.inRange(m - 5, m + 5, todayMask))
            assertFalse(Schedules.inRange(m - 5, m + 5, otherMask))
            assertFalse(Schedules.inRange(m + 1, m + 6, todayMask))
        }

        // Cross-midnight range starting before now today.
        if (m in 10..1438) {
            assertTrue(Schedules.inRange(m - 5, (m - 10).coerceAtLeast(1), todayMask))
            assertFalse(Schedules.inRange(m + 1, m - 5, todayMask))
            // If yesterday's bit is set and end > m, it covers the early morning portion.
            assertTrue(Schedules.inRange(1435, m + 1, yesterdayMask))
            assertFalse(Schedules.inRange(1435, m, yesterdayMask))
        }
    }

    // ---- VoiceDetector

    @Test fun silenceNeverTriggersVoice() {
        val d = VoiceDetector(level = 2) // most sensitive
        val silent = ShortArray(VoiceDetector.RATE / 2)
        repeat(6) {
            assertFalse(d.feed(silent))
        }
        assertFalse(d.voice)
        assertTrue(d.loud <= 1f)
    }

    @Test fun steadyMachineToneDoesNotTriggerVoice() {
        val d = VoiceDetector(level = 2)
        val total = VoiceDetector.RATE * 3
        val tone = ShortArray(total) { i ->
            (sin(2.0 * PI * 180.0 * i / VoiceDetector.RATE) * 9000.0).toInt().toShort()
        }
        // Feed in 100 ms chunks like the microphone loop does.
        var detected = false
        for (start in 0 until total step 1600) {
            val end = minOf(start + 1600, total)
            if (d.feed(tone.copyOfRange(start, end))) detected = true
        }
        assertFalse("Steady flat tone should not look like speech", detected)
    }

    @Test fun modulatedGlidingVoiceLikeSignalTriggersVoice() {
        val d = VoiceDetector(level = 1)
        val rate = VoiceDetector.RATE
        val total = rate * 3
        val buf = ShortArray(total)
        var phase = 0.0
        for (i in 0 until total) {
            val t = i.toDouble() / rate
            // Pitch glides smoothly between ~140 Hz and ~210 Hz, like human speech.
            val f0 = 175.0 + 35.0 * sin(2.0 * PI * 0.8 * t)
            phase += 2.0 * PI * f0 / rate
            // Burst envelope creates > 12 dB loudness swing between syllables and pauses.
            val mod = t % 0.65
            val env = when {
                mod < 0.03 -> mod / 0.03
                mod < 0.44 -> 1.0
                mod < 0.47 -> 1.0 - (mod - 0.44) / 0.03
                else -> 0.01
            }
            val wave = 0.7 * sin(phase) + 0.3 * sin(2.0 * phase) + 0.15 * sin(3.0 * phase)
            buf[i] = (wave * env * 12000.0).toInt().coerceIn(-32767, 32767).toShort()
        }
        var detected = false
        for (start in 0 until total step 1600) {
            val end = minOf(start + 1600, total)
            if (d.feed(buf.copyOfRange(start, end))) detected = true
        }
        assertTrue("Speech-like gliding voiced bursts should trigger detector", detected)
    }
}
