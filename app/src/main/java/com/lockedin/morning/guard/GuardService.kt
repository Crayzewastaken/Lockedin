package com.lockedin.morning.guard

import android.accessibilityservice.AccessibilityService
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.telecom.TelecomManager
import android.widget.Toast
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.AppTime
import com.lockedin.morning.data.Genres
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.learn.YouTube
import com.lockedin.morning.ui.lock.LockActivity
import kotlinx.coroutines.launch

/**
 * The always-running part (an Accessibility Service, so Android keeps it alive). It:
 *  - locks the whole phone for the first minutes of the day, if you turn that on (see Morning)
 *  - locks the whole phone from bedtime to your alarm, if you turn that on (see Night)
 *  - asks for your daily study, and keeps the phone locked while you study (see Study)
 *  - starts the daily lesson on your first unlock in the time window
 *  - keeps you in the lesson (calls, alarms and a little messaging time are always allowed)
 *  - shows the mindful gate before distracting apps, and counts the time you spend there
 *  - blocks distracting apps during a focus session, and optionally YouTube Shorts / Reels
 *  - lets go by itself if something goes wrong (time limit, lock screen failing to open)
 */
class GuardService : AccessibilityService() {

    companion object {
        @Volatile var instance: GuardService? = null
        fun isRunning() = instance != null

        private const val CHANNEL = "guard"
        private const val NOTIF_TIMER = 7

        private val ALWAYS_ALLOWED = setOf(
            "com.android.phone", "com.android.server.telecom", "com.android.emergency", "com.google.android.apps.safetyhub",
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
        )

        /** Places you could switch the app off from. Blocked while the lesson holds the phone. */
        private val TAMPER = setOf(
            "com.android.settings", "com.samsung.android.settings", "com.google.android.packageinstaller",
            "com.android.packageinstaller", "com.google.android.permissioncontroller", "com.android.permissioncontroller",
            "com.samsung.android.lool", "com.android.vending",
        )

        /** Address-bar view IDs, so the gate and focus also work for websites. */
        private val BROWSERS = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text", "com.sec.android.app.sbrowser:id/custom_tab_toolbar_url_bar_text"),
            "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view", "org.mozilla.firefox:id/url_bar_title"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
        )

