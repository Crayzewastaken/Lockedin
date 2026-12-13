package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.Thumb
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.delay
import java.time.format.DateTimeFormatter

/** "Now" that ticks every second, for timers and status that isn't stored in a flow. */
@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(periodMs); now = System.currentTimeMillis() } }
    return now
}

@Composable
fun TodayScreen(pad: PaddingValues, onSettings: () -> Unit, onReview: () -> Unit, onLearn: () -> Unit) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val today by App.db.days().watch(Time.today()).collectAsState(null)
    val totalXp by App.db.days().totalXp().collectAsState(0)
    val streak by produceState<Progress.Streak?>(null, today) { value = Progress.streak().also { Progress.noteStreak(it.days) } }
    val name = watch { App.settings.name }
    val paused = watch { App.settings.isPaused() }
    val quiet = remember(now / 30000, paused) { Guard.inWorkHours() }
    val lockTick = watch(App.lock) { App.lock.completedDay to App.lock.active }
    val focusUntil = watch(App.lock) { App.lock.focusUntil }
    val guardOn = remember(now / 3000) { GuardService.isRunning() }
    val lvl = Progress.level(totalXp)

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = pad.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Time.todayDate().format(DateTimeFormatter.ofPattern("EEEE d MMMM")).uppercase(),
                        style = MaterialTheme.typography.labelMedium, color = extra.muted)
                    Text(greeting(name), style = MaterialTheme.typography.headlineMedium)
                }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
            }
        }
        item { HeaderStats(streak, lvl, totalXp, today?.xp ?: 0) }
        if (!guardOn) item {
            Banner("Locked In is off", "Turn on the accessibility service so the lesson, gate and focus can work.", Brand.Rose, "Turn on") { openAccessibility(ctx) }
        }
        if (paused) item {
            Banner("Paused", "No lesson lock, gate or focus blocking for another ${Time.hm(((App.settings.pausedUntil - now) / 1000).coerceAtLeast(60))}.",
                Brand.Gold, "Resume") { Guard.resume() }
        } else if (quiet) item {
            Banner("Quiet hours", "Work or school time. No lesson, no gate and no reminders until ${Time.hhmm(App.settings.workEndMin)}.",
                Brand.Sky, null) {}
        }
        item { LessonCard(lockTick.first == Time.today(), lockTick.second, today, onLearn) }
        item { QuestsCard(today) }
        item { ReviewCard(onReview) }
        item { BankCard(today) }
        item { FocusCard(focusUntil, now) }
    }
}

