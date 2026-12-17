package com.lockedin.morning.ui.lock

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.Noise
import com.lockedin.morning.guard.Sounds
import com.lockedin.morning.guard.Study
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.lockedin.morning.guard.StudyService
import com.lockedin.morning.ui.main.chosenSubject
import com.lockedin.morning.ui.main.studySubjects
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.delay

/** Starts a session. For silent study it first asks for the microphone, if that is needed. */
@Composable
fun rememberStudyStart(): StudyStart {
    val ctx = LocalContext.current
    var want by remember { mutableStateOf<(() -> Unit)?>(null) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        Study.askUntil = 0L
        val w = want
        want = null
        if (ok) w?.invoke()
        else Toast.makeText(ctx, "Silent study needs the microphone. Allow it in Android Settings, or use the plain timer.", Toast.LENGTH_LONG).show()
    }
    return StudyStart(ctx) { then ->
        want = then
        Study.askUntil = Time.now() + 60_000L
        ask.launch(Manifest.permission.RECORD_AUDIO)
    }
}

class StudyStart(private val ctx: android.content.Context, private val ask: (() -> Unit) -> Unit) {
    /** Does [then] when the microphone is allowed, or at once when this [kind] does not need it. */
    fun mic(kind: String, then: () -> Unit) { if (kind == Study.SILENT && !StudyService.allowed(ctx)) ask(then) else then() }
    operator fun invoke(kind: String, subject: String, sec: Int, room: com.lockedin.morning.core.Social.Room? = null) =
        mic(kind) { Study.start(ctx, kind, subject, sec, room) }
}

/** Study mode on the whole screen: the timer, or the question to start. */
@Composable
fun StudyBlock(onClose: () -> Unit, onExit: () -> Unit) {
    val on = watch(App.lock) { App.lock.studyOn }
    var due by remember { mutableStateOf(Study.due()) }
    LaunchedEffect(on) {
        while (true) {
            due = Study.due()
            if (!Study.on() && !due) {
                // The "done" screen can come a moment later.
                delay(1500)
                if (!Study.on() && !Study.due()) { onClose(); break }
            }
            delay(1000)
        }
    }
    LockScaffold(onExit) { if (on) Running() else if (due) Due() }
}

