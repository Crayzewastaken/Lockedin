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
import com.lockedin.morning.core.Pickups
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
fun TodayScreen(pad: PaddingValues, onSettings: () -> Unit, onReview: () -> Unit, onLearn: () -> Unit, onGrow: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val waits = waits()
    val today by App.db.days().watch(Time.today()).collectAsState(null)
    val streak by produceState<Progress.Streak?>(null, today) { value = Progress.streak().also { Progress.noteStreak(it.days) } }
    val exam = watch { com.lockedin.morning.learn.Exams.coming().firstOrNull() }
    val season = com.lockedin.morning.learn.Year.season(Time.todayDate())
    val yearNew = watch { season != null && App.settings.yearSeen < season }
    val name = watch { App.settings.name }
    val paused = watch { App.settings.isPaused() }
    val quiet = remember(now / 30000, paused) { Guard.inWorkHours() }
    val lockTick = watch(App.lock) { App.lock.completedDay to App.lock.active }
    val focusUntil = watch(App.lock) { App.lock.focusUntil }
    val guardOn = remember(now / 3000) { GuardService.isRunning() }
    val waitingFor = remember(now / 3000) { com.lockedin.morning.guard.Morning.run { if (GuardService.isRunning() && waiting()) nextAlarm() else 0L } }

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
        item { HeaderStats(streak, today) }
        if (!guardOn) item {
            Banner("Locked In is off", "Turn on the accessibility service so the lesson, gate and focus can work.", Brand.Rose, "Turn on") { openAccessibility(ctx) }
        }
        if (paused) item {
            Banner("Paused", "No lesson lock, gate or focus blocking for another ${Time.hm(((App.settings.pausedUntil - now) / 1000).coerceAtLeast(60))}.",
                Brand.Gold, "Resume") { Guard.resume() }
        } else if (quiet) item {
            Banner("Quiet hours", "No lesson, gate or reminders until ${Time.hhmm(App.settings.workEndMin)}.",
                Brand.Sky, null) {}
        }
        if (waitingFor > 0) item {
            val t = java.time.Instant.ofEpochMilli(waitingFor).atZone(Time.zone())
            Banner("Morning lock is waiting", "You have another alarm at ${Time.hhmm(t.hour * 60 + t.minute)}. The lock starts after it.", Brand.Gold, null) {}
        }
        item { LessonCard(lockTick.first == Time.today(), lockTick.second, today, onLearn) }
        if (waits.any) item { RoomCards(waits) }
        item { StudyCard { onGrow("study") } }
        if (exam != null) item { ExamCard(exam) { onGrow("exam/${exam.id}") } }
        item { GrowCard(onGrow) }
        if (yearNew) item { YearCard { onGrow("year") } }
        item { QuestsCard(today) }
        item { ReviewCard(onReview) }
        item { FocusCard(focusUntil, now) }
    }
}

@Composable
private fun HeaderStats(streak: Progress.Streak?, today: DayStat?) {
    val goal = watch { App.settings.dailyXpGoal }
    val bankOn = watch { App.settings.bankEnabled }
    val pickups = watch { Pickups.today() }
    val xp = today?.xp ?: 0
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MiniStat("🔥", "${streak?.days ?: 0}", "streak", Modifier.weight(1f), if (streak?.doneToday == true) Brand.Flame else null)
            MiniStat("⚡", "$xp", "of $goal XP", Modifier.weight(1f), Brand.Gold)
            if (bankOn) {
                val left = Progress.bankLeft(today) / 60
                MiniStat("⏳", "$left", "min left", Modifier.weight(1f), if (left > 5) Brand.Mint else Brand.Rose)
            }
            MiniStat("📱", "$pickups", "pickups", Modifier.weight(1f))
        }
        Spacer(Modifier.height(12.dp))
        Bar(xp.toFloat() / goal.coerceAtLeast(1), color = if (xp >= goal) Brand.Mint else Brand.Gold, height = 6.dp)
        WeekDots(today)
        if (streak?.atRisk == true) {
            Text("Your streak ends at midnight. Do a lesson or 10 reviews.", style = MaterialTheme.typography.bodySmall,
                color = Brand.Flame, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** The last 7 days as dots: filled on a good day (a lesson or 10+ reviews). */
@Composable
private fun WeekDots(today: DayStat?) {
    val good by produceState(emptySet<String>(), today?.lessons, today?.reviews) {
        value = App.db.days().sinceNow(Time.format(Time.todayDate().minusDays(6)))
            .filter { Progress.isGood(it) }.map { it.day }.toSet()
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (n in 6 downTo 0) {
            val d = Time.todayDate().minusDays(n.toLong())
            val on = Time.format(d) in good
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(10.dp).clip(CircleShape)
                        .background(if (on) Brand.Mint else extra.muted.copy(alpha = if (n == 0) 0.45f else 0.2f)),
                )
                Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()),
                    style = MaterialTheme.typography.labelSmall, color = if (n == 0) MaterialTheme.colorScheme.onSurface else extra.muted,
                    modifier = Modifier.padding(top = 2.dp))
            }
        }
    }
}

