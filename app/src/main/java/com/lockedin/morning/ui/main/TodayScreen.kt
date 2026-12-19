package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Assignment
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Style
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Pickups
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Grow
import com.lockedin.morning.learn.Homework
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.learn.Recall
import com.lockedin.morning.learn.Timetable
import com.lockedin.morning.learn.Year
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SkyBar
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

/** "Now" that ticks every second, for timers and status that isn't stored in a flow. */
@Composable
fun rememberNow(periodMs: Long = 1000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(periodMs); now = System.currentTimeMillis() } }
    return now
}

/** One thing that you can do now. */
private class Step(val title: String, val text: String, val button: String, val go: () -> Unit)

/**
 * Today, from the top: the sky of this hour with your day on the way of the sun, the one thing to do now, then the list
 * of the day.
 */
@Composable
fun TodayScreen(pad: PaddingValues, onSettings: () -> Unit, onReview: () -> Unit, onLearn: () -> Unit, onGrow: (String) -> Unit = {}) {
    val ctx = LocalContext.current
    val now = rememberNow()
    val min = minute()
    val waits = waits()
    val today by App.db.days().watch(Time.today()).collectAsState(null)
    val streak by produceState<Progress.Streak?>(null, today) { value = Progress.streak().also { Progress.noteStreak(it.days) } }
    val season = Year.season(Time.todayDate())
    val yearNew = watch { season != null && App.settings.yearSeen < season }
    val paused = watch { App.settings.isPaused() }
    val quiet = remember(now / 30000, paused) { Guard.inWorkHours() }
    val focusUntil = watch(App.lock) { App.lock.focusUntil }
    val guardOn = remember(now / 3000) { GuardService.isRunning() }
    val waitingFor = remember(now / 3000) { com.lockedin.morning.guard.Morning.run { if (GuardService.isRunning() && waiting()) nextAlarm() else 0L } }
    val sessions by App.db.study().all().collectAsState(emptyList())
    val examToday = watch { com.lockedin.morning.learn.Exams.today() }
    val examTomorrow = watch { com.lockedin.morning.learn.Exams.tomorrow() }
    val kitLeft = watch {
        val t = Time.todayDate()
        com.lockedin.morning.learn.Exams.all().filter { e ->
            val d = e.daysLeft(t)
            d == 0 || (d == 1 && Time.hour() >= 15)
        }.map { it to com.lockedin.morning.learn.Kit.packed(it.id).let { (a, b) -> b - a } }.filter { it.second > 0 }
    }
    val planNeeded = watch {
        val t = Time.todayDate()
        com.lockedin.morning.learn.Exams.all().filter { it.daysLeft(t) == 1 && !com.lockedin.morning.learn.Morning.has(it.id) }
    }
    val rereadDue = watch {
        val t = Time.todayDate()
        com.lockedin.morning.learn.Exams.all().filter { it.daysLeft(t) >= 1 }
            .map { it to com.lockedin.morning.learn.Reread.dueCount(it, t) }.filter { it.second > 0 }
    }
    val examTell = watch { com.lockedin.morning.learn.Exams.toTell() }
    val calmDue = watch { com.lockedin.morning.learn.Calm.due(Time.todayDate(), com.lockedin.morning.learn.Exams.all(), com.lockedin.morning.learn.Calm.today() != null) }
    var telling by remember { mutableStateOf<com.lockedin.morning.learn.Exams.Exam?>(null) }
    val plan = planOf(sessions, min)
    val list = rememberLazyListState()

    // While the sky is behind the clock, the icons up there are white.
    val sky by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 420 } }
    LaunchedEffect(sky) { SkyBar.value = sky }
    DisposableEffect(Unit) { onDispose { SkyBar.value = false } }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = pad.calculateBottomPadding() + 28.dp)) {
            item { Top(min, streak, plan, onSettings) { onGrow("timetable") } }
            fun part(top: Int = 14, content: @Composable () -> Unit) = item { Box(Modifier.padding(start = 20.dp, end = 20.dp, top = top.dp)) { content() } }
            if (!guardOn) part { Banner("Locked In is off", "Turn on the accessibility service, so that the lesson, the pause and focus work.", tone.Rose, "Turn on") { openAccessibility(ctx) } }
            if (paused) part {
                Banner("Paused", "No lock, pause or blocking for another ${Time.hm(((App.settings.pausedUntil - now) / 1000).coerceAtLeast(60))}.", tone.Gold, "Resume") { Guard.resume() }
            } else if (quiet) part { Banner("Quiet hours", "No lesson, pause or reminders until ${Time.hhmm(App.settings.workEndMin)}.", tone.Sky, null) {} }
            if (waitingFor > 0) part {
                val t = java.time.Instant.ofEpochMilli(waitingFor).atZone(Time.zone())
                Banner("Morning lock is waiting", "You have another alarm at ${Time.hhmm(t.hour * 60 + t.minute)}. The lock starts after it.", tone.Gold, null) {}
            }
            if (waits.any) part { RoomCards(waits) }
            examTell.firstOrNull()?.let { e -> part { Banner("How did ${e.title} go?", "Tell the app in 10 seconds. Your next exam goes better.", tone.Sky, "Tell") { telling = e } } }
            if (calmDue) part { Banner("Exams soon. How do you feel?", "Tell the app in 5 seconds. A short breathing session can help.", tone.Sky, "Check in") { onGrow("calm") } }
            examToday.forEach { e -> part { Banner("${e.title} exam today", "Warm up for 5 minutes with its hardest cards.", tone.Gold, "Warm up") { onGrow("warmup/${e.id}") } } }
            examTomorrow.forEach { e -> part { Banner("${e.title} exam tomorrow", "Cram its cards tonight. Missed cards come back until you know them.", tone.Gold, "Cram") { onGrow("cram/${e.id}") } } }
            kitLeft.forEach { (e, left) -> part { Banner("Pack for ${e.title}", "$left ${if (left == 1) "thing is" else "things are"} not in your bag yet.", tone.Sky, "Pack") { onGrow("kit/${e.id}") } } }
            planNeeded.forEach { e -> part { Banner("Plan your exam morning", "${e.title} is tomorrow. Work out when to wake up.", tone.Gold, "Plan") { onGrow("morning/${e.id}") } } }
            rereadDue.forEach { (e, n) -> part { Banner("Re-read for ${e.title}", if (n == 1) "1 chapter is due for another look." else "$n chapters are due for another look.", tone.Mint, "Re-read") { onGrow("reread/${e.id}") } } }
            part(4) { NowStep(plan, min, today, onReview, onGrow) }
            part { DayList(plan, sessions.filter { it.day == Time.today() }.sumOf { it.sec } / 60, today, onReview, onLearn, onGrow) }
            part { Score(today) }
            part { IdeaCard() }
            if (yearNew) part { com.lockedin.morning.ui.theme.Group { YearRow { onGrow("year") } } }
            part { FocusCard(focusUntil, now) }
            part { Quests(today) }
        }
        // When the sky is gone, scrolled text must not go under the clock.
        if (!sky) Spacer(Modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(MaterialTheme.colorScheme.background))
    }
    telling?.let { e -> TellExam(e) { telling = null } }
}

