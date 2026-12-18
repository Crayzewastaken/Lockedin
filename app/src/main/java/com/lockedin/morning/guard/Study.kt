package com.lockedin.morning.guard

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings.Global
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.ReminderWorker
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Homework
import com.lockedin.morning.learn.Plans
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.lock.LockActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Stops the timer at once when there are voices, and starts it again after [waitMs] of quiet. */
class QuietGate(private val waitMs: Long) {
    var open = false
        private set
    private var lastVoice = Long.MIN_VALUE / 2

    fun feed(voice: Boolean, t: Long): Boolean {
        if (voice) { lastVoice = t; open = false } else if (t - lastVoice >= waitMs) open = true
        return open
    }

    /** Milliseconds of quiet that are still needed. */
    fun waitLeft(t: Long): Long = if (open) 0 else (waitMs - (t - lastVoice)).coerceIn(0, waitMs)
}

/**
 * Study mode: put the phone down and study from a book. The whole phone is locked while the timer runs.
 *  - Silent study: the timer runs only while the room is quiet. [StudyService] listens for voices.
 *  - Plain timer: you pause it and start it again yourself.
 * With "Study every day", the phone asks for it at the time you chose, until the minutes of the day are done.
 */
object Study {
    const val SILENT = "silent"
    const val TIMER = "timer"
    const val SNOOZE_MIN = 10
    const val SNOOZES = 3
    private const val MIN = 60_000L
    /** A session ends by itself this long after its full time, for example when a TV plays all evening. */
    private const val EXTRA = 180 * MIN
    private const val ID_BREAK = 29
    /** Minutes of study before each break. The break is a fifth of that. */
    val EVERY = listOf(15, 25, 50)
    fun breakMin(every: Int) = every / 5

    val SUBJECTS = listOf("📖 Bible", "📚 Textbook", "📝 Homework", "🗣️ Language", "📕 Reading")

    private val s get() = App.settings
    private val l get() = App.lock
    private val ui by lazy { Handler(Looper.getMainLooper()) }
    private val alarm = Runnable { tick() }

    enum class Mic { STARTING, QUIET, VOICE, WAITING, BLOCKED, BREAK }
    data class Live(val mic: Mic = Mic.STARTING, val loud: Float = 0f, val backIn: Int = 0)
    /** What the microphone hears now. */
    val live = MutableStateFlow(Live())

    /** The home screen widget asked for a start. The Study page does it. */
    val wantStart = MutableStateFlow(false)

    /** Minutes that another page chose for the Study page. 0 = none. */
    val wantMin = MutableStateFlow(0)

    /** The permission question may open on top of the lock until this time. */
    @Volatile var askUntil = 0L

    /** The words for a subject. For a reading plan, the next part: "📖 John 3". A plan that is finished or gone gives the plain subject. */
    fun label(subject: String): String {
        if (subject.startsWith("exam:")) return Exams.byKey(subject)?.label() ?: SUBJECTS[1]
        if (subject.startsWith("task:")) return Homework.byKey(subject)?.label() ?: SUBJECTS[2]
        if (!subject.startsWith("plan:")) return subject
        val p = Plans.byKey(subject) ?: return SUBJECTS[1]
        return if (p.done) (if (p.kind == Plans.BIBLE) SUBJECTS[0] else "${p.emoji} ${p.title}") else "${p.emoji} ${p.next()}"
    }

    // ------------------------------------------------------------------ the timer

    fun on() = l.studyOn
    fun silent() = l.studyKind == SILENT
    private fun boot() = Global.getInt(App.ctx.contentResolver, Global.BOOT_COUNT, 0)

    /** The clock is running now. After a restart of the phone or of the service, it is not. */
    fun running() = l.studyOn && l.studySince > 0 && l.studyBoot == boot() && (!silent() || StudyService.running)

