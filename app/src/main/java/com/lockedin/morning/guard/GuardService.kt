package com.lockedin.morning.guard

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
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

        private val SHORTS_IDS = listOf("com.google.android.youtube:id/reel_recycler", "com.google.android.youtube:id/reel_player_page_container")
        private val REELS_IDS = listOf("com.instagram.android:id/clips_viewer_view_pager", "com.instagram.android:id/clips_viewer_container")
    }

    private val ui = Handler(Looper.getMainLooper())
    private var currentPkg = ""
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
    private var lastFlush = 0L

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context?, i: Intent?) { ui.postDelayed({ onUnlock() }, 1200) }
    }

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
        if (registered) try { unregisterReceiver(unlockReceiver) } catch (_: Exception) {}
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
        if (Guard.shouldStartLesson(this)) Guard.startLesson(this) else enforce()
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastTick == 0L) 0.0 else ((now - lastTick) / 1000.0).coerceAtMost(3.0)
        lastTick = now
        val on = screenOn()
        if (on) {
            val root = try { rootInActiveWindow } catch (_: Exception) { null }
            root?.packageName?.toString()?.let { if (!ignorable(it)) currentPkg = it }
            countDistraction(dt)
            if (Guard.lessonHolding()) countLockTime(dt)
            checkShorts()
            enforce()
        } else {
            lockAcc = 0.0
        }
        updateTimerNotification()
        if (now - lastFlush > 15_000) flush()
    }

    /** Time in gated apps: counts toward stats and spends the screen-time bank. */
    private fun countDistraction(dt: Double) {
        val pkg = currentPkg
        if (dt <= 0 || pkg !in App.settings.gatedApps) return
        pendingSec[pkg] = (pendingSec[pkg] ?: 0.0) + dt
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

        // 1. The daily lesson holds the phone.
        if (Guard.lessonHolding()) {
            if (allowed(pkg)) return
            if (pkg in s.messagingApps && messagingAllowed()) return
            // No video could be found (e.g. offline): let you reach Wi-Fi settings.
            if (tamper(pkg) && App.lock.phase == Guard.PHASE_PICKING && App.lock.pickError.isNotEmpty()) return
            bounce(Guard.SCREEN_LESSON, "", if (tamper(pkg)) "Settings are locked until today's lesson is done" else null)
            return
        }

        // 2. Focus session: distracting apps are off-limits.
        if (Guard.focusActive()) {
            if (pkg in s.gatedApps) bounce(Guard.SCREEN_FOCUS, pkg, null)
            return
        }

        // 3. Mindful gate for distracting apps.
        if (Guard.isGated(pkg)) {
            if (Guard.hasPass(pkg)) return
            if (App.lock.passApp == pkg && App.lock.passUntil in 1..Time.now()) {
                // The time you chose ran out while you were in the app.
                Guard.endPass()
                showGate(Guard.SCREEN_TIMES_UP, pkg)
            } else {
                showGate(Guard.SCREEN_GATE, pkg)
            }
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
            if (Guard.lessonActive()) Guard.finishLesson("Auto-unlocked (lock screen wouldn't open)")
            if (Guard.focusActive()) Guard.endFocus(false)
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
            Guard.focusActive() -> l.focusUntil
            else -> 0L
        }
        val nm = getSystemService(NotificationManager::class.java) ?: return
        if (until == 0L) {
            if (notifShown != 0L) { nm.cancel(NOTIF_TIMER); notifShown = 0L }
            if (l.focusUntil in 1..Time.now()) Guard.endFocus(true)
            return
        }
        if (notifShown == until) return
        val title = if (Guard.focusActive()) "Focus — distracting apps are blocked" else "Break — the lesson comes back when this hits zero"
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
        pkg.contains("telecom") || pkg.contains("deskclock") || pkg.contains("clockpackage")

    private fun tamper(pkg: String) = pkg in TAMPER || pkg.contains("packageinstaller") || pkg.endsWith(".settings")

    private fun refreshIme() {
        imePkgs = try {
            getSystemService(InputMethodManager::class.java)?.enabledInputMethodList?.map { it.packageName }?.toSet() ?: emptySet()
        } catch (_: Exception) { emptySet() }
    }
}
