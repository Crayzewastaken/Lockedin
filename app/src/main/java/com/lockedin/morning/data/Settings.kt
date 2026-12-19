package com.lockedin.morning.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/**
 * Key/value storage on top of SharedPreferences. The property name is the key.
 * [changes] ticks on every write, so Compose screens can re-read values.
 */
abstract class KvStore(ctx: Context, file: String) {
    val sp: SharedPreferences = ctx.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)
    private val _changes = MutableStateFlow(0)
    val changes: StateFlow<Int> = _changes
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> _changes.value++ }

    init {
        // SharedPreferences keeps listeners only weakly. Hold a strong reference here,
        // or the listener can be garbage-collected and screens stop updating.
        HELD.add(listener)
        sp.registerOnSharedPreferenceChangeListener(listener)
    }

    /** Tells observers that a value changed (also covers writes made from any thread). */
    protected fun touched() { _changes.value = _changes.value + 1 }

    private companion object {
        val HELD = java.util.Collections.synchronizedList(mutableListOf<SharedPreferences.OnSharedPreferenceChangeListener>())
    }

    protected fun str(def: String) = object : ReadWriteProperty<Any?, String> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getString(property.name, def) ?: def
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: String) { sp.edit().putString(property.name, value).apply(); touched() }
    }

    protected fun int(def: Int) = object : ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getInt(property.name, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) { sp.edit().putInt(property.name, value).apply(); touched() }
    }

    protected fun long(def: Long) = object : ReadWriteProperty<Any?, Long> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getLong(property.name, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Long) { sp.edit().putLong(property.name, value).apply(); touched() }
    }

    protected fun bool(def: Boolean) = object : ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>) = sp.getBoolean(property.name, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) { sp.edit().putBoolean(property.name, value).apply(); touched() }
    }

    protected fun strSet(def: String) = object : ReadWriteProperty<Any?, Set<String>> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Set<String> =
            (sp.getString(property.name, def) ?: def).split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Set<String>) {
            sp.edit().putString(property.name, value.joinToString(",")).apply()
            touched()
        }
    }
}

/** Everything you can change in Settings. */
class Settings(ctx: Context) : KvStore(ctx, "settings") {
    // ---------- General
    var onboarded by bool(false)
    /** The build whose "What's new" popup was last closed. 0 = never. */
    var seenBuild by int(0)

    // Pro (see core/Pro.kt). proUntil: 0 = none, Long.MAX_VALUE = lifetime.
    var proKey by str("")
    var proKind by str("")
    var proUntil by long(0L)
    var proChecked by long(0L)
    /** Signed licence token from li-license (LIP1.payload.signature). Pro is on only with a valid one. */
    var proToken by str("")
    /** When the user last opened a Stripe checkout; the app looks for the purchase for 3 days. */
    var proBuyAt by long(0L)
    var cloudBackupAt by long(0L)
    /** Off after "Delete my server data", so that the daily backup does not upload it again. */
    var cloudBackupOn by bool(true)
    /** "solid" or "clear" (Pro). */
    var widgetStyle by str("solid")
    /** Saved learning paths (Pro): JSON list of {path, unit}. */
    var pathLibrary by str("[]")
    /** system | light | dark | black */
    var themeMode by str("system")
    /** dawn | iris | ocean | forest | sunset | rose | teal | gold | dynamic */
    var accent by str("dawn")
    var name by str("")
    /** Master switch. Off = no lesson lock, no gate, no focus blocking. */
    var enabled by bool(true)
    /** "Pause Locked In" until this time. */
    var pausedUntil by long(0L)
    /** XP per day for the daily goal (Casual 20, Regular 50, Serious 100, Intense 150). */
    var dailyXpGoal by int(50)

    /** Daily time limits: "key=minutes;key=minutes". A key is an app package or "site:host". */
    var appLimits by str("")
    /** Length of a focus session from the Quick Settings tile or the app shortcut. */
    var tileFocusMin by int(25)