        private val SHORTS_IDS = listOf("com.google.android.youtube:id/reel_recycler", "com.google.android.youtube:id/reel_player_page_container")
        private val REELS_IDS = listOf("com.instagram.android:id/clips_viewer_view_pager", "com.instagram.android:id/clips_viewer_container")
    }

    private val ui = Handler(Looper.getMainLooper())
    private var currentPkg = ""
    /** The gated site open in the browser right now ("reddit.com"), or null. */
    private var currentSite: String? = null
    private var imePkgs: Set<String> = emptySet()
    private var registered = false
    private var lastTick = 0L
    private var lastBounce = 0L
    private val bounceTimes = ArrayDeque<Long>()
    private var lockAcc = 0.0
    private var gateShownFor = ""
    private var gateShownAt = 0L
    private var lastShortsCheck = 0L
    private var notifShown = 0L

    // Distracting-app time is buffered and saved every ~15 s.
    private val pendingSec = HashMap<String, Double>()
    private val pendingOpens = HashMap<String, Int>()
    /** Seconds used today per app or site (for daily limits). Loaded from the database once a day. */
    private val usedToday = java.util.concurrent.ConcurrentHashMap<String, Double>()
    @Volatile private var usedDay = ""

    private fun usedSec(key: String): Double {
        val day = Time.today()
        if (usedDay != day) {
            usedDay = day
            usedToday.clear()
            App.scope.launch { App.db.appTime().sinceNow(day).filter { it.day == day }.forEach { usedToday.merge(it.pkg, it.sec.toDouble(), Double::plus) } }
        }
        return usedToday[key] ?: 0.0
    }
    private var lastFlush = 0L

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) {
            com.lockedin.morning.core.Pickups.add()
            ui.postDelayed({ onUnlock() }, 1200)
        }
    }

    /** An alarm was set, changed, or rang. */
    private val alarmReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) = Morning.observe(this@GuardService)
    }
    private var lastObserve = 0L
    private var useAcc = 0.0

    private val ticker = object : Runnable {
        override fun run() {
            try { tick() } catch (_: Exception) {}
            ui.postDelayed(this, 1000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        val f = IntentFilter(Intent.ACTION_USER_PRESENT)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(unlockReceiver, f, Context.RECEIVER_EXPORTED) else registerReceiver(unlockReceiver, f)
        val a = IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(alarmReceiver, a, Context.RECEIVER_EXPORTED) else registerReceiver(alarmReceiver, a)
        Morning.observe(this)
        registered = true
        getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Timers", NotificationManager.IMPORTANCE_LOW))
        refreshIme()
        ui.post(ticker)
        ui.postDelayed({ onUnlock() }, 2500)
    }

    override fun onDestroy() {
        instance = null
        ui.removeCallbacksAndMessages(null)
        if (registered) {
            try { unregisterReceiver(unlockReceiver) } catch (_: Exception) {}
            try { unregisterReceiver(alarmReceiver) } catch (_: Exception) {}
        }
        flush(force = true)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(e: AccessibilityEvent?) {
        if (e == null || e.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = e.packageName?.toString() ?: return
        if (ignorable(pkg)) return
        val changed = pkg != currentPkg
        currentPkg = pkg
        if (changed && pkg in App.settings.gatedApps) pendingOpens[pkg] = (pendingOpens[pkg] ?: 0) + 1
        try { enforce() } catch (_: Exception) {}
    }

    // ------------------------------------------------------------------

    private fun screenOn(): Boolean {
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        return (pm == null || pm.isInteractive) && (km == null || !km.isKeyguardLocked)
    }

    private fun onUnlock() {
        if (!screenOn()) return
        refreshIme()
        Genres.refreshAsync()
        if (!Guard.lessonActive()) YouTube.warmUpAsync()
        Morning.observe(this)
        Night.looked()
        if (Morning.holding() || Morning.check()) showMorning()
        else if (Night.holding()) showNight()
        else if (Study.holding()) showStudy()
        else if (Guard.shouldStartLesson(this)) Guard.startLesson(this) else enforce()
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastTick == 0L) 0.0 else ((now - lastTick) / 1000.0).coerceAtMost(3.0)
        lastTick = now
        val on = screenOn()
        if (now - lastObserve > 5000) { lastObserve = now; Morning.observe(this) }
        if (App.settings.nightLock || App.lock.nightLive) night(on)
        if (App.settings.morningLock) morning(on, dt)
        study(on)
        Together.tick(this, on)
        Dates.tick(this)
        if (on) {
            val root = try { rootInActiveWindow } catch (_: Exception) { null }
            root?.packageName?.toString()?.let { if (!ignorable(it)) currentPkg = it }
            readSite()
            countDistraction(dt)
            if (Guard.lessonHolding()) countLockTime(dt)
            checkShorts()
            enforce()
        } else {
            lockAcc = 0.0
        }
        updateTimerNotification()
        if (now - lastFlush > 15_000) { flush(); headsUp(); Study.save() }
    }

    /** Locked In itself can be open (also an old "done" screen), and [enforce] leaves it alone. */
    private fun showMorning() { if (currentPkg == packageName) Guard.open(this, Guard.SCREEN_MORNING) else enforce() }

    private fun showNight() { if (currentPkg == packageName) Guard.open(this, Guard.SCREEN_NIGHT) else enforce() }

    private fun showStudy() { if (currentPkg == packageName) Guard.open(this, Guard.SCREEN_STUDY) else enforce() }

    private var studyWanted = false
    private fun study(on: Boolean) {
        Study.tick()
        val want = Study.wanted()
        if (want && !studyWanted) {
            if (on && Study.due() && !inCall()) showStudy()
            else com.lockedin.morning.core.ReminderWorker.notify(this, "📖 Time to study",
                "${Study.label(App.settings.studySubject)}, ${(Study.remainingSec() + 59) / 60} min. Put the phone away after you start.", open = "study", id = 21)
        }
        studyWanted = want
    }

    private fun night(on: Boolean) {
        when (Night.track()) {
            Night.Change.STARTED -> if (on) showNight()
            // The morning lock comes next, then the lesson. Otherwise the phone is free.
            Night.Change.ENDED ->
                if (on && Morning.check()) showMorning()
                else if (on && Guard.shouldStartLesson(this)) Guard.startLesson(this)
                else LockActivity.current?.onNightDone()
            Night.Change.NONE -> {}
        }
    }

    private fun morning(on: Boolean, dt: Double) {
        if (Morning.holding() || Night.holding()) { useAcc = 0.0; return }
        if (Morning.finishIfOver()) {
            // The lesson comes next, if it is due. Otherwise the phone is free.
            if (on && Guard.shouldStartLesson(this)) Guard.startLesson(this) else LockActivity.current?.onMorningDone()
        }
        // While it waits for a later alarm, it can start without a new unlock.
        if (on && Morning.waiting() && Morning.check()) showMorning()
        if (on) useAcc += dt
        if (useAcc >= 15 || (!on && useAcc >= 1)) { Morning.used(useAcc.toInt()); useAcc = 0.0 }
    }

    /** One notice 15 minutes before a schedule starts, so it does not cut you off mid-thing. */
    private fun headsUp() {
        val s = App.settings
        if (!s.scheduleHeadsUp || s.isPaused()) return
        Night.startsIn()?.let { m ->
            if (s.sp.getString("nightSoon", "") != Time.today()) {
                s.sp.edit().putString("nightSoon", Time.today()).apply()
                com.lockedin.morning.core.ReminderWorker.notify(this, "🌙 Night lock in $m min",
                    "The phone locks at ${Time.hhmm(s.nightFromMin)}. Set your alarm and say good night.", id = 19)
            }
        }
        Study.startsIn()?.let { m ->
            if (s.sp.getString("studySoon", "") != Time.today()) {
                s.sp.edit().putString("studySoon", Time.today()).apply()
                com.lockedin.morning.core.ReminderWorker.notify(this, "📖 Study in $m min", "${Study.label(s.studySubject)}, ${(Study.remainingSec() + 59) / 60} min at ${Time.hhmm(s.studyAtMin)}.", open = "study", id = 21)
            }
        }
        planHint()
        val (f, min) = Schedules.startingSoon() ?: return
        val key = "${Time.today()}:${f.id}"
        if (s.sp.getString("headsUp", "") == key) return
        s.sp.edit().putString("headsUp", key).apply()
        com.lockedin.morning.core.ReminderWorker.notify(this, "⏰ ${f.name} in $min min",
            "Distracting apps lock at ${Time.hhmm(f.startMin)}. Wrap up what you're doing.", id = 16)
    }

    private var planAt = 0L
    /** "Time for Maths", when a block of today's study plan begins. */
    private fun planHint() {
        val s = App.settings
        if (!s.planTell || (s.classes.length < 5 && s.homework.length < 5) || Time.now() - planAt in 0 until 55_000) return
        planAt = Time.now()
        if (Study.on() || inCall() || Guard.inWorkHours() || Guard.lessonHolding() || Morning.holding() || Night.holding() || Schedules.activeNow() != null) return
        App.scope.launch(kotlinx.coroutines.Dispatchers.IO) {
            try {
                val b = com.lockedin.morning.learn.Timetable.run { notice(today(App.db.study().recent()), Time.minuteOfDay()) } ?: return@launch
                com.lockedin.morning.core.ReminderWorker.notify(this@GuardService, "📖 Time for ${b.need.name.substringAfter(' ')}", "${b.min} min. ${b.need.why}. Tap to see today’s plan.", open = "timetable", id = 30)
            } catch (_: Exception) {}
        }
    }

    /** Time in gated apps: counts toward stats and spends the screen-time bank. */
    private fun countDistraction(dt: Double) {
        val key = currentSite?.let { Guard.SITE + it } ?: currentPkg
        if (dt <= 0 || (key == currentPkg && key !in App.settings.gatedApps && App.settings.appLimits.indexOf("$key=") < 0)) return
        pendingSec[key] = (pendingSec[key] ?: 0.0) + dt
        if (usedDay == Time.today()) usedToday.merge(key, dt, Double::plus)
    }

    /** Reads the browser's address bar. Skips it while you are typing in it. */
    private fun readSite() {
        val ids = BROWSERS[currentPkg]
        if (ids == null || !App.settings.siteBlocking) { currentSite = null; return }
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        var url: String? = null
        for (id in ids) {
            val n = try { root.findAccessibilityNodeInfosByViewId(id).firstOrNull() } catch (_: Exception) { null } ?: continue
            if (n.isFocused) return
            url = n.text?.toString()
            if (!url.isNullOrBlank()) break
        }
        val site = url?.let { Guard.siteFor(it) }
        if (site != null && site != currentSite) pendingOpens[Guard.SITE + site] = (pendingOpens[Guard.SITE + site] ?: 0) + 1
        currentSite = site
    }

    private fun flush(force: Boolean = false) {
        lastFlush = SystemClock.elapsedRealtime()
        if (pendingSec.isEmpty() && pendingOpens.isEmpty()) return
        val secs = HashMap(pendingSec); val opens = HashMap(pendingOpens)
        pendingSec.clear(); pendingOpens.clear()
        val day = Time.today()
        val spend = App.settings.bankEnabled && !Guard.inWorkHours()
        val job = App.scope.launch {
            val dao = App.db.appTime()
            for (pkg in (secs.keys + opens.keys)) {
                val cur = dao.get(day, pkg) ?: AppTime(day, pkg, 0, 0)
                dao.upsert(cur.copy(sec = cur.sec + (secs[pkg] ?: 0.0).toInt(), opens = cur.opens + (opens[pkg] ?: 0)))
            }
            val total = secs.values.sum().toInt()
            if (total > 0) Progress.bumpNow { it.copy(distractSec = it.distractSec + total, spentSec = it.spentSec + if (spend) total else 0) }
        }
        if (force) kotlinx.coroutines.runBlocking { job.join() }
    }

    /** Safety net: screen-on lock time. Past the limit, the lesson ends by itself. */
    private fun countLockTime(dt: Double) {
        val l = App.lock
        lockAcc += dt
        if (lockAcc >= 5) { l.lockedSec = l.lockedSec + lockAcc.toInt(); lockAcc -= lockAcc.toInt() }
        if (Guard.overTimeLimit()) {
            Guard.finishLesson("Auto-unlocked (${App.settings.maxLockMin} min limit)")
            LockActivity.current?.onLessonReleased("You've been locked for ${App.settings.maxLockMin} minutes, so the lock let go. Your phone is yours.")
        }
    }

    private fun enforce() {
        val pkg = currentPkg
        if (pkg.isEmpty() || pkg == packageName || !screenOn()) return
        val s = App.settings
        if (!s.enabled || s.isPaused()) return

        // 0. The morning or night lock: the whole phone, except calls, alarms and the apps you chose.
        val whole = if (Morning.holding()) Guard.SCREEN_MORNING else if (Night.holding()) Guard.SCREEN_NIGHT else if (Study.holding()) Guard.SCREEN_STUDY else null
        if (whole != null) {
            if (allowed(pkg) || pkg == callApp() || pkg == App.lock.mornAlarmPkg || pkg == App.lock.mornNextPkg) return
            if (pkg in if (whole == Guard.SCREEN_STUDY) s.studyAllowed else s.morningAllowed) return
            // A WhatsApp or Signal call: only while it rings or is on.
            if (pkg in s.messagingApps && inCall()) return
            if (whole == Guard.SCREEN_STUDY) {
                // Never cut into a call in any app, for example a video meeting.
                if (!Study.on() && inCall()) return
                // Android's question for the microphone.
                if (Time.now() < Study.askUntil && (pkg.contains("permissioncontroller") || pkg.contains("packageinstaller"))) return
            }
            // The barcode scanner, only while you scan.
            if (pkg == "com.google.android.gms" && Time.now() < Morning.scanUntil) return
            bounce(whole, "", null)
            return
        }

        // 1. The daily lesson holds the phone.
        if (Guard.lessonHolding()) {
            if (allowed(pkg)) return
            if (pkg in s.messagingApps && messagingAllowed()) return
            // No video could be found (e.g. offline): let you reach Wi-Fi settings.
            if (tamper(pkg) && App.lock.phase == Guard.PHASE_PICKING && App.lock.pickError.isNotEmpty()) return
            bounce(Guard.SCREEN_LESSON, "", if (tamper(pkg)) "Settings are locked until today's lesson is done" else null)
            return
        }

        val site = if (pkg in BROWSERS) currentSite?.let { Guard.SITE + it } else null

        // 2. Focus session or focus schedule: distracting apps and sites are off-limits.
        if (Guard.blockingFocus()) {
            if (pkg in s.gatedApps) bounce(Guard.SCREEN_FOCUS, pkg, null)
            else if (site != null) bounce(Guard.SCREEN_FOCUS, site, null)
            return
        }

        // 3. Daily limit used up: blocked until tomorrow.
        val limits = Guard.limits()
        if (limits.isNotEmpty()) {
            val k = if (site != null && site in limits) site else pkg
            val lim = limits[k]
            if (lim != null && !(App.lock.limitPass == k && App.lock.limitPassUntil > Time.now()) && usedSec(k) >= lim * 60) {
                bounce(Guard.SCREEN_LIMIT, k, null)
                return
            }
        }

        // 4. Mindful gate for distracting apps and sites.
        val key = when {
            Guard.isGated(pkg) -> pkg
            site != null && Guard.isGatedSite() -> site
            else -> return
        }
        if (Guard.hasPass(key)) return
        if (App.lock.passApp == key && App.lock.passUntil in 1..Time.now()) {
            // The time you chose ran out while you were in the app.
            Guard.endPass()
            showGate(Guard.SCREEN_TIMES_UP, key)
        } else {
            showGate(Guard.SCREEN_GATE, key)
        }
    }

    private var msgEnter = 0L
    private fun messagingAllowed(): Boolean {
        val l = App.lock
        val now = Time.now()
        if (msgEnter == 0L) msgEnter = now
        val used = l.msgUsedSec + ((now - msgEnter) / 1000).toInt()
        if (used >= App.settings.messagingBudgetSec) {
            l.msgUsedSec = used; msgEnter = 0L
            toast("Message time is used up for this lesson")
            return false
        }
        if (now - msgEnter > 5000) { l.msgUsedSec = used; msgEnter = now }
        return true
    }

    private fun showGate(screen: String, pkg: String) {
        val now = SystemClock.elapsedRealtime()
        if (LockActivity.current != null && gateShownFor == pkg && now - gateShownAt < 1500) return
        gateShownFor = pkg
        gateShownAt = now
        Guard.open(this, screen, pkg)
    }

    private fun bounce(screen: String, pkg: String, msg: String?) {
        val t = SystemClock.elapsedRealtime()
        if (t - lastBounce < 800) return
        lastBounce = t
        // Safety: if the lock screen keeps failing to open, don't trap the phone.
        bounceTimes.addLast(t)
        while (bounceTimes.isNotEmpty() && t - bounceTimes.first() > 60_000L) bounceTimes.removeFirst()
        if (bounceTimes.size >= 25 && LockActivity.current == null) {
            bounceTimes.clear()
            Morning.stop()
            Night.stop()
            Study.stop()
            if (Guard.lessonActive()) Guard.finishLesson("Auto-unlocked (lock screen wouldn't open)")
            if (Guard.focusActive()) Guard.endFocus(false, alert = false)
            return
        }
        Guard.open(this, screen, pkg, msg)
    }

    /** Optional: leave YouTube Shorts / Instagram Reels as soon as they open. */
    private fun checkShorts() {
        val s = App.settings
        val pkg = currentPkg
        if (!s.enabled || s.isPaused() || Guard.inWorkHours()) return
        val ids = when {
            s.blockShorts && pkg == "com.google.android.youtube" -> SHORTS_IDS
            s.blockReels && pkg == "com.instagram.android" -> REELS_IDS
            else -> return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastShortsCheck < 900) return
        lastShortsCheck = now
        val root = try { rootInActiveWindow } catch (_: Exception) { null } ?: return
        val hit = ids.any { id -> try { root.findAccessibilityNodeInfosByViewId(id).any { it.isVisibleToUser } } catch (_: Exception) { false } }
        if (hit) {
            performGlobalAction(GLOBAL_ACTION_BACK)
            Progress.bump { it.copy(backOuts = it.backOuts + 1) }
            toast(if (pkg == "com.instagram.android") "Reels are blocked" else "Shorts are blocked")
        }
    }

    // ------------------------------------------------------------------ timer notification (break / focus)

    private fun updateTimerNotification() {
        val l = App.lock
        val until = when {
            Guard.onBreak() && l.active -> l.breakUntil
            Guard.blockingFocus() -> Guard.blockEndsAt()
            else -> 0L
        }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (until == 0L) {
            if (notifShown != 0L) { nm.cancel(NOTIF_TIMER); notifShown = 0L }
            if (l.focusUntil in 1..Time.now()) Guard.endFocus(true)
            return
        }
        if (notifShown == until) return
        val sched = Guard.scheduleActive()
        val title = if (sched != null && !Guard.focusActive()) "${sched.name} — distracting apps are blocked"
            else if (Guard.focusActive()) "Focus — distracting apps are blocked" else "Break — the lesson comes back when this hits zero"
        val pi = PendingIntent.getActivity(this, 0,
            Intent(this, com.lockedin.morning.ui.main.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(com.lockedin.morning.R.drawable.ic_stat)
            .setContentTitle(title)
            .setUsesChronometer(true).setChronometerCountDown(true).setWhen(until).setShowWhen(true)
            .setOngoing(true).setContentIntent(pi).build()
        try { nm.notify(NOTIF_TIMER, n) } catch (_: Exception) {}
        notifShown = until
    }

    // ------------------------------------------------------------------ helpers

    private fun toast(s: String) = ui.post { Toast.makeText(this, s, Toast.LENGTH_SHORT).show() }

    private fun ignorable(pkg: String) =
        pkg == "com.android.systemui" || pkg == "android" || pkg in imePkgs || pkg.contains("inputmethod") ||
            pkg.contains("keyboard") || pkg.contains("honeyboard") || pkg.contains("swiftkey") || pkg.contains(".ime")

    private fun allowed(pkg: String) = pkg in ALWAYS_ALLOWED || pkg.contains("dialer") || pkg.contains("incallui") ||
        pkg.contains("telecom") || pkg.contains("emergency") || pkg.contains("safetyassistant") || pkg.contains("deskclock") || pkg.contains("clockpackage")

    private fun callApp(): String? = try { getSystemService(TelecomManager::class.java)?.defaultDialerPackage } catch (_: Exception) { null }

    private fun inCall() = getSystemService(AudioManager::class.java)?.mode?.let { it != AudioManager.MODE_NORMAL } == true

    private fun tamper(pkg: String) = pkg in TAMPER || pkg.contains("packageinstaller") || pkg.endsWith(".settings")

    private fun refreshIme() {
        imePkgs = try {
            getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) { emptySet() }
    }
}
