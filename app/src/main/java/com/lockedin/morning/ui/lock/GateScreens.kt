package com.lockedin.morning.ui.lock

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.review.ReviewSession
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.delay
import kotlin.math.min

private val INTENTS = listOf("Reply to someone", "Look something up", "Post something", "Just bored")

/**
 * The mindful gate, shown before a distracting app opens:
 * a short breathing pause (longer with each open today), then "what for?", then a choice.
 * Backing out is always one tap and earns XP.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GateScreen(pkg: String, timesUp: Boolean, onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val s = App.settings
    val app = remember(pkg) { Guard.appName(ctx, pkg) }
    val today by App.db.days().watch(Time.today()).collectAsState(initial = null)
    val bank = Progress.bankLeft(today)
    var opensToday by remember { mutableIntStateOf(-1) }
    var minToday by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(99) }
    var intent by remember { mutableStateOf<String?>(null) }
    var reviewing by remember { mutableStateOf(false) }

    LaunchedEffect(pkg, timesUp) {
        val d = App.db.days().get(Time.today())
        opensToday = d?.gateOpens ?: 0
        minToday = (App.db.appTime().get(Time.today(), pkg)?.sec ?: 0) / 60
        if (!timesUp) Progress.bump { it.copy(gateOpens = it.gateOpens + 1) }
        left = if (timesUp) 0 else Guard.pauseSeconds(opensToday)
        while (left > 0) { delay(1000); left-- }
    }

    fun backOut() {
        Haptics.tick(ctx)
        Progress.bump { it.copy(backOuts = it.backOuts + 1, xp = it.xp + 2) }
        Guard.goHome(ctx)
        onClose()
    }

    fun open(min: Int) {
        Guard.grantPass(pkg, min)
        if (!timesUp) Progress.log("gate_open", intent ?: "", pkg)
        onClose()
    }

    if (reviewing) {
        LockScaffold(onExit) {
            Column(Modifier.fillMaxSize().padding(top = 64.dp)) {
                Text("Earn screen time", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 20.dp))
                Text("Each card you get right adds ${s.earnPerCardSec / 60.0} min.", color = extra.muted, modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
                ReviewSession(limit = 5, modifier = Modifier.weight(1f)) { _, _ -> reviewing = false }
            }
        }
        return
    }

    LockScaffold(onExit) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(80.dp))
            if (left > 0) {
                Breath(left)
                Spacer(Modifier.height(28.dp))
                Text("Opening $app", style = MaterialTheme.typography.headlineSmall)
                Text(when {
                    minToday > 0 -> "$minToday min here today · open #${opensToday + 1}"
                    opensToday > 0 -> "Open #${opensToday + 1} today. The pause grows each time."
                    else -> "Take one slow breath first."
                },
                    color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(32.dp))
                BigButton("Back out  (+2 XP)", color = Brand.Mint, textColor = Color(0xFF00281A)) { backOut() }
                return@Column
            }

            Text(if (timesUp) "⏰" else "🤔", fontSize = 52.sp)
            Spacer(Modifier.height(10.dp))
            Text(if (timesUp) "Your time on $app is up" else "What do you want to do on $app?",
                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Spacer(Modifier.height(14.dp))
            if (!timesUp) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    INTENTS.forEach { SelectChip(it, intent == it) { intent = it } }
                }
                Spacer(Modifier.height(18.dp))
            }
            if (s.bankEnabled) {
                Text("${bank / 60} min left in your screen-time bank today", color = if (bank >= 300) extra.muted else Brand.Gold,
                    style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(14.dp))
            }
            val bored = intent == "Just bored"
            AnimatedVisibility(bored, enter = fadeIn()) {
                Text("Bored is the best time for 5 quick cards. They stick better when you're not scrolling.",
                    color = MaterialTheme.colorScheme.primary, textAlign = TextAlign.Center, modifier = Modifier.padding(bottom = 14.dp))
            }

            BigButton("Back out  (+2 XP)", color = Brand.Mint, textColor = Color(0xFF00281A)) { backOut() }
            Spacer(Modifier.height(10.dp))
            BigButton("Review 5 cards  (earn time)", color = if (bored) MaterialTheme.colorScheme.primary else extra.cardHigh,
                textColor = if (bored) Color.White else MaterialTheme.colorScheme.onSurface) { reviewing = true }
            Spacer(Modifier.height(18.dp))

            val choices = if (timesUp) listOf(5, 10) else listOf(5, 10, 15)
            val canPick = timesUp || intent != null
            Text(if (canPick) (if (timesUp) "Or stay a little longer:" else "Open for:") else "Pick a reason to open it",
                color = extra.muted, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { m ->
                    val affordable = !s.bankEnabled || bank >= m * 60
                    GhostButton(if (affordable) "$m min" else "$m min 🔒", Modifier.weight(1f),
                        color = if (canPick && affordable) MaterialTheme.colorScheme.onSurface else extra.muted) {
                        if (canPick && affordable) open(m)
                    }
                }
            }
            if (s.bankEnabled && bank < 300) {
                Text("Your bank is almost empty. Finish a lesson (+${s.earnPerLessonMin} min) or review cards to earn more.",
                    color = extra.muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            }
            Spacer(Modifier.height(32.dp))
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** A circle that slowly grows and shrinks, with the seconds left in the middle. */
@Composable
private fun Breath(left: Int) {
    val t = rememberInfiniteTransition(label = "breath")
    val scale by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(4000), RepeatMode.Reverse), label = "s")
    val primary = MaterialTheme.colorScheme.primary
    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = min(size.width, size.height) / 2
            drawCircle(primary.copy(alpha = 0.12f), r * scale)
            drawCircle(primary.copy(alpha = 0.25f), r * scale * 0.72f)
            drawCircle(primary, r * scale, style = Stroke(3.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (scale > 0.78f) "breathe out" else "breathe in", color = extra.muted, style = MaterialTheme.typography.labelLarge)
            Text("$left", style = MaterialTheme.typography.displaySmall)
        }
    }
}

