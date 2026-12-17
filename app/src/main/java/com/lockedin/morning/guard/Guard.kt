package com.lockedin.morning.guard

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.lock.LockActivity

/**
 * Rules for when the phone is locked to a lesson, when a focus session blocks apps, and
 * when a distracting app gets the mindful gate. [GuardService] calls these; the lock
 * screens call them too.
 */
object Guard {
    const val SCREEN_LESSON = "lesson"
    const val SCREEN_GATE = "gate"
    const val SCREEN_TIMES_UP = "timesup"
    const val SCREEN_FOCUS = "focus"
    const val SCREEN_LIMIT = "limit"
    const val SCREEN_MORNING = "morning"
    const val SCREEN_NIGHT = "night"
    const val SCREEN_STUDY = "study"

    const val PHASE_PICKING = "PICKING"
    const val PHASE_VIDEO = "VIDEO"
    const val PHASE_QUIZ = "QUIZ"
    const val PHASE_EXPLAIN = "EXPLAIN"

    private val s get() = App.settings
    private val l get() = App.lock

    // ------------------------------------------------------------------ lesson lock

    /**
     * Work or school hours: Locked In stays quiet (no lesson, no gate, no Shorts/Reels blocking, no reminders).
     * The range can run past midnight (for example 10pm to 6am). The day that counts is the day the range started.
     */
    fun inWorkHours(): Boolean = s.workEnabled && Schedules.inRange(s.workStartMin, s.workEndMin, s.workDayMask())

    /** An alarm is due soon: you're probably not up yet, so don't start the lesson. */
    fun alarmSoon(ctx: Context): Boolean {
        val next = ctx.getSystemService(AlarmManager::class.java)?.nextAlarmClock ?: return false
        val diff = next.triggerTime - System.currentTimeMillis()
        return diff > 0 && diff <= s.alarmBufferMin * 60_000L
    }

    fun lessonActive(): Boolean = l.active

    fun shouldStartLesson(ctx: Context): Boolean {
        finishIfStale()
        if (!s.enabled || !s.lessonLock || !s.onboarded || s.isPaused() || l.active) return false
        if (l.completedDay == Time.today()) return false
        // The morning lock goes first, and its "are you up?" check counts for the lesson too.
        if (Morning.holding() || Morning.waiting() || Night.holding() || Study.on()) return false
        val h = Time.hour()
        if (h < s.windowStartHour || h >= s.windowEndHour) return false
        if (alarmSoon(ctx) || inWorkHours()) return false
        return true
    }

    /** Start a lesson now (from the morning unlock, or "Start lesson" on the Today screen). */
    fun startLesson(ctx: Context, open: Boolean = true, locking: Boolean = true) {
        if (!l.active) {
            l.locking = locking
            l.active = true
            l.day = Time.today()
            l.phase = PHASE_PICKING
            l.startedAt = Time.now()
            l.videoId = ""; l.videoTitle = ""; l.videoChannel = ""; l.videoDuration = 0
            l.positionSec = 0; l.watchedSec = 0; l.videosDone = 0; l.pickError = ""
            l.lockedSec = 0; l.breakUsedMin = 0; l.breakUntil = 0L; l.msgUsedSec = 0
            l.quizJson = ""; l.quizRound = 0
        }
        if (open) open(ctx, SCREEN_LESSON)
    }

    /** Ends the lesson (passed, exit, or a safety net). */
    fun finishLesson(result: String, detail: String = "") {
        if (!l.active) return
        l.active = false
        l.completedDay = l.day.ifEmpty { Time.today() }
        l.phase = ""
        l.breakUntil = 0L
        Progress.log(if (result.startsWith("Passed")) "lesson_end" else "lesson_exit", result, detail)
        com.lockedin.morning.ui.widget.Widget.refreshSoon()
    }

    private fun finishIfStale() {
        if (l.active && l.day.isNotEmpty() && l.day != Time.today()) finishLesson("Missed (never finished)")
    }