@Composable
private fun HeaderStats(streak: Progress.Streak?, lvl: Progress.Level, totalXp: Int, todayXp: Int) {
    val goal = watch { App.settings.dailyXpGoal }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🔥", fontSize = 26.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("${streak?.days ?: 0}", style = MaterialTheme.typography.headlineMedium, color = if (streak?.doneToday == true) Brand.Flame else MaterialTheme.colorScheme.onSurface)
                }
                Text(if (streak?.doneToday == true) "day streak · done today" else "day streak", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🧊", fontSize = 24.sp)
                    Spacer(Modifier.width(6.dp))
                    Text("${streak?.freezes ?: 0}", style = MaterialTheme.typography.headlineMedium)
                }
                Text("freezes", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("⚡", fontSize = 24.sp)
                    Spacer(Modifier.width(4.dp))
                    Text("$todayXp", style = MaterialTheme.typography.headlineMedium, color = Brand.Gold)
                }
                Text("of $goal XP today", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Pill("LEVEL ${lvl.level}", filled = true)
            Spacer(Modifier.width(10.dp))
            Bar(lvl.fraction, Modifier.weight(1f))
            Spacer(Modifier.width(10.dp))
            Text("${lvl.xpInLevel}/${lvl.xpForLevel}", style = MaterialTheme.typography.labelMedium, color = extra.muted)
        }
        if (streak?.atRisk == true) {
            Spacer(Modifier.height(10.dp))
            Text("Your streak ends at midnight. Finish a lesson or review 10 cards to keep it.", style = MaterialTheme.typography.bodySmall, color = Brand.Flame)
        }
        Spacer(Modifier.height(2.dp))
        Text("$totalXp XP in total", style = MaterialTheme.typography.labelSmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun Banner(title: String, text: String, color: Color, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(color.copy(alpha = 0.14f)).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
        if (action != null) TextButton(onClick = onAction) { Text(action, color = color, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun LessonCard(doneToday: Boolean, active: Boolean, today: DayStat?, onLearn: () -> Unit) {
    val ctx = LocalContext.current
    val lockOn = watch { App.settings.lessonLock }
    val minM = watch { App.settings.minMinutes }
    val maxM = watch { App.settings.maxMinutes }
    val done by App.db.videos().done().collectAsState(emptyList())
    val queue by App.db.videos().queue().collectAsState(emptyList())
    val latest = done.firstOrNull()?.takeIf { Time.dayOf(it.completedAt) == Time.today() }
    var confirm by remember { mutableStateOf(false) }
    val finished = doneToday || (today?.lessons ?: 0) > 0

    Box(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(com.lockedin.morning.ui.theme.LocalHero.current))
            .padding(20.dp),
    ) {
        Column {
            Text("TODAY'S LESSON", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
            Spacer(Modifier.height(6.dp))
            when {
                finished && latest != null -> {
                    Text("Done. Nice work.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Spacer(Modifier.height(12.dp))
                    Thumb(latest.id, Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    Text(latest.title, style = MaterialTheme.typography.titleSmall, color = Color.White, maxLines = 2)
                    Text("${latest.channel} · ${latest.quizScore}/${latest.quizTotal} right", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.height(14.dp))
                    BigButton("Do another lesson", color = Color.White.copy(alpha = 0.16f)) { Guard.startLesson(ctx, locking = false) }
                }
                finished -> {
                    Text("Done for today.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Do another lesson", color = Color.White.copy(alpha = 0.16f)) { Guard.startLesson(ctx, locking = false) }
                }
                active -> {
                    Text("Your lesson is waiting.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Spacer(Modifier.height(14.dp))
                    BigButton("Continue lesson", color = Color.White, textColor = com.lockedin.morning.ui.theme.LocalHero.current[1]) { Guard.open(ctx, Guard.SCREEN_LESSON) }
                }
                else -> {
                    Text("Watch, recall, remember.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text(
                        if (queue.isNotEmpty()) "Next up from your queue: ${queue.first().title}"
                        else "A $minM–$maxM min video from your genres, then a short quiz. The ideas become flashcards.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 3,
                    )
                    Spacer(Modifier.height(16.dp))
                    BigButton("Start lesson", color = Color.White, textColor = com.lockedin.morning.ui.theme.LocalHero.current[1]) { if (lockOn) confirm = true else Guard.startLesson(ctx) }
                    Spacer(Modifier.height(4.dp))
                    Text("Change genres or add videos", style = MaterialTheme.typography.labelLarge, color = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onLearn).padding(vertical = 8.dp))
                }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Start the lesson?") },
        text = { Text("This locks your phone to the lesson until you pass. You can always hold to exit.") },
        confirmButton = { TextButton(onClick = { confirm = false; Guard.startLesson(ctx) }) { Text("Start") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Not now") } },
    )
}

@Composable
private fun QuestsCard(today: DayStat?) {
    val quests = Progress.quests(today)
    val allDone = quests.all { it.done }
    Column {
        SectionTitle("Daily quests")
        AppCard(Modifier.fillMaxWidth()) {
            quests.forEachIndexed { i, q ->
                if (i > 0) Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(34.dp).clip(CircleShape).background(if (q.done) Brand.Mint.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceContainerHighest),
                        contentAlignment = Alignment.Center) { Text(if (q.done) "✓" else "${i + 1}", color = if (q.done) Brand.Mint else extra.muted, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(q.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            Text("+${q.xp} XP", style = MaterialTheme.typography.labelMedium, color = Brand.Gold)
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Bar(q.progress.toFloat() / q.target, Modifier.weight(1f), color = if (q.done) Brand.Mint else MaterialTheme.colorScheme.primary, height = 6.dp)
                            Text("  ${q.progress.coerceAtMost(q.target)}/${q.target}", style = MaterialTheme.typography.labelSmall, color = extra.muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(if (allDone) "🎁 Chest opened: +${Progress.CHEST_XP} XP bonus" else "🎁 Finish all three for a +${Progress.CHEST_XP} XP chest",
                style = MaterialTheme.typography.bodySmall, color = if (allDone) Brand.Gold else extra.muted)
        }
    }
}

@Composable
private fun ReviewCard(onReview: () -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val due by App.db.cards().dueCount(now).collectAsState(0)
    val fresh by App.db.cards().newCount().collectAsState(0)
    AppCard(Modifier.fillMaxWidth(), onClick = onReview) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🧠", fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (due > 0) "$due cards to review" else "Reviews are clear", style = MaterialTheme.typography.titleMedium)
                Text(if (fresh > 0) "$fresh new cards waiting" else "Cards come back just before you'd forget them",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Pill(if (due + fresh > 0) "Review" else "Open")
        }
    }
}

@Composable
private fun BankCard(today: DayStat?) {
    val bankOn = watch { App.settings.bankEnabled }
    val perLesson = watch { App.settings.earnPerLessonMin }
    val perCard = watch { App.settings.earnPerCardSec }
    if (!bankOn) return
    val left = Progress.bankLeft(today) / 60
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SCREEN-TIME BANK", style = MaterialTheme.typography.labelMedium, color = extra.muted)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("$left", style = MaterialTheme.typography.displaySmall, color = if (left > 5) Brand.Mint else Brand.Rose)
                    Text(" min left", style = MaterialTheme.typography.titleMedium, color = extra.muted, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("+${(today?.earnedSec ?: 0) / 60} min earned", style = MaterialTheme.typography.labelLarge, color = Brand.Mint)
                Text("−${((today?.spentSec ?: 0) + 59) / 60} min spent", style = MaterialTheme.typography.labelLarge, color = extra.muted)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text("Distracting apps spend these minutes. Earn more: finish a lesson (+$perLesson min) or get a review card right (+${perCard / 60.0} min).",
            style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}

@Composable
private fun FocusCard(focusUntil: Long, now: Long) {
    val active = focusUntil > now
    Column {
        SectionTitle("Focus")
        AppCard(Modifier.fillMaxWidth()) {
            if (active) {
                val left = ((focusUntil - now) / 1000).toInt()
                Text("Focusing", style = MaterialTheme.typography.labelMedium, color = Brand.Mint)
                Text(Time.clock(left), style = MaterialTheme.typography.displaySmall)
                Text("Distracting apps are blocked until the timer ends.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(14.dp))
                GhostButton("End early") { Guard.endFocus(false) }
            } else if (remember(now / 30000) { Guard.scheduleActive() } != null) {
                val sched = Guard.scheduleActive()
                val left = ((Guard.blockEndsAt() - now) / 1000).toInt().coerceAtLeast(0)
                Text(sched?.name ?: "Schedule", style = MaterialTheme.typography.labelMedium, color = Brand.Mint)
                Text(Time.clock(left), style = MaterialTheme.typography.displaySmall)
                Text("A focus schedule is on. Distracting apps and sites are blocked until ${sched?.let { Time.hhmm(it.endMin) } ?: "it ends"}.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted)
            } else {
                Text("Block distracting apps while you work or study. Earn 1 XP per 5 minutes, plus 10 for finishing.",
                    style = MaterialTheme.typography.bodyMedium, color = extra.muted)
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(25, 50, 90).forEach { m ->
                        Box(Modifier.weight(1f)) { BigButton("$m min", color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            textColor = MaterialTheme.colorScheme.onSurface, height = 52.dp) { Guard.startFocus(m) } }
                    }
                }
            }
        }
    }
}