/** Focus session: distracting apps are blocked until the timer ends. */
@Composable
fun FocusBlock(pkg: String, onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    fun secsLeft() = ((Guard.blockEndsAt() - Time.now()) / 1000).toInt().coerceAtLeast(0)
    var left by remember { mutableIntStateOf(secsLeft()) }
    val sched = remember { Guard.scheduleActive() }
    LaunchedEffect(Unit) { while (left > 0) { delay(1000); left = secsLeft() }; onClose() }
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🎯", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text(if (sched != null && !Guard.focusActive()) "${sched.name} time" else "You're in focus mode", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text(if (sched != null && !Guard.focusActive()) "${Guard.appName(ctx, pkg)} is blocked until ${Time.hhmm(sched.endMin)}." else "${Guard.appName(ctx, pkg)} is blocked until the timer ends.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            val task = App.lock.focusTask
            if (task.isNotBlank() && Guard.focusActive()) Text("You're working on: $task", style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
            Spacer(Modifier.height(24.dp))
            Text(Time.clock(left), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(32.dp))
            BigButton("Back to work") { Guard.goHome(ctx); onClose() }
        }
    }
}

@Composable
fun LimitBlock(pkg: String, onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    val lim = remember { Guard.limits()[pkg] ?: 0 }
    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("⌛", fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text("Daily limit reached", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("You used ${Guard.appName(ctx, pkg)} for ${Time.hm(lim * 60L)} today. It opens again tomorrow.",
                color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(32.dp))
            BigButton("Back to my day") { Guard.goHome(ctx); onClose() }
        }
    }
}

@Composable
fun DoneScreen(info: DoneInfo, onClose: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(24.dp)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(info.emoji, fontSize = 72.sp)
            Spacer(Modifier.height(12.dp))
            Text(info.title, style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Text(info.message, color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (info.xp > 0) Reward("⚡", "+${info.xp} XP", Brand.Gold)
                if (info.earnedMin > 0) Reward("⏳", "+${info.earnedMin} min", Brand.Mint)
            }
            Spacer(Modifier.height(36.dp))
            BigButton("Back to my phone", onClick = onClose)
        }
    }
}

@Composable
private fun Reward(emoji: String, text: String, color: Color) {
    Column(
        Modifier.padding(4.dp).background(color.copy(alpha = 0.14f), androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(emoji, fontSize = 22.sp)
        Text(text, color = color, style = MaterialTheme.typography.titleMedium)
    }
}

/** The morning lock: the whole phone is closed, except calls, alarms and the apps you allowed. */
@Composable
fun MorningBlock(onClose: () -> Unit, onExit: () -> Unit) {
    val ctx = LocalContext.current
    fun secsLeft() = ((App.lock.mornUntil - Time.now() + 999) / 1000).toInt().coerceAtLeast(0)
    val total = remember { ((App.lock.mornUntil - App.lock.mornStart) / 1000f).coerceAtLeast(1f) }
    var left by remember { mutableIntStateOf(secsLeft()) }
    val habits by App.db.grow().habits().collectAsState(initial = emptyList())
    val number = remember {
        val tm = ctx.getSystemService(android.telephony.TelephonyManager::class.java)
        val country = tm?.networkCountryIso?.ifBlank { null } ?: tm?.simCountryIso?.ifBlank { null } ?: java.util.Locale.getDefault().country
        com.lockedin.morning.guard.Morning.emergencyNumber(country)
    }
    LaunchedEffect(Unit) {
        while (left > 0) { delay(500); left = secsLeft() }
        // The service shows "done". If it is not running, let go here.
        delay(3000)
        if (!com.lockedin.morning.guard.GuardService.isRunning()) onClose()
    }
    fun go(i: android.content.Intent) { try { ctx.startActivity(i.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {} }
    fun dial(n: String) = go(android.content.Intent(android.content.Intent.ACTION_DIAL).apply { if (n.isNotEmpty()) data = android.net.Uri.parse("tel:$n") })

    LockScaffold(onExit) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(84.dp))
            com.lockedin.morning.ui.theme.Ring(left / total, Modifier.size(230.dp), color = Brand.Gold, stroke = 12.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("☀️", fontSize = 34.sp)
                    Text(Time.clock(left), style = MaterialTheme.typography.displaySmall)
                }
            }
            Spacer(Modifier.height(22.dp))
            Text("Good morning", style = MaterialTheme.typography.headlineMedium)
            Text("Put the phone down. Get up, get some light, drink some water.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
            val due = habits.filter { com.lockedin.morning.learn.Grow.dueOn(it, Time.todayDate()) }.take(3)
            if (due.isNotEmpty()) Column(Modifier.padding(top = 18.dp)) {
                due.forEach { Text("${it.emoji} ${it.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(vertical = 3.dp)) }
            }
            Spacer(Modifier.height(28.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("📞 Phone", Modifier.weight(1f)) { dial("") }
                GhostButton("⏰ Alarms", Modifier.weight(1f)) { go(android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS)) }
            }
            Spacer(Modifier.height(10.dp))
            GhostButton("🆘 Emergency $number", color = Brand.Rose) { dial(number) }
            Text("Calls and alarms come in as normal.", color = extra.muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 12.dp, bottom = 24.dp))
        }
    }
}
