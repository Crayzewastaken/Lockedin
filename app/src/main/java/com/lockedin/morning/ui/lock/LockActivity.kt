package com.lockedin.morning.ui.lock

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.WindowInsets as ComposeInsets
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.ui.composed
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.Morning
import com.lockedin.morning.guard.Night
import com.lockedin.morning.guard.Study
import com.lockedin.morning.guard.StudyService
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.ui.theme.ExitDialog
import com.lockedin.morning.ui.theme.HoldToExit
import com.lockedin.morning.ui.theme.LockTheme

/**
 * Every full-screen "lock" view: the daily lesson, the mindful gate, time's up, and the
 * focus block. Runs in its own task so it can sit on top of other apps. The emergency exit
 * ("Hold to exit") is on every one of these screens.
 */
class LockActivity : ComponentActivity() {
    companion object {
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_PKG = "pkg"
        const val EXTRA_MSG = "msg"
        @Volatile var current: LockActivity? = null
    }

    private data class Route(val screen: String, val pkg: String)

    private var route by mutableStateOf(Route(Guard.SCREEN_LESSON, ""))
    private var done by mutableStateOf<DoneInfo?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        current = this
        WindowCompat.setDecorFitsSystemWindows(window, false)
        read(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    done != null -> close()
                    route.screen == Guard.SCREEN_LESSON && !Guard.lessonHolding() -> close()
                    route.screen == Guard.SCREEN_NIGHT -> toast("Good night. The phone opens in the morning.")
                    route.screen == Guard.SCREEN_STUDY && Study.holding() -> toast(if (Study.on()) "Keep going. The phone opens when the time is done." else "Start, or take ${Study.SNOOZE_MIN} more minutes.")
                    route.screen == Guard.SCREEN_MORNING -> toast("The phone opens when the time is over.")
                    route.screen == Guard.SCREEN_LESSON -> toast("Finish the lesson first. Need out? Hold the exit button.")
                    else -> { Guard.goHome(this@LockActivity); close() }
                }
            }
        })
        setContent {
            LockTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    com.lockedin.morning.ui.main.LockSky(com.lockedin.morning.core.Time.minuteOfDay())
                    val d = done
                    if (d != null) {
                        var recall by remember(d) { mutableStateOf(false) }
                        if (recall && d.study != null) com.lockedin.morning.ui.main.RecallForm(d.study, Modifier.windowInsetsPadding(lockSafeInsets).imePadding()) { close() }
                        else DoneScreen(d, onRecall = { recall = true }) { close() }
                        return@Surface
                    }
                    var exitAsk by remember { mutableStateOf(false) }
                    val r = route
                    val onExit = {
                        // An extra lesson (or one with the lock off) doesn't hold the phone,
                        // so leaving it needs no reason and doesn't count as an emergency exit.
                        if (r.screen == Guard.SCREEN_LESSON && !Guard.lessonHolding()) {
                            Guard.finishLesson("Left", "Left a lesson that wasn't locking the phone")
                            close()
                        } else exitAsk = true
                    }
                    when (r.screen) {
                        Guard.SCREEN_LESSON -> LessonFlow(onExit = onExit, onDone = { done = it })
                        Guard.SCREEN_GATE -> GateScreen(r.pkg, timesUp = false, onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_TIMES_UP -> GateScreen(r.pkg, timesUp = true, onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_FOCUS -> FocusBlock(r.pkg, onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_MORNING -> MorningBlock(onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_NIGHT -> NightBlock(onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_STUDY -> StudyBlock(onClose = { close() }, onExit = onExit)
                        Guard.SCREEN_LIMIT -> LimitBlock(r.pkg, onClose = { close() }, onExit = onExit)
                    }
                    if (exitAsk) {
                        val what = when (r.screen) {
                            Guard.SCREEN_LESSON -> "today's lesson"
                            Guard.SCREEN_FOCUS -> "focus mode"
                            Guard.SCREEN_MORNING -> "the morning lock"
                            Guard.SCREEN_NIGHT -> "the night lock"
                            Guard.SCREEN_STUDY -> "study mode"
                            Guard.SCREEN_LIMIT -> "your daily limit"
                            else -> "the gate"
                        }
                        ExitDialog(what, lesson = r.screen == Guard.SCREEN_LESSON,
                            note = if (r.screen == Guard.SCREEN_STUDY && Study.on() && App.lock.studyWith.isNotEmpty()) " ${com.lockedin.morning.guard.Together.with.value?.let { if (it.hall) "Your group" else it.name } ?: "Your friend"} sees that you stopped early." else "",
                            strict = r.screen == Guard.SCREEN_LESSON || r.screen == Guard.SCREEN_MORNING || r.screen == Guard.SCREEN_NIGHT || r.screen == Guard.SCREEN_STUDY || r.screen == Guard.SCREEN_FOCUS || r.screen == Guard.SCREEN_LIMIT, onDismiss = { exitAsk = false }) { c ->
                            exitAsk = false
                            Guard.emergencyExit(c.reason, c.pauseHours)
                            // On the gate, the exit also lets you into the app for 15 minutes.
                            if (r.screen == Guard.SCREEN_LIMIT) { App.lock.limitPass = r.pkg; App.lock.limitPassUntil = Time.now() + 15 * 60_000L }
                            if (r.screen == Guard.SCREEN_GATE || r.screen == Guard.SCREEN_TIMES_UP || r.screen == Guard.SCREEN_LIMIT) { Guard.grantPass(r.pkg, 15); close() }
                            else done = DoneInfo("🛟", "You're out", "Saved in your history. Look after yourself — see you next time.")
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        // A new morning lock replaces an old "done" screen that nobody closed.
        if (intent.getStringExtra(EXTRA_SCREEN) == Guard.SCREEN_MORNING && Morning.holding()) done = null
        if (intent.getStringExtra(EXTRA_SCREEN) == Guard.SCREEN_NIGHT && Night.holding()) done = null
        if (intent.getStringExtra(EXTRA_SCREEN) == Guard.SCREEN_STUDY && Study.holding()) done = null
        if (done == null) read(intent)
    }

    override fun onResume() {
        super.onResume()
        current = this
        if (route.screen == Guard.SCREEN_LESSON || route.screen == Guard.SCREEN_MORNING || route.screen == Guard.SCREEN_NIGHT || route.screen == Guard.SCREEN_STUDY) hideBars()
        if (done == null && route.screen == Guard.SCREEN_MORNING && !Morning.holding()) finish()
        if (done == null && route.screen == Guard.SCREEN_NIGHT && !Night.holding()) finish()
        if (done == null && route.screen == Guard.SCREEN_STUDY && !Study.on() && !Study.due()) finish()
        // Android may have stopped the microphone in the background. This screen is open now, so it can start again.
        if (Study.on() && Study.silent()) StudyService.start(this)
        // The lesson already ended (e.g. a safety net let go) — nothing to hold.
        if (done == null && route.screen == Guard.SCREEN_LESSON && !Guard.lessonActive()) finish()
    }

    override fun onDestroy() {
        if (current === this) current = null
        super.onDestroy()
    }

    /** Called by the service when a safety net releases the lesson. */
    fun onLessonReleased(msg: String) {
        runOnUiThread { if (route.screen == Guard.SCREEN_LESSON) done = DoneInfo("🔓", "Unlocked", msg) }
    }

    /** Called by the service when the morning lock is over. */
    fun onMorningDone() {
        runOnUiThread { if (route.screen == Guard.SCREEN_MORNING) done = DoneInfo("☀️", "Your day starts now", "You did not start it on your phone.", if (App.lock.mornCount <= 1) Morning.XP else 0) }
    }

    /** Called by the service when the night lock is over. */
    fun onNightDone() {
        runOnUiThread {
            val n = App.lock.nightLooks
            if (route.screen == Guard.SCREEN_NIGHT) done = DoneInfo("🌅", "Good morning",
                when (n) { 0 -> "You did not look at your phone all night."; 1 -> "You looked at your phone once last night."; else -> "You looked at your phone $n times last night." }, Night.XP)
        }
    }

    /** Called when the study time is complete. */
    fun onStudyDone(row: com.lockedin.morning.data.StudySession, xp: Int) {
        runOnUiThread {
            val n = App.lock.studyStops
            val quiet = if (!Study.silent()) "" else when (n) { 0 -> " The room was quiet all the time."; 1 -> " Voices stopped the timer once."; else -> " Voices stopped the timer $n times." }
            if (route.screen == Guard.SCREEN_STUDY) done = DoneInfo("📖", "Study done", "${row.sec / 60} min of ${com.lockedin.morning.ui.theme.splitPic(row.subject).second}.$quiet", xp, study = row)
        }
    }

    private fun read(i: Intent?) {
        val screen = i?.getStringExtra(EXTRA_SCREEN) ?: Guard.SCREEN_LESSON
        // While a lesson is running, the lesson always wins.
        route = if ((screen == Guard.SCREEN_MORNING && Morning.holding()) || (screen == Guard.SCREEN_NIGHT && Night.holding()) || (screen == Guard.SCREEN_STUDY && Study.on())) Route(screen, "")
            else if (Guard.lessonHolding() || (screen == Guard.SCREEN_LESSON)) Route(Guard.SCREEN_LESSON, "") else Route(screen, i?.getStringExtra(EXTRA_PKG) ?: "")
        i?.getStringExtra(EXTRA_MSG)?.let { toast(it) }
    }

    private fun close() {
        done = null
        finishAndRemoveTask()
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    @Suppress("DEPRECATION")
    private fun hideBars() {
        // The sky goes up to the edge, also next to the camera.
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.also { it.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30) android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        if (Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        }
    }
}

/**
 * Safe area on the lock screen. The system bars are hidden there, so the normal insets are zero.
 * This keeps the space of the hidden bars and the camera cut-out (for example the punch hole on a Galaxy S25).
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
val lockSafeInsets: ComposeInsets
    @Composable get() = ComposeInsets.systemBarsIgnoringVisibility.union(ComposeInsets.displayCutout)

fun Modifier.lockSafeTop(): Modifier = composed {
    windowInsetsPadding(lockSafeInsets.only(androidx.compose.foundation.layout.WindowInsetsSides.Top + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))
}

fun Modifier.lockSafeBottom(): Modifier = composed {
    windowInsetsPadding(lockSafeInsets.only(androidx.compose.foundation.layout.WindowInsetsSides.Bottom + androidx.compose.foundation.layout.WindowInsetsSides.Horizontal))
}

/** Lock screen frame with the always-present emergency exit at the top right. */
@Composable
fun LockScaffold(onExit: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().windowInsetsPadding(lockSafeInsets)) {
        content()
        HoldToExit(Modifier.align(Alignment.TopEnd).padding(12.dp), onHeld = onExit)
    }
}
