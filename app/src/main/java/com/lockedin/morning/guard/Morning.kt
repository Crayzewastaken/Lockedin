package com.lockedin.morning.guard

import android.app.AlarmManager
import android.content.Context
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Progress

/**
 * The morning lock: the whole phone is locked for the first minutes after you get up. Calls, alarms and
 * emergency numbers always work.
 *
 * The hard part is to know when you are really up. Android tells apps only the next alarm, so this keeps track:
 *  1. Another alarm is due soon (2 hours by default): not up yet. Wait for it.
 *  2. No alarm has rung and one is still to come this morning: you only looked at the phone in the night. Wait.
 *  3. The lock ran, you hardly used the phone, and then another alarm rang: you went back to sleep. Run it again (once).
 *  4. A late alarm can only delay the lock. When the time window ends, a lock that still waits runs at the next use.
 */
object Morning {
    private val s get() = App.settings
    private val l get() = App.lock

    private const val MIN = 60_000L
    /** After an alarm rings: time to snooze it before the lock decides. */
    private const val GRACE = MIN
    /** A lock that still waits at the end of the window can run until this long after it. */
    private const val CARRY = 120 * MIN
    private const val ASLEEP_IDLE = 30 * MIN
    private const val ASLEEP_USE_SEC = 180
    private const val MAX_A_DAY = 2

    enum class Decision { START, WAIT, NO }

    /** All times in ms. [next] and [rang] are 0 when there is none. [waiting] = this morning already had a WAIT. */
    fun decide(now: Long, from: Long, until: Long, next: Long, rang: Long, buffer: Long, waiting: Boolean): Decision {
        if (now < from) return Decision.NO
        if (rang in from..minOf(now, until) && now - rang < GRACE) return Decision.WAIT
        if (now >= until) return if (waiting && now < until + CARRY) Decision.START else Decision.NO
        // An alarm after the window is not a wake-up alarm.
        if (next <= now || next > until) return Decision.START
        if (next - now <= buffer) return Decision.WAIT
        // The next alarm is far away. Up for real only if an alarm got you up.
        return if (rang in 1..now && now - rang <= maxOf(buffer, 60 * MIN)) Decision.START else Decision.WAIT
    }

    /** An alarm rang at [rang], after a lock that ended at [ended]. Were you asleep in between? */
    fun sleptAgain(rang: Long, ended: Long, lastUse: Long, usedSec: Int) =
        rang > ended && rang - maxOf(lastUse, ended) >= ASLEEP_IDLE && usedSec < ASLEEP_USE_SEC

    private fun at(min: Int) = Time.todayDate().atStartOfDay(Time.zone()).plusMinutes(min.toLong()).toInstant().toEpochMilli()
    private fun from() = at(s.morningFromMin)
    private fun until() = at(s.morningUntilMin)

    private fun ready() = s.enabled && s.onboarded && s.morningLock && !s.isPaused() && !Guard.inWorkHours()

    /** The phone is locked right now. If the clock is moved back, the lock lets go. */
    fun holding(): Boolean = Time.now().let { it >= l.mornStart && it < l.mornUntil } && ready()

    /** Waiting for a later alarm this morning. */
    fun waiting(): Boolean = ready() && l.mornWaitDay == Time.today() && l.mornDay != Time.today() && Time.now() < until() + CARRY

    /** Turned on during the day: the first lock is tomorrow. */
    fun setOn(on: Boolean) {
        s.morningLock = on
        if (on && Time.now() >= from()) l.mornDay = Time.today()
        if (!on) l.mornUntil = 0L
    }

