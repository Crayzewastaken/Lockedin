package com.lockedin.morning.learn

import com.lockedin.morning.guard.QuietGate
import com.lockedin.morning.guard.Study
import com.lockedin.morning.guard.VoiceDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Random
import kotlin.math.PI
import kotlin.math.sin

class StudyTest {
    private val rate = VoiceDetector.RATE
    private val rnd = Random(7)

    /** Was a voice heard in [sec] seconds of this sound, after 2 seconds of a quiet room? */
    private fun heard(sec: Int, level: Int = 1, f: (Double) -> Double): Boolean {
        val v = VoiceDetector(level)
        fun s(x: Double) = (x * 32767 + rnd.nextGaussian() * 12).coerceIn(-32768.0, 32767.0).toInt().toShort()
        v.feed(ShortArray(rate * 2) { s(0.0) })
        var any = false
        for (k in 0 until sec * 10) any = v.feed(ShortArray(rate / 10) { s(f((k * rate / 10 + it) / rate.toDouble())) }) || any
        return any
    }

    /** Like a person: a buzz with many overtones, a pitch that glides, and gaps between words. */
    private var phase = 0.0
    private fun talk(t: Double, loud: Double): Double {
        phase += 2 * PI * (130 + 25 * sin(2 * PI * 0.7 * t) + 8 * sin(2 * PI * 2.3 * t)) / rate
        val word = maxOf(0.0, sin(2 * PI * 1.6 * t))
        return loud * word * (1..8).sumOf { sin(it * phase) / it }
    }

    @Test fun hearsTalking() {
        assertTrue(heard(4) { talk(it, 0.1) })
        assertTrue(heard(4) { talk(it, 0.01) })
    }

    @Test fun ignoresOtherSounds() {
        assertFalse("quiet", heard(5) { 0.0 })
        assertFalse("rain", heard(5) { rnd.nextGaussian() * 0.05 })
        assertFalse("hum", heard(5) { 0.1 * sin(2 * PI * 120 * it) })
        assertFalse("beep", heard(5) { if (it % 1 < 0.5) 0.1 * sin(2 * PI * 350 * it) else 0.0 })
        assertFalse("typing", heard(5) { if (it % 0.2 < 0.01) rnd.nextGaussian() * 0.3 else 0.0 })
    }

    @Test fun timerWaitsForQuiet() {
        val g = QuietGate(5000)
        assertTrue(g.feed(false, 1000))
        assertFalse(g.feed(true, 2000))
        assertFalse(g.feed(false, 6900))
        assertEquals(100, g.waitLeft(6900))
        assertTrue(g.feed(false, 7000))
        // A second voice starts the wait again.
        g.feed(true, 8000); g.feed(false, 12000); g.feed(true, 12500)
        assertFalse(g.feed(false, 13100))
        assertTrue(g.feed(false, 17500))
    }

    @Test fun asksOnTheRightDays() {
        val weekdays = 0b0011111
        assertTrue(Study.wantedAt(true, weekdays, 0, 1140, 1140, 600))
        assertFalse("too early", Study.wantedAt(true, weekdays, 0, 1139, 1140, 600))
        assertFalse("Saturday", Study.wantedAt(true, weekdays, 5, 1200, 1140, 600))
        assertFalse("done", Study.wantedAt(true, weekdays, 0, 1200, 1140, 0))
        assertFalse("off", Study.wantedAt(false, weekdays, 0, 1200, 1140, 600))
    }

    @Test fun streakSkipsFreeDays() {
        val monday = LocalDate.of(2026, 12, 14)
        val done = setOf("2026-12-10", "2026-12-11")
        assertEquals("Mon–Fri plan: the weekend does not break it", 2, Study.streak(done, monday, 0b0011111))
        assertEquals("Every day: the weekend breaks it", 0, Study.streak(done, monday, 0b1111111))
        assertEquals(3, Study.streak(done + "2026-12-14", monday, 0b0011111))
    }
}
