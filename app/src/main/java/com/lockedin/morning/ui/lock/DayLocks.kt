package com.lockedin.morning.ui.lock

import com.lockedin.morning.ui.theme.tone
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.provider.AlarmClock
import android.telephony.TelephonyManager
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.guard.Morning
import com.lockedin.morning.guard.Night
import com.lockedin.morning.guard.Scan
import com.lockedin.morning.guard.Steps
import com.lockedin.morning.learn.Grow
import com.lockedin.morning.ui.main.HabitRow
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.delay
import kotlin.math.sqrt

/** The morning lock: the whole phone is closed, except calls, alarms and the apps you allowed. */
@Composable
fun MorningBlock(onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    fun secsLeft() = ((App.lock.mornUntil - Time.now() + 999) / 1000).toInt().coerceAtLeast(0)
    val total = remember { App.settings.morningMin * 60f }
    var left by remember { mutableIntStateOf(secsLeft()) }
    LaunchedEffect(Unit) {
        while (true) {
            while (secsLeft() > 0) { left = secsLeft(); delay(500) }
            left = 0
            // The service shows "done" in a second. If it does not, let go here.
            delay(3000)
            if (secsLeft() == 0) { onClose(); break }
        }
    }
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(72.dp))
            com.lockedin.morning.ui.main.SunTimer(1f - left / total, tone.Gold) {
                Spacer(Modifier.height(44.dp))
                Text(Time.clock(left), style = MaterialTheme.typography.displayLarge)
            }
            Text("Good morning", style = MaterialTheme.typography.headlineMedium)
            Text("Put the phone down. Get up, get some light, drink some water.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Routine()
            when (App.settings.morningProof) {
                "steps" -> WalkProof()
                "code" -> ScanProof(ctx)
            }
            Spacer(Modifier.height(24.dp))
            Lifeline(ctx)
        }
    }
}

/** Your morning habits. When all are ticked, the lock ends a few minutes early. */
@Composable
private fun Routine() {
    val habits by App.db.grow().habits().collectAsState(initial = emptyList())
    val marks by App.db.grow().marks(Time.today()).collectAsState(initial = null)
    val picked = App.settings.routineHabits
    val due = habits.filter { Grow.dueOn(it, Time.todayDate()) }.let { l -> if (picked.isEmpty()) l.take(3) else l.filter { it.id.toString() in picked } }
    val done = marks?.filter { it.done && it.day == Time.today() }?.map { it.habitId }?.toSet() ?: return
    if (due.isEmpty()) return
    val all = due.all { it.id in done }
    // Habits that were already ticked when the lock opened do not count as "done now".
    val open = remember { mutableStateOf(false) }
    if (!all) open.value = true
    var bonus by remember { mutableStateOf(App.lock.mornBonusFor == App.lock.mornStart) }
    LaunchedEffect(all, open.value) { if (all && open.value && Morning.routineDone()) bonus = true }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text("Your morning routine", style = MaterialTheme.typography.titleSmall)
        Text(if (bonus) "All done. The phone opens ${Morning.BONUS_MIN} minutes early." else if (all) "All done for today." else "Do these, then tick them. The phone opens ${Morning.BONUS_MIN} minutes early.",
            style = MaterialTheme.typography.bodySmall, color = if (all) tone.Mint else extra.muted)
        due.forEach { HabitRow(it, it.id in done) }
    }
}