    fun elapsedMs(): Long = l.studyAccMs + if (running()) (SystemClock.elapsedRealtime() - l.studySince).coerceAtLeast(0) else 0L
    fun leftSec(): Int = ((l.studyGoalSec * 1000L - elapsedMs() + 999) / 1000).toInt().coerceAtLeast(0)

    /** Silent study must start from an open screen, or Android does not give the microphone. */
    @Synchronized fun start(ctx: Context, kind: String, subject: String, sec: Int, room: com.lockedin.morning.core.Social.Room? = null) {
        if (l.studyOn) return
        l.studyKind = kind
        val plan = Plans.byKey(subject)?.takeIf { !it.done }
        l.studyPlan = plan?.id ?: ""
        l.studyPlanFrom = plan?.pos ?: 0
        l.studyExam = Exams.byKey(subject)?.let { e -> e.open.firstOrNull()?.let { "${e.id}\n${it.name}" } } ?: ""
        l.studyTask = Homework.byKey(subject)?.id ?: ""
        l.studySubject = label(subject)
        l.studyGoalSec = sec.coerceAtLeast(60)
        l.studyAccMs = 0L
        l.studySince = 0L
        l.studyStops = 0
        // With others, each phone would have its breaks at another time.
        l.studyEvery = if (room == null) s.studyEvery else 0
        l.studyBreaks = 0
        l.studyBreakEnd = 0L
        l.studyStartedAt = Time.now()
        l.studyOn = true
        Together.begin(room)
        live.value = Live()
        Progress.log("study", "Study started: ${sec / 60} min", l.studySubject)
        Dnd.on()
        if (kind == SILENT) StudyService.start(ctx) else resume()
        com.lockedin.morning.ui.widget.Widget.refreshSoon()
        Guard.open(ctx, Guard.SCREEN_STUDY)
    }

    @Synchronized fun resume() {
        if (!l.studyOn || running() || onBreak()) return
        l.studyBreakEnd = 0L
        l.studyBoot = boot()
        l.studySince = SystemClock.elapsedRealtime()
        if (!silent()) awake(true)
        ui.removeCallbacks(alarm)
        ui.postDelayed(alarm, minOf(leftSec() * 1000L, toBreakMs() ?: Long.MAX_VALUE).coerceAtLeast(0) + 200)
        Together.poke()
        Sounds.sync()
    }

    /** Stops the clock and keeps the time so far. */
    @Synchronized fun hold(voices: Boolean = false) {
        val was = running()
        l.studyAccMs = elapsedMs()
        l.studySince = 0L
        if (was && voices) l.studyStops = l.studyStops + 1
        ui.removeCallbacks(alarm)
        awake(false)
        if (was) { Together.poke(); Sounds.sync() }
    }

    /** Saves the time so far, so that a crash loses only seconds. */
    @Synchronized fun save() {
        if (!running()) return
        val now = SystemClock.elapsedRealtime()
        l.studyAccMs = l.studyAccMs + (now - l.studySince).coerceAtLeast(0)
        l.studySince = now
    }

    /** Ends the session when its time is over. Called often, from more than one place. */
    @Synchronized fun tick() {
        if (!l.studyOn) return
        Together.keep()
        if (elapsedMs() >= l.studyGoalSec * 1000L) finish(true)
        else if (running() && toBreakMs().let { it != null && it <= 0 }) startBreak()
        else if (l.studyBreakEnd > 0 && !onBreak()) endBreak(true)
        else if (Time.now() - l.studyStartedAt !in 0..l.studyGoalSec * 1000L + EXTRA) stop()
    }

    // ------------------------------------------------------------------ breaks