    /** Follow the next alarm. Called every second, also before the phone is unlocked. */
    fun observe(ctx: Context) {
        val now = Time.now()
        val info = try { ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock } catch (_: Exception) { null }
        val next = info?.triggerTime ?: 0L
        val old = l.mornNext
        if (old in 1..now && l.mornRang != old) {
            l.mornRang = old
            l.mornAlarmPkg = l.mornNextPkg
            if (l.mornDay == Time.today() && l.mornCount < MAX_A_DAY && l.mornExitDay != Time.today() && old in from()..until() &&
                sleptAgain(old, l.mornUntil, l.mornLastUse, l.mornUsedSec)) {
                l.mornDay = ""
                l.mornWaitDay = Time.today()
            }
        }
        if (next != old) {
            l.mornNext = next
            l.mornNextPkg = info?.showIntent?.creatorPackage ?: ""
        }
    }

    /** Phone use outside the lock, to tell "back to sleep" from "up". */
    fun used(sec: Int) { l.mornUsedSec = l.mornUsedSec + sec; l.mornLastUse = Time.now() }

    /** The phone is unlocked and in use. True when the lock starts now. */
    fun check(): Boolean {
        if (!ready() || l.mornDay == Time.today() || Guard.lessonActive() || Night.holding() || Study.on()) return false
        return when (decide(Time.now(), from(), until(), l.mornNext, l.mornRang, s.alarmBufferMin * MIN, l.mornWaitDay == Time.today())) {
            Decision.NO -> false
            Decision.WAIT -> { if (l.mornWaitDay != Time.today()) l.mornWaitDay = Time.today(); false }
            Decision.START -> { start(); true }
        }
    }

    private fun start() {
        val now = Time.now()
        l.mornCount = if (l.mornCountDay == Time.today()) l.mornCount + 1 else 1
        l.mornCountDay = Time.today()
        l.mornDay = Time.today()
        l.mornStart = now
        l.mornUntil = now + s.morningMin * MIN
        l.mornLive = true
        l.mornUsedSec = 0
        l.mornLastUse = 0L
        Progress.log("morning", "Morning lock started", "${s.morningMin} min")
    }

    /** True once, when the time is over. */
    fun finishIfOver(): Boolean {
        if (!l.mornLive || Time.now() in l.mornStart until l.mornUntil) return false
        l.mornLive = false
        // Not when the clock was moved back, and not long after.
        if (Time.now() - l.mornUntil in 0 until 12 * 60 * MIN) {
            // One reward a day, also when the lock ran twice.
            if (l.mornCount <= 1) Progress.award(XP)
            Progress.log("morning", "Morning lock done")
            l.mornDoneDays = (l.mornDoneDays.split(",").filter { it.isNotEmpty() } + Time.today()).distinct().takeLast(10).joinToString(",")
            com.lockedin.morning.core.Social.markMorning()
        }
        return true
    }

    const val XP = 10
    const val BONUS_MIN = 5

    /** The barcode scanner belongs to Google Play services. It may open until this time. */
    @Volatile var scanUntil = 0L

    /** You proved that you are up: the lock ends now and counts as done. */
    fun proved() { if (holding()) { Progress.log("morning", "You proved you are up"); l.mornUntil = Time.now() } }

    /** The whole morning routine is done: [BONUS_MIN] minutes less, once per lock. */
    fun routineDone(): Boolean {
        if (!holding() || l.mornBonusFor == l.mornStart) return false
        l.mornBonusFor = l.mornStart
        l.mornUntil = maxOf(Time.now(), l.mornUntil - BONUS_MIN * MIN)
        return true
    }

    /** Emergency exit, or the lock screen does not open. */
    fun stop() {
        if (!l.mornLive) return
        l.mornLive = false
        l.mornUntil = 0L
        l.mornExitDay = Time.today()
    }

    fun nextAlarm(): Long = l.mornNext.takeIf { it in Time.now()..until() } ?: 0L

    /** The emergency number where the phone is now. 112 works on most mobile networks. */
    fun emergencyNumber(country: String): String = when (country.lowercase()) {
        "au" -> "000"
        "nz" -> "111"
        "gb" -> "999"
        "us", "ca", "mx", "ph" -> "911"
        "jp" -> "119"
        else -> "112"
    }
}