    fun onBreak(): Boolean = l.breakUntil > Time.now()
    fun breakMinutesLeft(): Int = (s.breakMinutes - l.breakUsedMin).coerceAtLeast(0)

    fun startBreak(min: Int): Boolean {
        if (min <= 0 || min > breakMinutesLeft()) return false
        l.breakUsedMin = l.breakUsedMin + min
        l.breakUntil = Time.now() + min * 60_000L
        return true
    }

    fun overTimeLimit(): Boolean = s.maxLockMin > 0 && l.lockedSec >= s.maxLockMin * 60

    /** Is the lesson currently holding the phone? */
    fun lessonHolding(): Boolean = l.active && l.locking && s.enabled && s.lessonLock && !s.isPaused() && !inWorkHours() && !onBreak()

    // ------------------------------------------------------------------ focus

    fun focusActive(): Boolean = l.focusUntil > Time.now()

    /** A focus schedule that is on now (ignored while paused). You chose it, so it runs in quiet hours too. */
    fun scheduleActive(): FocusSchedule? = if (s.enabled && !s.isPaused() && l.scheduleSkipUntil <= Time.now()) Schedules.activeNow() else null

    /** Distracting apps and sites are blocked: a focus session or a focus schedule. */
    fun blockingFocus(): Boolean = focusActive() || scheduleActive() != null

    /** When the current block ends (the later of the session and the schedule). */
    fun blockEndsAt(): Long = maxOf(if (focusActive()) l.focusUntil else 0L, scheduleActive()?.let { Schedules.endsAt(it) } ?: 0L)
    fun focusLeftSec(): Int = ((l.focusUntil - Time.now()) / 1000).toInt().coerceAtLeast(0)

    fun startFocus(minutes: Int) {
        l.focusStartedAt = Time.now()
        l.focusMinutes = minutes
        l.focusUntil = Time.now() + minutes * 60_000L
        Progress.log("focus", "Focus started: $minutes min", l.focusTask)
        Dnd.on()
    }

    /** Ends focus. Full minutes count either way; finishing gives a bonus. */
    fun endFocus(completed: Boolean, alert: Boolean = true) {
        if (l.focusStartedAt == 0L) return
        if (!completed && alert) com.lockedin.morning.core.Social.alertPartner("ended a focus session early")
        val mins = ((minOf(Time.now(), l.focusUntil) - l.focusStartedAt) / 60_000L).toInt().coerceAtLeast(0)
        val xp = mins / 5 + if (completed) 10 else 0
        Progress.bump { it.copy(focusMin = it.focusMin + mins, xp = it.xp + xp) }
        Progress.log("focus", if (completed) "Focus done: $mins min (+$xp XP)" else "Focus ended early: $mins min")
        if (completed) {
            com.lockedin.morning.core.Haptics.tick(App.ctx)
            com.lockedin.morning.core.ReminderWorker.notify(App.ctx, "✅ Focus done: $mins min",
                if (l.focusTask.isNotBlank()) "${l.focusTask} · +$xp XP" else "+$xp XP. Take a short break.", id = 17)
        }
        l.focusUntil = 0L
        l.focusStartedAt = 0L
        l.focusTask = ""
        Dnd.off()
    }

    // ------------------------------------------------------------------ daily limits