@Composable
private fun MiniStat(emoji: String, value: String, label: String, modifier: Modifier, color: Color? = null) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 18.sp)
            Spacer(Modifier.width(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge, color = color ?: MaterialTheme.colorScheme.onSurface, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = extra.muted, maxLines = 1)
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
    val latest = done.firstOrNull { !com.lockedin.morning.learn.Recall.isStudy(it.id) }?.takeIf { Time.dayOf(it.completedAt) == Time.today() }
    var confirm by remember { mutableStateOf(false) }
    val passed = (today?.lessons ?: 0) > 0
    val finished = passed || (doneToday && latest != null)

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
                doneToday && !active -> {
                    Text("Skipped today.", style = MaterialTheme.typography.headlineSmall, color = Color.White)
                    Text("It still counts if you do it now.", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(14.dp))
                    BigButton("Do it now", color = Color.White, textColor = com.lockedin.morning.ui.theme.LocalHero.current[1]) { Guard.startLesson(ctx, locking = false) }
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
                        else "A $minM–$maxM min video, then a short quiz.",
                        style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f), maxLines = 3,
                    )
                    Spacer(Modifier.height(16.dp))
                    BigButton("Start lesson", color = Color.White, textColor = com.lockedin.morning.ui.theme.LocalHero.current[1]) { if (lockOn) confirm = true else Guard.startLesson(ctx) }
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
    val done = quests.count { it.done }
    AppCard(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Quests", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(if (done == quests.size) "🎁 +${Progress.CHEST_XP} XP" else "$done/${quests.size}", style = MaterialTheme.typography.labelLarge,
                color = if (done == quests.size) Brand.Gold else extra.muted)
        }
        quests.forEach { q ->
            Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (q.done) "✓" else "○", color = if (q.done) Brand.Mint else extra.muted, fontWeight = FontWeight.Bold,
                    modifier = Modifier.width(22.dp))
                Text(q.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f),
                    color = if (q.done) extra.muted else MaterialTheme.colorScheme.onSurface)
                Text(if (q.done) "+${q.xp}" else "${q.progress.coerceAtMost(q.target)}/${q.target}",
                    style = MaterialTheme.typography.labelMedium, color = if (q.done) Brand.Gold else extra.muted)
            }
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
                if (fresh > 0) Text("$fresh new", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
            Pill(if (due + fresh > 0) "Review" else "Open")
        }
    }
}

@Composable
private fun FocusCard(focusUntil: Long, now: Long) {
    val active = focusUntil > now
    val task = watch(App.lock) { App.lock.focusTask }
    AppCard(Modifier.fillMaxWidth()) {
        if (active) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(task.ifBlank { "Focusing" }, style = MaterialTheme.typography.labelLarge, color = Brand.Mint, maxLines = 1)
                    Text(Time.clock(((focusUntil - now) / 1000).toInt()), style = MaterialTheme.typography.headlineMedium)
                }
                TextButton(onClick = { Guard.endFocus(false) }) { Text("End") }
            }
        } else if (remember(now / 30000) { Guard.scheduleActive() } != null) {
            val sched = Guard.scheduleActive()
            Text(sched?.name ?: "Schedule", style = MaterialTheme.typography.labelLarge, color = Brand.Mint)
            Text(Time.clock(((Guard.blockEndsAt() - now) / 1000).toInt().coerceAtLeast(0)), style = MaterialTheme.typography.headlineMedium)
        } else {
            var t by remember { mutableStateOf("") }
            Text("Focus", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(10.dp))
            androidx.compose.foundation.text.BasicTextField(
                t, { t = it.take(60) }, singleLine = true,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(extra.cardHigh).padding(12.dp),
                decorationBox = { inner -> if (t.isEmpty()) Text("What are you working on?", style = MaterialTheme.typography.bodyMedium, color = extra.muted); inner() },
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50, 90).forEach { m ->
                    Box(Modifier.weight(1f)) { BigButton("$m min", color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        textColor = MaterialTheme.colorScheme.onSurface, height = 46.dp) { App.lock.focusTask = t.trim(); Guard.startFocus(m) } }
                }
            }
        }
    }
}