    // ---------- Friends (see core/Social.kt)
    var socialOn by bool(false)
    var socialSecret by str("")
    var socialCode by str("")
    var socialId by str("")
    var socialEmoji by str("🙂")
    var socialName by str("")
    /** The ID of this app at Firebase, and what our server knows about it (see core/Push.kt). */
    var pushId by str("")
    var pushSent by str("")
    /** Tell friends with a notification when they cheer you. */
    var cheerNotify by bool(true)
    /** Once a day at most: you dropped places in your league. */
    var leagueNotify by bool(true)
    /** 9pm: a one-line recap of the day. */
    var dailyRecap by bool(true)
    var scheduleHeadsUp by bool(true)
    var focusDnd by bool(false)

    // ---------- Daily lesson (the lock)
    var lessonLock by bool(true)
    var windowStartHour by int(5)
    var windowEndHour by int(13)
    var alarmBufferMin by int(120)
    var minMinutes by int(15)
    var maxMinutes by int(30)
    var videosPerSession by int(1)
    var quizQuestions by int(6)
    var passPercent by int(70)
    var breakMinutes by int(15)
    /** Safety: the lock lets go after this many minutes of screen-on lock time. */
    var maxLockMin by int(150)
    var genres by strSet("study,educational")
    var customChannels by str("")

    // ---------- Morning lock (see guard/Morning.kt): the whole phone, for the first minutes of the day
    var morningLock by bool(false)
    var morningMin by int(20)
    var morningFromMin by int(5 * 60)
    var morningUntilMin by int(12 * 60)
    /** Apps that still open during the morning lock, for example a health app. */
    var morningAllowed by strSet("")

    /** How you can end the morning lock early: "" (you cannot) | steps | code */
    var morningProof by str("")
    /** The barcode you saved for [morningProof] = code, for example on your toothpaste. */
    var morningCode by str("")
    /** Habit ids on the morning lock screen. Empty = the first 3 habits of the day. */
    var routineHabits by strSet("")

    // ---------- Night lock (see guard/Night.kt): the whole phone, from bedtime to your alarm. Shares [morningAllowed].
    var nightLock by bool(false)
    var nightFromMin by int(22 * 60 + 30)
    var nightUntilMin by int(7 * 60)

    /** What you asked for in the setup: sleep, scroll, learn, focus, habits. */
    var helpWith by strSet("")

    // ---------- Work / school hours (no lock, no gate)
    var workEnabled by bool(false)
    var workStartMin by int(9 * 60)
    var workEndMin by int(17 * 60)
    var workWeekdaysOnly by bool(true)
    /** Days the quiet hours apply. Bit 0 = Monday … bit 6 = Sunday. -1 = not set yet (use workWeekdaysOnly). */
    var workDays by int(-1)
    fun workDayMask(): Int = if (workDays >= 0) workDays else if (workWeekdaysOnly) 0b0011111 else 0b1111111

    // ---------- Focus schedules (JSON list, see guard/Schedules.kt)
    var focusSchedules by str("[]")