    /** Minutes a day per app or site key. */
    fun limits(): Map<String, Int> = s.appLimits.split(";").mapNotNull {
        val i = it.lastIndexOf('='); if (i <= 0) null else it.substring(0, i) to (it.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
    }.filter { it.second > 0 }.toMap()

    fun setLimit(key: String, minutes: Int) {
        val m = limits().toMutableMap()
        if (minutes <= 0) m.remove(key) else m[key] = minutes
        s.appLimits = m.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    // ------------------------------------------------------------------ gate

    fun isGated(pkg: String): Boolean = s.enabled && s.gateEnabled && !s.isPaused() && pkg in s.gatedApps && !inWorkHours()

    /** Websites use keys like "site:reddit.com" in place of a package name. */
    const val SITE = "site:"
    fun isSite(key: String) = key.startsWith(SITE)

    /** The gated site entry that [url] belongs to, or null. [url] is what the browser's address bar shows. */
    fun siteFor(url: String): String? {
        if (!s.siteBlocking) return null
        val u = url.trim().lowercase().substringAfter("://").removePrefix("www.").removePrefix("m.").removePrefix("mobile.")
        if (u.isEmpty() || u.contains(' ')) return null
        val host = u.substringBefore('/').substringBefore('?').substringBefore(':')
        if (!host.contains('.')) return null
        return s.gatedSites.firstOrNull { site ->
            val sHost = site.substringBefore('/')
            val hostOk = host == sHost || host.endsWith(".$sHost")
            if (!site.contains('/')) hostOk else hostOk && u.substringAfter(host).startsWith("/" + site.substringAfter('/'))
        }
    }

    fun isGatedSite(): Boolean = s.enabled && s.gateEnabled && !s.isPaused() && !inWorkHours()

    fun hasPass(pkg: String): Boolean = l.passApp == pkg && l.passUntil > Time.now()

    fun grantPass(pkg: String, minutes: Int) {
        l.passApp = pkg
        l.passStartedAt = Time.now()
        l.passUntil = Time.now() + minutes * 60_000L
    }

    fun endPass() {
        l.passUntil = 0L
        l.passApp = ""
    }

    /** Breathing pause length: grows with each open today (max 30 s). */
    fun pauseSeconds(opensToday: Int): Int = (s.gateBaseSec + s.gateGrowSec * opensToday.coerceAtLeast(0)).coerceIn(3, 30)

    // ------------------------------------------------------------------ exits and pausing

    /** The always-available emergency exit. Ends the lesson / focus / gate, optionally pauses. */
    fun emergencyExit(reason: String, pauseHours: Int) {
        Progress.bump { it.copy(exits = it.exits + 1) }
        if (pauseHours > 0) pause(pauseHours)
        com.lockedin.morning.core.Social.alertPartner("used the emergency exit")
        Morning.stop()
        Night.stop()
        Study.stop()
        if (l.active) finishLesson("Emergency exit", reason)
        if (focusActive()) endFocus(false, alert = false)
        scheduleActive()?.let { l.scheduleSkipUntil = Schedules.endsAt(it) }
        l.exitWaitUntil = 0L
        Progress.log("exit", "Emergency exit", reason + if (pauseHours > 0) " · paused ${pauseHours}h" else "")
    }

    fun pause(hours: Int) {
        Night.stop()
        Study.stop()
        s.pausedUntil = Time.now() + hours * 3_600_000L
        Morning.stop()
        if (l.active) finishLesson("Paused", "Paused for ${hours}h")
    }

    fun resume() { s.pausedUntil = 0L }

    // ------------------------------------------------------------------ opening the lock screen

    fun open(ctx: Context, screen: String, pkg: String = "", msg: String? = null) {
        val i = Intent(ctx, LockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra(LockActivity.EXTRA_SCREEN, screen)
            .putExtra(LockActivity.EXTRA_PKG, pkg)
        if (msg != null) i.putExtra(LockActivity.EXTRA_MSG, msg)
        try { ctx.startActivity(i) } catch (_: Exception) {}
    }

    fun goHome(ctx: Context) {
        try {
            ctx.startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {}
    }

    fun appName(ctx: Context, pkg: String): String = if (isSite(pkg)) pkg.removePrefix(SITE) else when (pkg) {
        "com.instagram.android" -> "Instagram"
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill" -> "TikTok"
        "com.twitter.android" -> "X"
        "com.google.android.youtube" -> "YouTube"
        else -> try {
            val pm = ctx.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
        } catch (_: Exception) { pkg.substringAfterLast('.') }
    }
}