/** After an exam: how it went, and one thing to do differently. The app shows it when you add the next exam. */
@Composable
private fun TellExam(e: com.lockedin.morning.learn.Exams.Exam, onClose: () -> Unit) {
    var mood by remember { mutableStateOf(0) }
    var lesson by remember { mutableStateOf("") }
    var mark by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("How did ${e.title} go?") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Hard", "So-so", "Good").forEachIndexed { i, n -> com.lockedin.morning.ui.theme.SelectChip(n, mood == i + 1) { mood = i + 1 } }
                }
                Spacer(Modifier.height(14.dp))
                androidx.compose.material3.OutlinedTextField(lesson, { lesson = it.take(300) }, Modifier.fillMaxWidth(), minLines = 2,
                    label = { Text("Next time I will …") }, placeholder = { Text("start 2 weeks before") })
                Text("Optional. You see it when you add your next exam.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
                Spacer(Modifier.height(12.dp))
                androidx.compose.material3.OutlinedTextField(mark, { mark = it.filter { c -> c.isDigit() }.take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Your mark, if you know it") }, suffix = { Text("%") },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            }
        },
        confirmButton = { TextButton(enabled = mood > 0, onClick = { com.lockedin.morning.learn.Exams.tell(e.id, mood, lesson, mark.toIntOrNull() ?: -1); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Not now") } },
    )
}

// ---------------------------------------------------------------------- the sky

@Composable
private fun Top(min: Int, streak: Progress.Streak?, plan: Timetable.Plan, onSettings: () -> Unit, onPlan: () -> Unit) {
    val name = watch { App.settings.name }
    val classes = watch { Timetable.all() }
    val dow = Time.todayDate().dayOfWeek.value - 1
    val mine = classes.filter { it.on(dow) }.sortedBy { it.start }
    val spans = mine.map { Span(it.start, it.end, tint(it.name, classes), true) } + plan.blocks.map { Span(it.start, it.end, tint(it.need.name.substringAfter(' ').substringBefore(':'), classes), false) }
    val words = (mine.filter { it.start > min }.map { it.start to it.name } + plan.blocks.filter { it.start > min }.map { it.start to it.need.name.substringAfter(' ') }).minByOrNull { it.first }
    SkyScene(min, spans, Modifier.fillMaxWidth().height(330.dp).clickable(onClick = onPlan).semantics { contentDescription = "Your day. " + (words?.let { "Next: ${it.second} at ${Time.hhmm(it.first)}" } ?: "") }) {
        Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(Time.todayDate().format(DateTimeFormatter.ofPattern("EEEE d MMMM")), style = MaterialTheme.typography.titleSmall, color = Color.White.copy(alpha = 0.9f), modifier = Modifier.weight(1f))
                val n = streak?.days ?: 0
                Row(Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.2f)).padding(start = 8.dp, end = 12.dp, top = 5.dp, bottom = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, "Days in a row", Modifier.size(19.dp), tint = if (streak?.doneToday == true) Brand.Flame else Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.width(3.dp))
                    Text("$n", style = MaterialTheme.typography.titleMedium, color = Color.White)
                }
                IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings", tint = Color.White) }
            }
            Text(greeting(name), style = MaterialTheme.typography.headlineLarge, color = Color.White, maxLines = 1)
            if (words != null) Text("${words.second} at ${Time.hhmm(words.first)}", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f), maxLines = 1)
        }
    }
}