    // ---------- Study mode (see guard/Study.kt)
    /** Ask for it every day, at [studyAtMin], on [studyDays] (bit 0 = Monday). */
    var studyDaily by bool(false)
    var studyMin by int(20)
    var studyDays by int(0b1111111)
    var studyAtMin by int(19 * 60)
    /** At that time the phone locks until you start. Off = only a reminder. */
    var studyLock by bool(true)
    /** silent | timer */
    var studyKind by str("silent")
    var studySubject by str("📚 Textbook")
    /** Your own subjects, one per line. */
    var studySubjects by str("")
    /** Reading plans (JSON list, see learn/Plans.kt). [studySubject] can be the key of one. */
    var studyPlans by str("[]")
    /** Exams with their chapters (JSON list, see learn/Exams.kt). [studySubject] can be the key of one. */
    var exams by str("[]")
    /** How well it hears voices: 0 = only loud ones close by, 1 = normal, 2 = also quiet ones. */
    var studySense by int(1)
    /** Seconds of quiet before the timer runs again. */
    var studyQuietSec by int(5)
    var studyBuzz by bool(true)
    var studyScreenOn by bool(true)
    /** Apps that open during study, for example a Bible or a textbook app. */
    var studyAllowed by strSet("")
    /** Notices for study invites and group rooms. */
    var studyInvites by bool(true)
    /** A break after this many minutes of study. 0 = no breaks. */
    var studyEvery by int(0)
    /** The sound during study (see guard/Noise.kt), or empty. */
    var studySound by str("")
    /** Minutes a week for each subject (JSON, see learn/Subjects.kt). */
    var subjectGoals by str("{}")
    /** Texts to learn by heart, and scores of practice tests (JSON, see learn/Texts.kt and learn/Practice.kt). */
    var texts by str("[]")
    var tests by str("[]")
    /** The timetable (JSON, see learn/Timetable.kt), and between which times the study plan of a day may be. */
    var classes by str("[]")
    var classBlock by bool(false)
    var planFrom by int(16 * 60)
    var planTo by int(21 * 60)
    /** Minutes of study a day, at most. */
    var planMost by int(120)
    var planTell by bool(true)
    /** Homework (JSON, see learn/Homework.kt). */
    var homework by str("[]")
    /** The hour at which you study best, or -1 (see learn/Hours.kt). The plan puts hard work there, if [planPeak]. */
    var bestHour by int(-1)
    var planPeak by bool(true)
    /** The topics that you explained today: the day, then the ids. */
    var explained by str("")
    /** Teach it back: lines of "score:id=best" and "day:yyyy-MM-dd=id1,id2". */
    var taught by str("")
    /** The exams that you warmed up for today: the day, then the ids. */
    var warmedUp by str("")
    /** The exams that you crammed for today: the day, then the ids. */
    var crammed by str("")
    /** The last blurt result of each exam: lines of "id=percent". */
    var blurts by str("")
    /** The exam-day kit of each exam, as JSON: {"examId": {"items": [...], "done": [...]}}. Empty = the default items, nothing ticked. */
    var kits by str("")
    /** The exam morning plan of each exam, as JSON: [{"id": examId, "s": start, "t": travel, "e": early, "r": review, "b": breakfast, "y": ready}], all in minutes. The oldest are first. */
    var mornings by str("")
    /** Spaced re-reads of exam chapters, as JSON: [{"id": examId, "c": {"Chapter 1": ["2026-12-10"]}}]. */
    var rereads by str("")
    /** Grade goal plans for exams, as JSON: [{"id": examId, "t": target, "i": [{"n": name, "w": weight, "m": mark}]}]. */
    var grades by str("")
    /** Per-exam cheat sheets, as JSON: [{"id": examId, "n": [{"t": title, "b": body, "k": kind, "p": pinned}]}]. */
    var cheatSheets by str("")
    /** The mistake notebook of each exam, as JSON: [{"id": examId, "e": [{"i": id, "t": topic, "n": note, "w": why, "d": day, "f": fixed}]}]. */
    var mistakes by str("")
    /** The past paper attempts of each exam, as JSON: {"examId": [{"d": date, "m": minutes, "s": score, "o": out of}]}. */
    var papers by str("")
    /** Read aloud: seconds to think, the speed in percent, and how many cards. */
    var listenThink by int(5)
    var listenSpeed by int(100)
    var listenMax by int(20)
    /** The last year whose review you opened. */
    var yearSeen by int(0)

    // ---------- Emergency exit strictness: hold | type | wait
    var exitMode by str("hold")
    var exitWaitMin by int(10)

    // ---------- Learning path (see learn/Paths.kt): JSON of the chosen path, and the next unit
    var pathJson by str("")
    var pathUnit by int(0)