    /** Study time until the next break, or null when no break comes. A break just before the end makes no sense. */
    fun toBreakMs(): Long? = nextBreakMs(l.studyEvery, l.studyBreaks, l.studyGoalSec * 1000L)?.let { it - elapsedMs() }
    fun nextBreakMs(every: Int, had: Int, goalMs: Long): Long? = if (every <= 0) null else ((had + 1) * every * MIN).takeIf { goalMs - it >= 2 * MIN }
    /** How many breaks a session of [min] minutes has. */
    fun breaksIn(min: Int, every: Int): Int = generateSequence(0) { it + 1 }.first { nextBreakMs(every, it, min * MIN) == null }

    fun onBreak() = l.studyOn && l.studyBreakEnd > 0 && l.studyBoot == boot() && SystemClock.elapsedRealtime() < l.studyBreakEnd
    fun breakLeftSec() = ((l.studyBreakEnd - SystemClock.elapsedRealtime() + 999) / 1000).toInt().coerceAtLeast(0)

    @Synchronized private fun startBreak() {
        hold()
        val min = breakMin(l.studyEvery)
        l.studyBreaks = l.studyBreaks + 1
        l.studyBreakEnd = SystemClock.elapsedRealtime() + min * MIN
        if (!silent()) awake(true, min * MIN)
        ui.postDelayed(alarm, min * MIN + 200)
        ReminderWorker.notify(App.ctx, "☕ Break: $min min", "Stand up, drink water and look far away.", open = "study", id = ID_BREAK)
    }

    /** The break is over: the plain timer runs, and silent study waits for quiet. */
    @Synchronized fun endBreak(tell: Boolean = false) {
        if (l.studyBreakEnd == 0L) return
        l.studyBreakEnd = 0L
        if (!silent()) resume()
        if (tell) ReminderWorker.notify(App.ctx, "📖 Back to study", "${Time.clock(leftSec())} left, ${l.studySubject}", open = "study", id = ID_BREAK)
        else App.ctx.getSystemService(android.app.NotificationManager::class.java)?.cancel(ID_BREAK)
    }

    @Synchronized fun finish(done: Boolean) {
        if (!l.studyOn) return
        hold()
        l.studyBreakEnd = 0L
        App.ctx.getSystemService(android.app.NotificationManager::class.java)?.cancel(ID_BREAK)
        val sec = (l.studyAccMs / 1000).toInt().coerceAtMost(l.studyGoalSec)
        Together.end(done, sec)
        l.studyOn = false
        Sounds.sync()
        StudyService.stop(App.ctx)
        Dnd.off()
        com.lockedin.morning.ui.widget.Widget.refreshSoon()
        val day = Time.today()
        l.studyDaySec = todaySec() + sec
        l.studyDay = day
        val mins = sec / 60
        val xp = mins / 2 + if (done) 10 else 0
        val reached = if (s.studyDaily) l.studyDaySec >= s.studyMin * 60 else done
        // You can correct the place on the "done" screen.
        if (done) Plans.byId(l.studyPlan)?.let { Plans.setPlace(it.id, it.end(l.studyPlanFrom)) }
        val row = StudySession(day = day, t = Time.now(), subject = l.studySubject, kind = l.studyKind, sec = sec, stops = l.studyStops, reached = reached)
        if (done || sec >= 60) {
            App.scope.launch { App.db.study().insert(row) }
            if (l.studyTask.isNotEmpty()) Homework.add(l.studyTask, mins)
            Progress.bump { it.copy(focusMin = it.focusMin + mins, xp = it.xp + xp) }
        }
        Progress.log("study", if (done) "Study done: $mins min (+$xp XP)" else "Study ended early: $mins min", l.studySubject)
        if (done) {
            Dates.studied(l.studyDaySec)
            Haptics.tick(App.ctx)
            ReminderWorker.notify(App.ctx, "✅ Study done: $mins min", "${l.studySubject}, +$xp XP", open = "study", id = 22)
            LockActivity.current?.onStudyDone(row, xp)
        }
    }

    /** Emergency exit, pause, or the lock screen does not open. The minutes so far stay. */
    fun stop() {
        val was = l.studyOn
        val asked = due()
        if (!was && !asked) return
        if (was) finish(false)
        // A session before the time of day does not cancel today's study.
        if (asked || today()) l.studySkipDay = Time.today()
    }