@Composable
private fun Running() {
    val ctx = LocalContext.current
    val silent = watch(App.lock) { App.lock.studyKind == Study.SILENT }
    val subject = watch(App.lock) { App.lock.studySubject }
    val stops = watch(App.lock) { App.lock.studyStops }
    val goal = watch(App.lock) { App.lock.studyGoalSec }.coerceAtLeast(1)
    val live by Study.live.collectAsState()
    var left by remember { mutableIntStateOf(Study.leftSec()) }
    var running by remember { mutableStateOf(Study.running()) }
    var stoppedFor by remember { mutableIntStateOf(0) }
    var pause by remember { mutableIntStateOf(if (Study.onBreak()) Study.breakLeftSec() else 0) }
    var next by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        var n = 0
        while (true) {
            Study.tick()
            left = Study.leftSec(); running = Study.running()
            pause = if (Study.onBreak()) Study.breakLeftSec() else 0
            next = Study.toBreakMs()?.let { ((it + 59_999) / 60_000).toInt() } ?: 0
            n = if (running) 0 else n + 1
            stoppedFor = n / 4
            delay(250)
        }
    }
    val dim = keepOn()
    val resting = pause > 0
    LaunchedEffect(resting) { dim() }
    Column(
        Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) { awaitPointerEvent(PointerEventPass.Initial); dim() } } }
            .verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(72.dp))
        val color = if (resting) Brand.Sky else if (running) Brand.Mint else if (silent && live.mic == Study.Mic.BLOCKED) Brand.Gold else Brand.Rose
        Ring(if (resting) pause / (Study.breakMin(App.lock.studyEvery) * 60f) else 1f - left / goal.toFloat(), Modifier.size(230.dp), color = color, stroke = 12.dp) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (resting) "☕" else subject.substringBefore(' ').ifBlank { "📖" }, fontSize = 30.sp)
                Text(Time.clock(if (resting) pause else left), style = MaterialTheme.typography.displayMedium)
                Text(if (resting) "break" else if (running) "left" else "stopped", style = MaterialTheme.typography.labelLarge, color = if (running || resting) extra.muted else color)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text(if (resting) "Take a break" else subject.substringAfter(' '), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        val (title, text) = when {
            resting -> "${Time.clock(left)} of study left" to "Stand up, drink water and look far away. The phone stays locked, so your eyes can rest too."
            !silent -> if (running) "The timer runs" to "Put the phone down and study." else "The timer is stopped" to "Start it when you are ready."
            !StudyService.allowed(ctx) -> "No microphone" to "Allow the microphone in Android Settings, or use the plain timer."
            else -> when (live.mic) {
                Study.Mic.STARTING -> "Listening…" to "The timer starts when the room is quiet."
                Study.Mic.QUIET -> "Quiet" to "The timer runs. Put the phone down and study."
                Study.Mic.VOICE -> "I hear voices" to "The timer stops until the room is quiet."
                Study.Mic.WAITING -> "Almost" to "The timer runs again after ${live.backIn} s of quiet."
                Study.Mic.BREAK -> "Break" to ""
                Study.Mic.BLOCKED -> "I cannot hear the room" to "A call or another app uses the microphone, or it is switched off."
            }
        }
        Text(title, color = color, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
        Text(text, color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        if (!resting && next > 0) Text("Break in $next min", style = MaterialTheme.typography.labelLarge, color = Brand.Sky, modifier = Modifier.padding(top = 10.dp))
        com.lockedin.morning.ui.main.FriendTimer(Modifier.padding(top = 18.dp))
        if (resting) {
            Spacer(Modifier.height(20.dp))
            GhostButton("Skip the break") { Study.endBreak() }
        } else if (silent) {
            SoundBars(live.loud, color)
            if (stops > 0) Text(if (stops == 1) "Voices stopped the timer once" else "Voices stopped the timer $stops times", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            if (stoppedFor >= 60 || !StudyService.allowed(ctx)) {
                Spacer(Modifier.height(14.dp))
                GhostButton("Too loud here? Use the plain timer", color = MaterialTheme.colorScheme.primary) { Study.toPlain() }
            }
        } else {
            Spacer(Modifier.height(20.dp))
            BigButton(if (running) "Pause" else "Start", color = if (running) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.primary,
                textColor = if (running) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary) { if (Study.running()) Study.hold() else Study.resume() }
        }
        if (!resting) SoundChips(silent)
        AllowedApps()
        Spacer(Modifier.height(24.dp))
        Lifeline(ctx)
    }
}

/** Rain, waves or noise. In silent study only with headphones, or the phone would hear it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SoundChips(silent: Boolean) {
    val sound = watch { App.settings.studySound }
    var head by remember { mutableStateOf(Sounds.headphones()) }
    LaunchedEffect(Unit) { while (true) { val h = Sounds.headphones(); if (h != head) { head = h; if (h) Sounds.sync(fresh = true) }; delay(2000) } }
    if (silent && !head) return
    val playing by Sounds.playing.collectAsState()
    Spacer(Modifier.height(18.dp))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (listOf(Triple("", "🔇", "No sound")) + Noise.ALL).forEach { (k, e, name) ->
            SelectChip(e, sound == k, Modifier.semantics { contentDescription = name }) { App.settings.studySound = k; Sounds.sync(fresh = true) }
        }
    }
    Noise.ALL.firstOrNull { it.first == playing }?.let { Text("${it.third} plays while the timer runs", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp)) }
}

/** The apps you allowed for study, for example a Bible app. */
@Composable
private fun AllowedApps() {
    val ctx = LocalContext.current
    val apps = remember {
        App.settings.studyAllowed.mapNotNull { p -> ctx.packageManager.getLaunchIntentForPackage(p)?.let { Guard.appName(ctx, p) to it } }.take(4)
    }
    if (apps.isEmpty()) return
    Spacer(Modifier.height(14.dp))
    apps.forEach { (name, intent) ->
        GhostButton("Open $name", Modifier.padding(bottom = 8.dp)) { try { ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    }
}

/** The last seconds of sound, newest on the right. */
@Composable
private fun SoundBars(loud: Float, color: Color) {
    val bars = remember { mutableStateListOf<Float>().apply { repeat(BARS) { add(0f) } } }
    val now = androidx.compose.runtime.rememberUpdatedState(loud)
    LaunchedEffect(Unit) { while (true) { bars.removeAt(0); bars.add((now.value / 36f).coerceIn(0f, 1f)); delay(100) } }
    Canvas(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(44.dp)) {
        val step = size.width / BARS
        bars.forEachIndexed { i, v ->
            val h = (size.height * v).coerceAtLeast(step * 0.5f)
            drawRoundRect(color.copy(alpha = 0.25f + 0.75f * i / BARS), Offset(i * step + step * 0.25f, (size.height - h) / 2), Size(step * 0.5f, h), CornerRadius(step))
        }
    }
}
private const val BARS = 40

/** Keeps the screen on and makes it dark after a while. Call the result when the screen is touched. */
@Composable
private fun keepOn(): () -> Unit {
    if (!App.settings.studyScreenOn) return {}
    val view = LocalView.current
    val win = (LocalContext.current as? Activity)?.window
    var touched by remember { mutableLongStateOf(0L) }
    fun light(v: Float) { win?.attributes = win?.attributes?.apply { screenBrightness = v } }
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false; light(-1f) } }
    LaunchedEffect(touched) { light(-1f); delay(20_000); light(0.02f) }
    return { touched = System.nanoTime() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Due() {
    val ctx = LocalContext.current
    val s = App.settings
    val subject = watch { chosenSubject() }
    val start = rememberStudyStart()
    val left = remember { Study.remainingSec() }
    val snoozes = Study.snoozesLeft()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(90.dp))
        Text("📖", fontSize = 56.sp)
        Text("Time to study", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 10.dp))
        Text("${(left + 59) / 60} min, without your phone. It opens when the time is done.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
        Spacer(Modifier.height(20.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            studySubjects().forEach { SelectChip(Study.label(it), it == subject) { s.studySubject = it } }
        }
        Spacer(Modifier.height(24.dp))
        val kinds = listOf(Study.SILENT to "🤫 Start silent study", Study.TIMER to "⏱️ Start the plain timer").sortedBy { it.first != s.studyKind }
        BigButton(kinds[0].second) { start(kinds[0].first, subject, left) }
        Spacer(Modifier.height(10.dp))
        GhostButton(kinds[1].second) { start(kinds[1].first, subject, left) }
        if (snoozes > 0) {
            Spacer(Modifier.height(10.dp))
            GhostButton("In ${Study.SNOOZE_MIN} minutes ($snoozes left today)", color = extra.muted) { Study.snooze(); LockActivity.current?.finishAndRemoveTask() }
        }
        Spacer(Modifier.height(24.dp))
        Lifeline(ctx)
    }
}