    // ---------- Grow (see learn/Grow.kt): the current goal and the experiments, as JSON
    var goalJson by str("")
    var experimentsJson by str("[]")
    /** The day you last used an idea from a lesson, and the day you last did a breathing session. */
    var ideaDay by str("")
    var calmDay by str("")
    /** Calm (see learn/Calm.kt): JSON of the daily stress check-ins, day to 1..5. Stays on the phone. */
    var stress by str("")

    // ---------- Weekly report notification
    var weeklyReport by bool(true)
    var eveningReminder by bool(true)
    /** Pocket cards: one due card in a notification every few hours in the day. */
    var pocketCards by bool(false)
    var pocketHours by int(3)
    /** Review: type the answer of a flashcard before you see it. */
    var typeAnswers by bool(false)

    // ---------- Mindful gate (distracting apps)
    var gateEnabled by bool(true)
    var gatedApps by strSet(DEFAULT_GATED)
    /** Breathing pause length for the first open of the day. */
    var gateBaseSec by int(8)
    /** Each extra open today adds this many seconds (max 30 s). */
    var gateGrowSec by int(3)
    /** Screen-time bank: free minutes you start each day with. */
    var bankFreeMin by int(20)
    /** Use the bank (opening a gated app spends earned minutes). Off = gate only. */
    var bankEnabled by bool(true)
    var earnPerLessonMin by int(30)
    var earnPerCardSec by int(60)
    /** Gate and focus also apply to these websites in Chrome, Samsung Internet, Firefox, Edge and Brave. */
    var siteBlocking by bool(true)
    var gatedSites by strSet(DEFAULT_SITES)
    var blockShorts by bool(false)
    var blockReels by bool(false)
    var grayscaleHint by bool(false)

    // ---------- Messaging during the lesson / focus
    var messagingApps by strSet(DEFAULT_MESSAGING)
    var messagingBudgetSec by int(300)

    // ---------- AI (your own keys; all optional)
    var geminiKey by str("")
    var geminiModel by str("gemini-flash-latest")
    var groqKey by str("")
    var groqModel by str("openai/gpt-oss-120b")
    var openRouterKey by str("")
    var openRouterModel by str("openrouter/free")
    var claudeKey by str("")
    var claudeModel by str("claude-haiku-5-5")
    var youtubeKey by str("")

    // ---------- Review
    var desiredRetention by int(90)
    var newCardsPerDay by int(20)

    fun isPaused() = pausedUntil > System.currentTimeMillis()

    companion object {
        const val DEFAULT_GATED =
            "com.instagram.android,com.zhiliaoapp.musically,com.ss.android.ugc.trill,com.twitter.android," +
                "com.snapchat.android,com.facebook.katana,com.reddit.frontpage"
        const val DEFAULT_SITES = "instagram.com,tiktok.com,reddit.com,x.com,twitter.com,facebook.com,youtube.com/shorts"
        const val DEFAULT_MESSAGING =
            "com.whatsapp,com.facebook.orca,com.google.android.apps.messaging,com.samsung.android.messaging," +
                "com.android.mms,org.telegram.messenger,org.thoughtcrime.securesms,com.discord"
    }
}

/** Live state of the lesson lock, focus session and gate passes. Survives app restarts. */
class LockState(ctx: Context) : KvStore(ctx, "lock") {
    /** False for an extra lesson you chose to do: it never holds the phone. */
    var locking by bool(true)
    // Lesson
    var active by bool(false)
    var day by str("")
    var phase by str("") // PICKING, VIDEO, QUIZ, EXPLAIN, DONE
    var startedAt by long(0L)
    var completedDay by str("")
    var videoId by str("")
    var videoTitle by str("")
    var videoChannel by str("")
    var videoDuration by int(0)
    var positionSec by int(0)
    var watchedSec by int(0)
    var videosDone by int(0)
    var pickError by str("")
    var lockedSec by int(0)
    var breakUsedMin by int(0)
    var breakUntil by long(0L)
    var msgUsedSec by int(0)
    var quizJson by str("")
    var quizRound by int(0)