// ---------------------------------------------------------------------- the one thing to do now

/** Opens the study page with this subject and length. */
internal fun pick(key: String, min: Int) { App.settings.studySubject = key; Study.wantMin.value = min }

@Composable
private fun NowStep(plan: Timetable.Plan, min: Int, today: DayStat?, onReview: () -> Unit, onGrow: (String) -> Unit) {
    val ctx = LocalContext.current
    val s = App.settings
    val (doneToday, active) = watch(App.lock) { (App.lock.completedDay == Time.today()) to App.lock.active }
    val studyOn = watch(App.lock) { App.lock.studyOn }
    val lockOn = watch { s.lessonLock }
    val minM = watch { s.minMinutes }; val maxM = watch { s.maxMinutes }
    val queue by App.db.videos().queue().collectAsState(emptyList())
    val t0 = remember(min) { System.currentTimeMillis() }
    val due by remember(t0) { App.db.cards().dueCount(t0) }.collectAsState(0)
    val fresh by App.db.cards().newCount().collectAsState(0)
    val daily = watch { s.studyDaily }
    val leftSec = watch(App.lock) { Study.remainingSec() }
    var confirm by remember { mutableStateOf(false) }
    var skip by rememberSaveable { mutableIntStateOf(0) }
    val passed = (today?.lessons ?: 0) > 0

    val steps = buildList {
        val b = plan.blocks.firstOrNull()
        fun block(b: Timetable.Block) = Step(b.need.name.substringAfter(' '), "${b.min} min. ${b.need.why}.", "Study now") { pick(b.need.key, b.min); onGrow("study") }
        if (studyOn) add(Step("You study now", "The timer is on.", "Back to the timer") { Guard.open(ctx, Guard.SCREEN_STUDY) })
        if (active) add(Step("Your lesson is open", "Finish the video and the quiz.", "Continue lesson") { Guard.open(ctx, Guard.SCREEN_LESSON) })
        if (b != null && b.start <= min + 5) add(block(b))
        if (!passed && !active && !doneToday) add(Step("Today’s lesson", queue.firstOrNull()?.let { "Next in your queue: ${it.title}" } ?: "A video of $minM to $maxM min, then a short quiz.", "Start lesson") { if (lockOn) confirm = true else Guard.startLesson(ctx) })
        if (due > 0) add(Step(if (due == 1) "1 card is due" else "$due cards are due", "You are about to forget them. ${maxOf(1, minOf(due, 30) / 5)} min keeps them.", "Review cards", onReview))
        if (daily && leftSec > 0 && b == null) add(Step("Study ${(leftSec + 59) / 60} min", Study.label(chosenSubject()).substringAfter(' '), "Study now") { pick(chosenSubject(), 0); onGrow("study") })
        if (!passed && !active && doneToday) add(Step("You skipped the lesson", "It still counts if you do it today.", "Do it now") { Guard.startLesson(ctx, locking = false) })
        if (b != null && b.start > min + 5) add(block(b).let { Step(it.title, "Planned at ${Time.hhmm(b.start)}. You can start early.", "Start early", it.go) })
        if (fresh > 0 && due == 0) add(Step(if (fresh == 1) "1 new card" else "$fresh new cards", "See them once today, and they come back at the right time.", "Learn new cards", onReview))
    }
    Column(Modifier.fillMaxWidth()) {
        val x = steps.getOrNull(if (steps.isEmpty()) 0 else skip % steps.size)
        if (x == null) {
            Text("You are done for today", style = MaterialTheme.typography.headlineMedium)
            Text("Put the phone away. Your cards come back tomorrow.", style = MaterialTheme.typography.bodyMedium, color = extra.muted)
            TextButton(onClick = { Guard.startLesson(ctx, locking = false) }, contentPadding = PaddingValues(0.dp)) { Text("Do another lesson") }
        } else {
            Text(x.title, style = MaterialTheme.typography.headlineMedium, maxLines = 2)
            Text(x.text, style = MaterialTheme.typography.bodyMedium, color = extra.muted, maxLines = 3)
            Spacer(Modifier.height(14.dp))
            BigButton(x.button, onClick = x.go)
            if (steps.size > 1) TextButton(onClick = { skip++ }, Modifier.align(Alignment.CenterHorizontally)) { Text("Something else") }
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

// ---------------------------------------------------------------------- the list of the day

/** A round box to tick. With no [onChange], it only shows the state. */
@Composable
fun Tick(done: Boolean, label: String, onChange: ((Boolean) -> Unit)? = null) {
    val ctx = LocalContext.current
    Box(
        Modifier.size(24.dp).then(if (onChange != null) Modifier.toggleable(done, role = Role.Checkbox) { if (it) Haptics.tick(ctx); onChange(it) }.semantics { contentDescription = label } else Modifier)
            .clip(CircleShape).then(if (done) Modifier.background(tone.Mint) else Modifier.border(2.dp, extra.muted.copy(alpha = 0.7f), CircleShape)),
        contentAlignment = Alignment.Center,
    ) { if (done) Icon(Icons.Rounded.Check, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.background) }
}

@Composable
private fun DayList(plan: Timetable.Plan, studied: Int, today: DayStat?, onReview: () -> Unit, onLearn: () -> Unit, onGrow: (String) -> Unit) {
    val day = Time.today()
    val date = Time.todayDate()
    val lesson = (today?.lessons ?: 0) > 0
    val videos by App.db.videos().done().collectAsState(emptyList())
    val latest = videos.firstOrNull { !Recall.isStudy(it.id) }?.takeIf { Time.dayOf(it.completedAt) == day }
    val t0 = remember(today?.reviews) { System.currentTimeMillis() }
    val due by remember(t0) { App.db.cards().dueCount(t0) }.collectAsState(0)
    val reviews = today?.reviews ?: 0
    val tasks = watch { Homework.all() }.filter { it.open && it.daysLeft(date) <= 2 || it.done == day }.sortedBy { it.due }
    val exams = watch { Exams.coming() }.filter { it.daysLeft(date) <= 14 }
    val habits by App.db.grow().habits().collectAsState(emptyList())
    val marks by remember(day) { App.db.grow().marks(day) }.collectAsState(emptyList())
    val goal = watch { Grow.goal() }
    val exp = watch { Grow.experiment() }

    Column {
        SectionTitle("Your day")
        Group {
            LineRow(Icons.Rounded.PlayCircle, "Lesson", if (lesson) latest?.let { "${it.title}. ${it.quizScore} of ${it.quizTotal} right" } ?: "Done" else "A video and a quiz", faded = lesson, onClick = onLearn, end = { if (lesson) Tick(true, "Lesson") else More() })
            GroupLine()
            LineRow(Icons.Rounded.Style, if (due > 0) "$due cards to review" else "Cards", if (reviews > 0) "$reviews reviewed today" else if (due == 0) "Nothing is due" else null, faded = due == 0, onClick = onReview, end = { if (due == 0 && reviews > 0) Tick(true, "Cards") else More() })
            plan.blocks.forEach { b ->
                GroupLine()
                LineRow(Icons.AutoMirrored.Rounded.MenuBook, b.need.name.substringAfter(' '), "${b.min} min. ${b.need.why}", onClick = { pick(b.need.key, b.min); onGrow("study") }, end = { Text(Time.hhmm(b.start), style = MaterialTheme.typography.titleSmall) })
            }
            if (plan.blocks.isEmpty()) {
                GroupLine()
                LineRow(Icons.AutoMirrored.Rounded.MenuBook, "Study", if (studied > 0) "$studied min today" else "A timer that stops when people talk", onClick = { onGrow("study") }, end = { More() })
            }
            tasks.forEach { t ->
                GroupLine()
                LineRow(null, t.title, (if (t.subject.isEmpty()) "" else "${t.subject}, ") + if (t.open) t.dueIn(date) else "finished", faded = !t.open, onClick = { onGrow("homework") },
                    lead = { Icon(Icons.AutoMirrored.Rounded.Assignment, null, tint = if (!t.open) extra.muted else if (t.late(date)) tone.Rose else MaterialTheme.colorScheme.primary) },
                    end = { Tick(!t.open, "${t.title} is finished") { Homework.setDone(t.id, it) } })
            }
            exams.filter { e -> plan.blocks.none { it.need.key == e.key } }.forEach { e ->
                GroupLine()
                LineRow(Icons.Rounded.School, "${e.title} ${Exams.inDays(e.daysLeft(date))}", e.say(date), onClick = { onGrow("exam/${e.id}") }, end = { More() })
            }
            habits.filter { Grow.dueOn(it, date) }.forEach { h ->
                val on = marks.any { it.habitId == h.id && it.day == day && it.done }
                GroupLine()
                LineRow(null, h.name, if (h.cue.isNotBlank()) "After ${h.cue}" else null, faded = on, onClick = { onGrow("grow") }, lead = { Text(h.emoji) },
                    end = { Tick(on, h.name) { App.scope.launch { Grow.setHabit(h, it) } } })
            }
            GroupLine()
            val t = goal?.today()
            LineRow(Icons.Rounded.Spa, "Grow", when {
                goal != null && goal.reviewDue() -> "Week ${goal.week} is over. Plan the next one."
                goal != null && t == null -> "${goal.minutes} min: ${goal.steps.getOrElse(goal.next) { "" }}"
                exp != null -> if (exp.over()) "Your experiment is finished. See the result." else "Day ${exp.dayNumber()} of ${Grow.EXPERIMENT_DAYS}: ${exp.title}"
                goal != null -> if (t?.result == Grow.DONE) "Today’s step is done" else "Next step tomorrow"
                else -> "Goals, habits and a check-in"
            }, onClick = { onGrow("grow") }, end = { More() })
        }
    }
}

// ---------------------------------------------------------------------- numbers

@Composable
private fun Score(today: DayStat?) {
    val goal = watch { App.settings.dailyXpGoal }
    val bankOn = watch { App.settings.bankEnabled }
    val pickups = watch { Pickups.today() }
    val xp = today?.xp ?: 0
    val good by produceState(emptySet<String>(), today?.lessons, today?.reviews) {
        value = App.db.days().sinceNow(Time.format(Time.todayDate().minusDays(6))).filter { Progress.isGood(it) }.map { it.day }.toSet()
    }
    Column {
        SectionTitle("This week")
        AppCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (n in 6 downTo 0) {
                    val d = Time.todayDate().minusDays(n.toLong())
                    val on = Time.format(d) in good
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        SunMark(on, n == 0)
                        Text(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()), style = MaterialTheme.typography.labelMedium,
                            color = if (n == 0) MaterialTheme.colorScheme.onSurface else extra.muted, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row {
                Number("$xp", "of $goal XP", Modifier.weight(1f))
                if (bankOn) Number("${Progress.bankLeft(today) / 60}", "min of apps left", Modifier.weight(1f))
                Number("$pickups", "pickups", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Bar(xp.toFloat() / goal.coerceAtLeast(1), color = if (xp >= goal) tone.Mint else MaterialTheme.colorScheme.primary, height = 6.dp)
        }
    }
}

/** A good day is a sun with rays. Other days are an empty ring. */
@Composable
private fun SunMark(on: Boolean, today: Boolean) {
    val c = if (on) tone.Gold else extra.muted.copy(alpha = if (today) 0.8f else 0.4f)
    androidx.compose.foundation.Canvas(Modifier.size(30.dp)) {
        val r = size.minDimension * 0.22f
        if (!on) { drawCircle(c, r, style = androidx.compose.ui.graphics.drawscope.Stroke(1.6.dp.toPx())); return@Canvas }
        drawCircle(c, r)
        for (i in 0 until 8) {
            val a = i * Math.PI / 4
            fun p(k: Float) = androidx.compose.ui.geometry.Offset(center.x + (k * kotlin.math.cos(a)).toFloat(), center.y + (k * kotlin.math.sin(a)).toFloat())
            drawLine(c, p(r * 1.45f), p(r * 2f), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
        }
    }
}

@Composable
private fun Number(value: String, label: String, modifier: Modifier) = Column(modifier) {
    Text(value, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
    Text(label, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1)
}

@Composable
fun Banner(title: String, text: String, color: Color, action: String?, onAction: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(MaterialTheme.shapes.medium).background(color.copy(alpha = 0.14f)).padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = color)
            Text(text, style = MaterialTheme.typography.bodySmall)
        }
        if (action != null) TextButton(onClick = onAction) { Text(action, color = color, fontWeight = FontWeight.Bold) }
    }
}

/** One idea from a lesson, to use today. */
@Composable
private fun IdeaCard() {
    val day = Time.today()
    val used = watch { App.settings.ideaDay }
    val idea by produceState<Grow.UseIdea?>(null, day) { value = Grow.ideaOfTheDay() }
    val i = idea ?: return
    if (used == day) return
    Column {
        SectionTitle("Use it today")
        AppCard(Modifier.fillMaxWidth()) {
            Text(i.text, style = MaterialTheme.typography.bodyLarge, maxLines = 5)
            TextButton(onClick = { Grow.ideaDone(i.text) }, Modifier.align(Alignment.End)) { Text("I did it") }
        }
    }
}

@Composable
private fun Quests(today: DayStat?) {
    val quests = Progress.quests(today)
    val done = quests.count { it.done }
    Column {
        SectionTitle(if (done == quests.size) "Quests done, +${Progress.CHEST_XP} XP" else "Quests")
        Group {
            quests.forEachIndexed { i, q ->
                if (i > 0) GroupLine()
                LineRow(null, q.title, if (q.done) null else "${q.progress.coerceAtMost(q.target)} of ${q.target}", faded = q.done, lead = { Tick(q.done, q.title) },
                    end = { Text("+${q.xp} XP", style = MaterialTheme.typography.labelLarge, color = if (q.done) tone.Gold else extra.muted) })
            }
        }
    }
}

@Composable
private fun FocusCard(focusUntil: Long, now: Long) {
    val active = focusUntil > now
    val task = watch(App.lock) { App.lock.focusTask }
    val sched = remember(now / 30000) { Guard.scheduleActive() }
    Column {
        SectionTitle("Block distracting apps")
        AppCard(Modifier.fillMaxWidth()) {
            if (active) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Time.clock(((focusUntil - now) / 1000).toInt()), style = MaterialTheme.typography.displaySmall)
                    Text(task.ifBlank { "Focus" }, style = MaterialTheme.typography.titleSmall, color = tone.Mint, maxLines = 1)
                }
                TextButton(onClick = { Guard.endFocus(false) }) { Text("End") }
            } else if (sched != null) {
                Text(Time.clock(((Guard.blockEndsAt() - now) / 1000).toInt().coerceAtLeast(0)), style = MaterialTheme.typography.displaySmall)
                Text(sched.name, style = MaterialTheme.typography.titleSmall, color = tone.Mint)
            } else {
                var t by remember { mutableStateOf("") }
                androidx.compose.foundation.text.BasicTextField(
                    t, { t = it.take(60) }, singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(MaterialTheme.colorScheme.primary),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(extra.cardHigh).padding(14.dp),
                    decorationBox = { inner -> if (t.isEmpty()) Text("What do you work on?", color = extra.muted); inner() },
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(25, 50, 90).forEach { m ->
                        BigButton("$m min", Modifier.weight(1f), color = extra.cardHigh, textColor = MaterialTheme.colorScheme.onSurface, height = 48.dp) { App.lock.focusTask = t.trim(); Guard.startFocus(m) }
                    }
                }
            }
        }
    }
}
