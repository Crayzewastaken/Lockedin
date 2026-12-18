package com.lockedin.morning.guard

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Progress
import java.time.Instant
import java.time.ZoneId

/**
 * The night lock: the whole phone is locked from bedtime until your last alarm of the night, or until the end
 * time if there is no alarm. Calls, alarms and emergency numbers always work. It never runs past the end time.
 */
object Night {
    private val s get() = App.settings
    private val l get() = App.lock

    private const val MIN = 60_000L
    const val XP = 10

    data class Span(val start: Long, val end: Long)

    /** Cards before sleep: in the first hour of the night lock, once a night. Sleep helps you keep what you learned last. */
    const val CARDS = 5
    fun cardsNow(now: Long, n: Span?, doneAt: Long): Boolean = n != null && now - n.start in 0 until 60 * MIN && doneAt < n.start

    /** The night that [now] is in, or null. The range can run past midnight. */
    fun span(now: Long, from: Int, until: Int, zone: ZoneId): Span? {
        // A value from an old backup or a bad restore must not stop the app: keep it inside one day.
        val fromMin = from.mod(1440); val untilMin = until.mod(1440)
        if (fromMin == untilMin) return null
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        for (day in listOf(today, today.minusDays(1))) {
            val start = day.atTime(fromMin / 60, fromMin % 60).atZone(zone)
            val endDay = if (untilMin > fromMin) day else day.plusDays(1)
            val a = start.toInstant().toEpochMilli()
            val b = endDay.atTime(untilMin / 60, untilMin % 60).atZone(zone).toInstant().toEpochMilli()
            if (now in a until b) return Span(a, b)
        }
        return null
    }

    /**
     * Your last alarm of this night rang. An alarm in the first half of the night does not count (a medicine reminder,
     * or an alarm set one minute ahead to get out), and neither does one with another alarm after it.
     */
    fun lastAlarmRang(now: Long, n: Span, next: Long, rang: Long): Boolean =
        rang in (n.start + (n.end - n.start) / 2)..now && now - rang >= MIN && next !in (now + 1)..n.end

    private fun ready() = s.enabled && s.onboarded && s.nightLock && !s.isPaused() && !Guard.inWorkHours()
    private fun current(): Span? = span(Time.now(), s.nightFromMin, s.nightUntilMin, Time.zone())

    /** The phone is locked right now. A lesson or a study session that is still running goes first. */
    fun holding(): Boolean {
        if (!ready() || Guard.lessonHolding() || Study.on()) return false
        val now = Time.now()
        val n = current() ?: return false
        return l.nightSkipUntil <= now && !lastAlarmRang(now, n, l.mornNext, l.mornRang)
    }

    /** When the phone opens: the last known alarm of the night, or the end time. */
    fun opensAt(): Long {
        val n = current() ?: return 0L
        val half = n.start + (n.end - n.start) / 2
        return l.mornNext.takeIf { it in maxOf(half, Time.now())..n.end } ?: n.end
    }

    /** The last alarm rings right now: the phone opens in a moment. */
    fun opening(): Boolean {
        val n = current() ?: return false
        return lastAlarmRang(Time.now() + MIN, n, l.mornNext, l.mornRang)
    }

    /** Minutes until tonight's lock, if it is 1..[within]. */
    fun startsIn(within: Int = 15): Int? {
        if (!ready() || current() != null) return null
        val m = (s.nightFromMin - Time.minuteOfDay() + 1440) % 1440
        return m.takeIf { it in 1..within }
    }

    /** A change made during the night starts the next night, so it never locks you out of Settings. */
    private fun skipThis() { l.nightSkipUntil = current()?.end ?: 0L }

    fun setOn(on: Boolean) { s.nightLock = on; if (on) skipThis() else { l.nightLive = false } }
    fun setTimes(from: Int, until: Int) { s.nightFromMin = from; s.nightUntilMin = until; skipThis() }

    enum class Change { NONE, STARTED, ENDED }

    /** Called every second by the service. */
    fun track(): Change {
        val on = holding()
        if (on && !l.nightLive) {
            l.nightLive = true
            l.nightLooks = 0
            Progress.log("night", "Night lock started")
            return Change.STARTED
        }
        if (!on && l.nightLive) {
            l.nightLive = false
            // Once open, it stays open: a new alarm for the bus does not lock the phone again.
            current()?.let { l.nightSkipUntil = it.end }
            Progress.award(XP)
            Progress.log("night", "Night lock done", "${l.nightLooks} looks at the phone")
            return Change.ENDED
        }
        return Change.NONE
    }

    private var lastLook = 0L
    /** The phone was unlocked during the night. Some phones report one unlock twice. */
    fun looked() {
        val now = Time.now()
        if (!l.nightLive || now - lastLook in 0..MIN || now - l.mornRang in 0..5 * MIN) return
        lastLook = now
        l.nightLooks = l.nightLooks + 1
    }

    /** Emergency exit, pause, or the lock screen does not open: off until the next night. */
    fun stop() {
        if (!l.nightLive && !holding()) return
        l.nightLive = false
        skipThis()
    }
}