    // Morning lock. *Day values are dates ("yyyy-MM-dd").
    var mornStart by long(0L)
    var mornUntil by long(0L)
    /** A lock started and its end was not handled yet. */
    var mornLive by bool(false)
    var mornDay by str("")
    var mornWaitDay by str("")
    var mornExitDay by str("")
    var mornCountDay by str("")
    var mornCount by int(0)
    /** The next alarm, and the last one that rang, with the clock app that set them. */
    var mornNext by long(0L)
    var mornNextPkg by str("")
    var mornRang by long(0L)
    var mornAlarmPkg by str("")
    /** Phone use since the last lock ended. */
    var mornUsedSec by int(0)
    var mornLastUse by long(0L)

    /** The [mornStart] of the lock that already got the routine bonus. */
    var mornBonusFor by long(0L)
    /** The last days with a finished morning lock, newest last, for challenges with friends. */
    var mornDoneDays by str("")

    // Night lock
    var nightLive by bool(false)
    var nightSkipUntil by long(0L)
    var nightLooks by int(0)

    // Study mode: the session, and what is done today
    var studyOn by bool(false)
    var studyKind by str("")
    var studySubject by str("")
    var studyGoalSec by int(0)
    /** The reading plan of this session (empty = none), and its place when the session began. */
    var studyPlan by str("")
    var studyPlanFrom by int(0)
    /** The exam and the chapter of this session: "id\nchapter" (empty = none). */
    var studyExam by str("")
    /** The homework of this session (its id, or empty). */
    var studyTask by str("")
    /** Time that already counts, and since when the clock runs (elapsedRealtime; 0 = it is stopped). */
    var studyAccMs by long(0L)
    var studySince by long(0L)
    var studyBoot by int(0)
    var studyStartedAt by long(0L)
    /** How often voices stopped the timer. */
    var studyStops by int(0)
    /** Minutes between breaks (0 = none), breaks so far, and when this break ends (elapsedRealtime; 0 = no break now). */
    var studyEvery by int(0)
    var studyBreaks by int(0)
    var studyBreakEnd by long(0L)
    var studyDay by str("")
    var studyDaySec by int(0)
    var studySkipDay by str("")
    var studySnoozeUntil by long(0L)
    var studySnoozeDay by str("")
    var studySnoozes by int(0)

    // Study with a friend (see guard/Together.kt)
    /** The session with a friend (JSON of Social.Room; empty = none), and how mine ended: "", "done" or "left". */
    var studyWith by str("")
    var studyWithEnd by str("")
    var studyWithSec by int(0)
    var studyWithEndAt by long(0L)
    /** The newest session that I started, and the news that I got a notice for. */
    var roomLast by long(0L)
    var roomNews by str("")
    /** Fixed times with friends (JSON, see guard/Dates.kt), and days that I did but did not send yet: "id:day,...". */
    var studyDates by str("[]")
    var dateMarks by str("")

    // Focus
    var focusUntil by long(0L)
    var focusStartedAt by long(0L)
    var focusMinutes by int(0)

    /** Strict "wait" exit: when the wait ends (0 = not started). */
    var exitWaitUntil by long(0L)
    /** You used the emergency exit during a focus schedule: it stays off until this time. */
    var scheduleSkipUntil by long(0L)
    /** After an emergency exit on the daily-limit screen: that app is allowed until this time. */
    /** Optional "what are you working on" for the current focus session. */
    var focusTask by str("")
    var limitPass by str("")
    var limitPassUntil by long(0L)

    // Gate: an app you let through, and until when.
    var passApp by str("")
    var passUntil by long(0L)
    var passStartedAt by long(0L)
}