    /** Silent study goes on as a plain timer, for a place that is never quiet. */
    @Synchronized fun toPlain() {
        if (!l.studyOn || !silent()) return
        hold()
        l.studyKind = TIMER
        StudyService.stop(App.ctx)
        resume()
    }

    private var lock: PowerManager.WakeLock? = null
    private fun awake(on: Boolean, ms: Long = leftSec() * 1000L) {
        val w = lock ?: App.ctx.getSystemService(PowerManager::class.java)?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lockedin:study")
            ?.apply { setReferenceCounted(false) }?.also { lock = it } ?: return
        if (on) w.acquire(ms + 10_000) else if (w.isHeld) w.release()
    }

    // ------------------------------------------------------------------ every day

    /** Finished seconds today, without the session that runs now. */
    fun todaySec(): Int = if (l.studyDay == Time.today()) l.studyDaySec else 0
    /** What is left of today's minutes. */
    fun remainingSec(): Int = (s.studyMin * 60 - todaySec()).coerceAtLeast(0)

    private fun ready() = s.enabled && s.onboarded && !s.isPaused()

    fun wantedAt(daily: Boolean, days: Int, dow: Int, minute: Int, at: Int, left: Int) =
        daily && (days and (1 shl dow)) != 0 && minute >= at && left > 0

    private fun today(minute: Int = Time.minuteOfDay()) =
        wantedAt(s.studyDaily, s.studyDays, Time.todayDate().dayOfWeek.value - 1, minute, s.studyAtMin, remainingSec())

    /** It is time for today's study, and you have not done it. */
    fun wanted(): Boolean = ready() && !l.studyOn && l.studySkipDay != Time.today() && l.studySnoozeUntil <= Time.now() && today() &&
        !Guard.inWorkHours() && !Guard.lessonHolding() && !Morning.holding() && !Night.holding()

    /** The same, and it locks the phone until you start. */
    fun due() = s.studyLock && wanted()

    /** The whole phone is locked to this. */
    fun holding() = ready() && (l.studyOn || due())

    fun snoozesLeft() = if (l.studySnoozeDay == Time.today()) (SNOOZES - l.studySnoozes).coerceAtLeast(0) else SNOOZES
    fun snooze() {
        if (snoozesLeft() == 0) return
        l.studySnoozes = if (l.studySnoozeDay == Time.today()) l.studySnoozes + 1 else 1
        l.studySnoozeDay = Time.today()
        l.studySnoozeUntil = Time.now() + SNOOZE_MIN * MIN
    }

    /** Minutes until today's study, if it is 1..[within]. */
    fun startsIn(within: Int = 15): Int? {
        if (!ready() || l.studyOn || l.studySkipDay == Time.today() || !today(1440)) return null
        return (s.studyAtMin - Time.minuteOfDay()).takeIf { it in 1..within }
    }

    /** If today's time is already over, the first day is tomorrow. So a setting never locks you out at once. */
    private fun skipIfPast() { l.studySkipDay = if (Time.minuteOfDay() >= s.studyAtMin) Time.today() else "" }
    fun setDaily(on: Boolean) { s.studyDaily = on; if (on) skipIfPast() }
    fun setAt(min: Int) { s.studyAtMin = min; skipIfPast() }

    /** Days in a row with the study done. Days that are not study days do not break it. Today counts only when it is done. */
    fun streak(reached: Set<String>, today: java.time.LocalDate, days: Int): Int {
        var n = 0
        var d = today
        if (Time.format(d) !in reached) d = d.minusDays(1)
        repeat(400) {
            if (Time.format(d) in reached) n++
            else if ((days and (1 shl (d.dayOfWeek.value - 1))) != 0) return n
            d = d.minusDays(1)
        }
        return n
    }
}
