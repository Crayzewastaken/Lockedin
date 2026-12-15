package com.lockedin.morning.learn

import com.lockedin.morning.guard.Morning
import com.lockedin.morning.guard.Morning.Decision.NO
import com.lockedin.morning.guard.Morning.Decision.START
import com.lockedin.morning.guard.Morning.Decision.WAIT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Times are "hour.minute" of one morning; the window is 4:00 to 12:00. */
class MorningTest {
    private val base = 1_800_000_000_000L
    private fun t(h: Int, m: Int = 0) = base + (h * 60 + m) * 60_000L
    private fun d(now: Long, next: Long = 0, rang: Long = 0, waiting: Boolean = false) =
        Morning.decide(now, t(4), t(12), next, rang, 120 * 60_000L, waiting)

    @Test fun oneAlarm() = assertEquals(START, d(t(6, 32), rang = t(6, 30)))
    @Test fun noAlarmAtAll() = assertEquals(START, d(t(8)))

    @Test fun secondAlarmWithinTwoHours() {
        assertEquals(WAIT, d(t(5, 32), next = t(6, 30), rang = t(5, 30)))
        assertEquals(START, d(t(6, 32), rang = t(6, 30), waiting = true))
    }

    @Test fun threeAlarms() {
        assertEquals(WAIT, d(t(5, 32), next = t(6, 30), rang = t(5, 30)))
        assertEquals(WAIT, d(t(6, 32), next = t(7, 30), rang = t(6, 30), waiting = true))
        assertEquals(START, d(t(7, 32), rang = t(7, 30), waiting = true))
    }

    @Test fun timeToSnooze() = assertEquals(WAIT, d(t(6, 30) + 20_000, rang = t(6, 30)))
    @Test fun snoozed() = assertEquals(WAIT, d(t(6, 32), next = t(6, 40), rang = t(6, 30)))

    @Test fun nightCheckWithAFarAlarm() = assertEquals(WAIT, d(t(4, 30), next = t(7)))
    @Test fun farAlarmAfterARealWakeUp() = assertEquals(START, d(t(6, 2), next = t(9), rang = t(6)))
    @Test fun alarmTurnedOffEarly() = assertEquals(START, d(t(6, 10), waiting = true))

    @Test fun window() {
        assertEquals(NO, d(t(3, 30)))
        assertEquals(NO, d(t(13)))
        assertEquals(START, d(t(11), next = t(12, 30))) // a lunch alarm does not count
    }

    @Test fun fakeAlarmOnlyDelays() {
        assertEquals(WAIT, d(t(11), next = t(11, 55), waiting = true))
        assertEquals(START, d(t(12, 5), next = t(13), waiting = true))
        assertEquals(NO, d(t(14, 5), waiting = true))
    }

    @Test fun backToSleep() {
        assertTrue(Morning.sleptAgain(rang = t(7), ended = t(5, 50), lastUse = t(5, 51), usedSec = 60))
        assertFalse(Morning.sleptAgain(rang = t(7), ended = t(5, 50), lastUse = t(6, 50), usedSec = 60)) // used it just before
        assertFalse(Morning.sleptAgain(rang = t(9), ended = t(6, 20), lastUse = t(7, 30), usedSec = 900)) // up, then a reminder alarm
        assertFalse(Morning.sleptAgain(rang = t(5, 45), ended = t(5, 50), lastUse = 0, usedSec = 0)) // rang during the lock
    }
}