@Composable
private fun WalkProof() {
    val ctx = LocalContext.current
    var on by remember { mutableStateOf(false) }
    var n by remember { mutableIntStateOf(0) }
    if (!on) {
        Spacer(Modifier.height(18.dp))
        GhostButton("I'm up: walk ${Steps.GOAL} steps to unlock", color = MaterialTheme.colorScheme.primary) { on = true }
        return
    }
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val steps = Steps()
        val l = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                val v = e.values
                val c = steps.feed(sqrt((v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).toDouble()), e.timestamp / 1_000_000)
                if (c != n && n < Steps.GOAL) { n = c; if (c >= Steps.GOAL) { Haptics.tick(ctx); Morning.proved() } }
            }
            override fun onAccuracyChanged(s: Sensor?, a: Int) {}
        }
        if (sensor == null) { Toast.makeText(ctx, "This phone has no motion sensor", Toast.LENGTH_LONG).show(); on = false }
        else sm.registerListener(l, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { sm?.unregisterListener(l) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 18.dp)) {
        Text("${n.coerceAtMost(Steps.GOAL)} of ${Steps.GOAL} steps", style = MaterialTheme.typography.titleMedium)
        Bar(n / Steps.GOAL.toFloat(), Modifier.fillMaxWidth().padding(vertical = 8.dp), color = tone.Mint)
        Text("Hold the phone and walk. Keep the screen on.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}

@Composable
private fun ScanProof(ctx: Context) {
    val saved = App.settings.morningCode
    if (saved.isEmpty()) return
    Spacer(Modifier.height(18.dp))
    GhostButton("I'm up: scan my barcode to unlock", color = MaterialTheme.colorScheme.primary) {
        (ctx as? Activity)?.let { a ->
            Scan.start(a) { code, msg ->
                when {
                    code == saved -> { Haptics.tick(ctx); Morning.proved() }
                    code != null -> Toast.makeText(ctx, "That is a different barcode", Toast.LENGTH_LONG).show()
                    msg != null -> Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

/** The night lock: closed from bedtime to your alarm. Dark and quiet. */
@Composable
fun NightBlock(onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000); tick++
            if (!Night.holding() && !GuardService.isRunning()) { onClose(); break }
        }
    }
    val opens = remember(tick) { Night.opensAt() }
    val t = java.time.Instant.ofEpochMilli(opens).atZone(Time.zone())
    val alarm = opens != 0L && opens == App.lock.mornNext
    val span = remember(tick / 15) { Night.span(Time.now(), App.settings.nightFromMin, App.settings.nightUntilMin, Time.zone()) }
    var doneAt by remember { mutableStateOf(App.settings.sp.getLong("nightCardsAt", 0L)) }
    var due by remember { mutableIntStateOf(0) }
    LaunchedEffect(tick / 15) { due = App.db.cards().dueReviews(Time.now(), Night.CARDS).size }
    var reviewing by remember { mutableStateOf(false) }
    if (reviewing) {
        LockScaffold(onExit) {
            com.lockedin.morning.ui.review.ReviewSession(Night.CARDS, Modifier.fillMaxSize().padding(top = 40.dp)) { _, _ ->
                val now = Time.now()
                App.settings.sp.edit().putLong("nightCardsAt", now).apply()
                doneAt = now
                reviewing = false
            }
        }
        return
    }
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(110.dp))
            com.lockedin.morning.ui.theme.Pic("🌙", 44.dp, androidx.compose.ui.graphics.Color(0xFFF3F0E2))
            Text(remember(tick) { Time.hhmm(Time.minuteOfDay()) }, style = MaterialTheme.typography.displayLarge, modifier = Modifier.padding(top = 10.dp))
            Text("Good night", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = 14.dp))
            val at = Time.hhmm(t.hour * 60 + t.minute)
            if (opens != 0L) Text(if (remember(tick) { Night.opening() }) "Your alarm rang. The phone opens in a moment." else if (alarm) "Your next alarm is at $at. The phone opens when your last alarm rings, or at ${Time.hhmm(App.settings.nightUntilMin)}."
                else "The phone opens at $at. No alarm is set before that.",
                color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Text("Put it face down, away from the bed.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(40.dp))
            val now = Time.now()
            if (due > 0 && Night.cardsNow(now, span, doneAt)) {
                GhostButton("🧠 ${Night.CARDS} cards before sleep") { reviewing = true }
                Text("Sleep helps you keep what you learned last. It takes 2 minutes.", color = extra.muted, style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp, bottom = 24.dp))
            } else if (span != null && doneAt >= span.start) {
                Text("Cards done. Your brain keeps them while you sleep.", color = tone.Mint, style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 24.dp))
            }
            Lifeline(ctx)
        }
    }
}

/** Phone, alarms and emergency. Always on every whole-phone lock. */
@Composable
internal fun Lifeline(ctx: Context) {
    val number = remember {
        val tm = ctx.getSystemService(TelephonyManager::class.java)
        val country = tm?.networkCountryIso?.ifBlank { null } ?: tm?.simCountryIso?.ifBlank { null } ?: java.util.Locale.getDefault().country
        Morning.emergencyNumber(country)
    }
    fun go(i: Intent) { try { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    fun dial(n: String) = go(Intent(Intent.ACTION_DIAL).apply { if (n.isNotEmpty()) data = Uri.parse("tel:$n") })
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GhostButton("📞 Phone", Modifier.weight(1f)) { dial("") }
        GhostButton("⏰ Alarms", Modifier.weight(1f)) { go(Intent(AlarmClock.ACTION_SHOW_ALARMS)) }
    }
    Spacer(Modifier.height(10.dp))
    GhostButton("🆘 Emergency $number", color = tone.Rose) { dial(number) }
    Text("Calls and alarms come in as normal.", color = extra.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
}
