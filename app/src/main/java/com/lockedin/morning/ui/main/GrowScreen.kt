package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Checkin
import com.lockedin.morning.data.Habit
import com.lockedin.morning.data.HabitMark
import com.lockedin.morning.learn.Ai
import com.lockedin.morning.learn.Grow
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DAY_LETTERS = listOf("M", "T", "W", "T", "F", "S", "S")
private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

// ---------------------------------------------------------------------- Today card

/** On Today: the goal step, today's habits and one idea from a lesson. */
@Composable
fun GrowCard(onOpen: (String) -> Unit) {
    val day = Time.today()
    val goal = watch { Grow.goal() }
    val habits by App.db.grow().habits().collectAsState(null)
    val marks by remember(day) { App.db.grow().marks(day) }.collectAsState(emptyList())
    val exp = watch { Grow.experiment() }
    val ideaDay = watch { App.settings.ideaDay }
    val idea by produceState<Grow.UseIdea?>(null, day) { value = Grow.ideaOfTheDay() }
    val list = habits ?: return
    val due = list.filter { Grow.dueOn(it, Time.todayDate()) }

    AppCard(Modifier.fillMaxWidth(), onClick = { onOpen("grow") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.lockedin.morning.ui.theme.PicText("🌱 Grow", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Pill("Open")
        }
        if (goal == null && list.isEmpty() && exp == null)
            Text("Pick a goal, a habit or a 7-day experiment. Small steps, one day at a time.", style = MaterialTheme.typography.bodySmall,
                color = extra.muted, modifier = Modifier.padding(top = 6.dp))
        if (goal != null) {
            val t = goal.today()
            Text(when {
                goal.reviewDue() -> "🎯 Week ${goal.week} is over. Plan the next one."
                t != null -> "🎯 " + if (t.result == Grow.DONE) "Today's step is done." else "Next step tomorrow."
                else -> "🎯 ${goal.minutes} min: ${goal.steps.getOrElse(goal.next) { "" }}"
            }, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        }
        if (exp != null) Text(if (exp.over()) "🧪 Your experiment is finished. See the result." else "🧪 Day ${exp.dayNumber()} of ${Grow.EXPERIMENT_DAYS}: ${exp.title}",
            style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp))
        due.forEach { h -> HabitRow(h, marks.any { it.habitId == h.id && it.day == day && it.done }) }
        val i = idea
        if (i != null && ideaDay != day) Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                com.lockedin.morning.ui.theme.PicText("💡 Use it today", style = MaterialTheme.typography.labelMedium, color = tone.Gold)
                Text(i.text, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
            }
            TextButton(onClick = { Grow.ideaDone(i.text) }) { Text("I did it") }
        }
    }
}

@Composable
internal fun HabitRow(h: Habit, done: Boolean, sub: String? = null, onEdit: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    val line = sub ?: if (h.cue.isNotBlank()) "After ${h.cue}" else null
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).toggleable(done, role = Role.Checkbox) {
                if (it) Haptics.tick(ctx)
                App.scope.launch { Grow.setHabit(h, it) }
            }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (done) tone.Mint else extra.muted.copy(alpha = 0.25f)), contentAlignment = Alignment.Center) {
                if (done) Text("✓", color = Brand.Ink, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyMedium, color = if (done) extra.muted else MaterialTheme.colorScheme.onSurface)
                if (line != null) Text(line, style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        if (onEdit != null) TextButton(onClick = onEdit) { Text("Edit") }
    }
}

// ---------------------------------------------------------------------- the screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GrowPage(title: String, onBack: () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(title = { Text(title, style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
        },
        content = content,
    )
}

@Composable
fun GrowScreen(onBack: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Grow", onBack) { pad ->
    LazyColumn(
        Modifier.fillMaxSize().padding(pad).imePadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Tile("💬", "Coach", "Talk it through", Modifier.weight(1f)) { onOpen("coach") }
                Tile("🌬️", "Breathe", "1 to 5 calm minutes", Modifier.weight(1f)) { onOpen("calm") }
            }
        }
        item { GoalSection() }
        item { HabitsSection() }
        item { CheckinSection() }
        item { ExperimentSection() }
        item { HelpsSection() }
    }
}

@Composable
private fun Tile(emoji: String, title: String, sub: String, modifier: Modifier, onClick: () -> Unit) {
    AppCard(modifier, onClick = onClick) {
        com.lockedin.morning.ui.theme.Pic(emoji, 26.dp)
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp))
        Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}

// ---------------------------------------------------------------------- goal

@Composable
private fun GoalSection() {
    val goal = watch { Grow.goal() }
    val scope = rememberCoroutineScope()
    var edit by remember { mutableStateOf(false) }
    var drop by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    SectionTitle("Goal", action = if (goal != null) "End goal" else null) { drop = true }
    AppCard(Modifier.fillMaxWidth()) {
        if (goal == null) {
            Text("What do you want to get better at?", style = MaterialTheme.typography.titleMedium)
            Text("You get one small step a day. The plan changes each week to fit what worked.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            Spacer(Modifier.height(12.dp))
            BigButton("Set a goal", height = 50.dp) { edit = true }
            return@AppCard
        }
        val t = goal.today()
        val done = goal.thisWeek().count { it.result == Grow.DONE }
        Text(goal.title, style = MaterialTheme.typography.titleLarge)
        if (goal.why.isNotBlank()) Text("Because: ${goal.why}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        Row(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
            Text("Week ${goal.week}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("$done of ${goal.perWeek} steps", style = MaterialTheme.typography.labelLarge, color = extra.muted)
        }
        Bar(done.toFloat() / goal.perWeek, color = tone.Mint)
        if (goal.learned.isNotBlank()) com.lockedin.morning.ui.theme.PicText("🔁 ${goal.learned}", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp))
        Spacer(Modifier.height(14.dp))
        when {
            goal.reviewDue() -> {
                Text("Week ${goal.week} is over", style = MaterialTheme.typography.titleMedium)
                Text("You did $done of ${goal.perWeek} steps. The next plan uses what worked and what did not.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(12.dp))
                if (busy) Busy("Planning your week…")
                else BigButton("Plan next week", height = 50.dp) {
                    busy = true
                    scope.launch { withContext(Dispatchers.IO) { Grow.replan() }; busy = false }
                }
            }
            t != null -> {
                Text(when (t.result) {
                    Grow.DONE -> "✓ Done today. " + goal.totalDone().let { if (it == 1) "Your first step." else "$it steps in total." }
                    Grow.HARD -> "That step comes back tomorrow, at ${goal.minutes} minutes."
                    else -> "No problem. The same step comes back tomorrow."
                }, style = MaterialTheme.typography.bodyMedium, color = if (t.result == Grow.DONE) tone.Mint else MaterialTheme.colorScheme.onSurface)
                TextButton(onClick = { Grow.undoToday() }, contentPadding = PaddingValues(0.dp)) { Text("Undo") }
            }
            else -> {
                Text("Today, ${goal.minutes} min", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                Text(goal.steps.getOrElse(goal.next) { "" }, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp, bottom = 12.dp))
                BigButton("Done", height = 50.dp) { Grow.record(Grow.DONE) }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("Too hard", Modifier.weight(1f)) { Grow.record(Grow.HARD) }
                    GhostButton("Not today", Modifier.weight(1f)) { Grow.record(Grow.SKIP) }
                }
            }
        }
    }
    if (edit) GoalDialog { edit = false }
    if (drop) AlertDialog(
        onDismissRequest = { drop = false },
        title = { Text("End this goal?") },
        text = { Text("The plan and its steps are removed. Your XP stays.") },
        confirmButton = { TextButton(onClick = { drop = false; Grow.save(null) }) { Text("End goal") } },
        dismissButton = { TextButton(onClick = { drop = false }) { Text("Keep it") } },
    )
}

@Composable
private fun Busy(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
    Spacer(Modifier.width(12.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun GoalDialog(onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    var minutes by remember { mutableIntStateOf(10) }
    var per by remember { mutableIntStateOf(5) }
    var busy by remember { mutableStateOf<String?>(null) }
    var questions by remember { mutableStateOf(emptyList<String>()) }
    var answers by remember { mutableStateOf(emptyList<String>()) }

    fun make() {
        busy = "Making your plan…"
        val about = questions.zip(answers).filter { it.second.isNotBlank() }.joinToString("\n") { "${it.first} ${it.second.trim()}" }
        // Outlives the dialog, so leaving the app does not lose the goal.
        App.scope.launch { Grow.start(title, why, minutes, per, about) }.invokeOnCompletion { scope.launch { onClose() } }
    }

    AlertDialog(
        onDismissRequest = { if (busy == null) onClose() },
        title = { Text(if (questions.isEmpty()) "Set a goal" else "Two quick things".takeIf { questions.size > 1 } ?: "One quick thing") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                val b = busy
                if (b != null) Busy(b)
                else if (questions.isNotEmpty()) questions.forEachIndexed { i, q ->
                    Text(q, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                    OutlinedTextField(answers[i], { v -> answers = answers.toMutableList().also { it[i] = v.take(200) } }, Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp))
                } else {
                    OutlinedTextField(title, { title = it.take(100) }, Modifier.fillMaxWidth(), label = { Text("I want to…") },
                        placeholder = { Text("run 5 km, read more, sleep by 11") }, shape = RoundedCornerShape(14.dp))
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(why, { why = it.take(160) }, Modifier.fillMaxWidth(), label = { Text("Because… (optional)") }, shape = RoundedCornerShape(14.dp))
                    Text("Time for each step", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    Choices(listOf(5, 10, 20, 30), minutes, { "$it min" }) { minutes = it }
                    Text("Days a week", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                    Choices(listOf(3, 5, 7), per, { "$it" }) { per = it }
                }
            }
        },
        confirmButton = {
            if (busy == null) TextButton(enabled = title.isNotBlank(), onClick = {
                if (questions.isNotEmpty() || !Ai.configured()) make()
                else {
                    busy = "Reading your goal…"
                    scope.launch {
                        val q = withContext(Dispatchers.IO) { Grow.questions(title, why) }
                        if (q.isEmpty()) make() else { answers = q.map { "" }; questions = q; busy = null }
                    }
                }
            }) { Text(if (questions.isEmpty()) "Make my plan" else "Continue") }
        },
        dismissButton = { if (busy == null) TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Choices(all: List<T>, value: T, label: (T) -> String, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        all.forEach { SelectChip(label(it), it == value) { onPick(it) } }
    }
}

// ---------------------------------------------------------------------- habits

@Composable
private fun HabitsSection() {
    val day = Time.today()
    val habits by App.db.grow().habits().collectAsState(emptyList())
    val marks by remember(day) { App.db.grow().marks(Time.daysAgo(400)) }.collectAsState(emptyList())
    var edit by remember { mutableStateOf<Habit?>(null) }
    val new = Habit(name = "", createdDay = day)
    SectionTitle("Habits", action = "Add") { edit = new }
    AppCard(Modifier.fillMaxWidth()) {
        if (habits.isEmpty()) {
            Text("Small things you do most days. Start with one.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            GhostButton("Add a habit") { edit = new }
        }
        habits.forEach { h ->
            val mine = marks.filter { it.habitId == h.id && it.done }
            val due = Grow.dueOn(h, Time.todayDate())
            val streak = remember(mine, h, day) {
                Grow.habitStreak(h.days, Time.parse(h.createdDay) ?: Time.todayDate(), mine.mapNotNull { Time.parse(it.day) }.toSet(), Time.todayDate())
            }
            val sub = listOfNotNull(
                h.cue.takeIf { it.isNotBlank() }?.let { "After $it" },
                if (streak > 1) "🔥 $streak in a row" else null,
                if (!due) "Not planned today" else null,
            ).joinToString(", ").ifBlank { null }
            HabitRow(h, mine.any { it.day == day }, sub) { edit = h }
            HabitWeek(h, mine)
        }
    }
    edit?.let { HabitDialog(it) { edit = null } }
}

/** The last 7 days of one habit. */
@Composable
private fun HabitWeek(h: Habit, done: List<HabitMark>) {
    val days = done.map { it.day }.toSet()
    val count = (0L..6L).count { Time.daysAgo(it) in days }
    Row(Modifier.padding(start = 38.dp, bottom = 8.dp).semantics { contentDescription = "Done on $count of the last 7 days" }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (n in 6 downTo 0) {
            val d = Time.todayDate().minusDays(n.toLong())
            val on = Time.format(d) in days
            Box(Modifier.size(width = 18.dp, height = 6.dp).clip(CircleShape)
                .background(if (on) tone.Mint else extra.muted.copy(alpha = if (Grow.dueOn(h, d) && Time.format(d) >= h.createdDay) 0.35f else 0.12f)))
        }
    }
}

@Composable
private fun HabitDialog(h: Habit, onClose: () -> Unit) {
    val new = h.id == 0L
    var name by remember { mutableStateOf(h.name) }
    var emoji by remember { mutableStateOf(h.emoji) }
    var cue by remember { mutableStateOf(h.cue) }
    var days by remember { mutableIntStateOf(h.days) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (new) "Add a habit" else "Edit habit") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("Habit") }, singleLine = true, shape = RoundedCornerShape(14.dp))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(cue, { cue = it.take(60) }, Modifier.fillMaxWidth(), label = { Text("After… (optional)") }, placeholder = { Text("I make coffee") },
                    singleLine = true, shape = RoundedCornerShape(14.dp))
                Text("Days", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    DAY_LETTERS.forEachIndexed { i, l ->
                        val on = days and (1 shl i) != 0
                        Box(Modifier.size(38.dp).clip(CircleShape).background(if (on) MaterialTheme.colorScheme.primary else extra.cardHigh)
                            .toggleable(on, role = Role.Checkbox) { days = days xor (1 shl i) }.semantics { contentDescription = DAY_NAMES[i] }, contentAlignment = Alignment.Center) {
                            Text(l, style = MaterialTheme.typography.labelLarge, color = if (on) MaterialTheme.colorScheme.onPrimary else extra.muted)
                        }
                    }
                }
                if (new) {
                    Text("Ideas", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
                    Grow.HABIT_IDEAS.forEach { i ->
                        Text("${i.emoji} ${i.name}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable { name = i.name; emoji = i.emoji; cue = i.cue }.padding(vertical = 10.dp))
                    }
                } else TextButton(onClick = { App.scope.launch { App.db.grow().upsert(h.copy(archived = true)) }; onClose() },
                    contentPadding = PaddingValues(0.dp), modifier = Modifier.padding(top = 8.dp)) { Text("Remove habit", color = tone.Rose) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && days != 0, onClick = {
                val e = if (Grow.HABIT_IDEAS.any { it.emoji == emoji && it.name != name.trim() } && new) "✅" else emoji
                App.scope.launch { App.db.grow().upsert(h.copy(name = name.trim(), emoji = e, cue = cue.trim(), days = days)) }
                onClose()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------- check-in

@Composable
private fun CheckinSection() {
    val day = Time.today()
    val all by remember(day) { App.db.grow().checkins(Time.daysAgo(6)) }.collectAsState(null)
    val list = all ?: return
    val saved = list.firstOrNull { it.day == day }
    var open by remember(day) { mutableStateOf(false) }
    SectionTitle("Check-in", action = if (saved != null && !open) "Change" else null) { open = true }
    AppCard(Modifier.fillMaxWidth()) {
        if (saved != null && !open) {
            Text("✓ Checked in today", style = MaterialTheme.typography.titleMedium, color = tone.Mint)
            if (saved.note.isNotBlank()) Text("\"${saved.note}\"", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            WeekFaces(list)
            return@AppCard
        }
        var mood by remember(day) { mutableIntStateOf(saved?.mood ?: 0) }
        var energy by remember(day) { mutableIntStateOf(saved?.energy ?: 0) }
        var sleep by remember(day) { mutableIntStateOf(saved?.sleep ?: 0) }
        var note by remember(day) { mutableStateOf(saved?.note ?: "") }
        Scale("How was your day?", MOODS, mood) { mood = it }
        Scale("Energy", ENERGY, energy) { energy = it }
        Scale("Last night's sleep", SLEEP, sleep) { sleep = it }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("One good thing today (optional)") }, shape = RoundedCornerShape(14.dp),
            trailingIcon = { MicButton { t -> note = "$note $t".trim().take(500) } })
        Text("Only on this phone and in your backups.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
        Spacer(Modifier.height(12.dp))
        BigButton("Save", height = 50.dp, enabled = mood > 0) {
            App.scope.launch { Grow.checkIn(Checkin(day, mood, energy, sleep, note.trim())) }
            open = false
        }
    }
}

private val MOODS = listOf("😞" to "Bad", "😕" to "Not great", "😐" to "Okay", "🙂" to "Good", "😄" to "Great")
private val ENERGY = listOf("🪫" to "Empty", "🥱" to "Low", "😌" to "Okay", "⚡" to "High", "🚀" to "Very high")
private val SLEEP = listOf("😵" to "Very bad", "😪" to "Bad", "😴" to "Okay", "🌙" to "Good", "🌟" to "Great")

@Composable
private fun Scale(title: String, options: List<Pair<String, String>>, value: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(top = 10.dp, bottom = 6.dp)) {
        Text(title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        if (value > 0) Text(options[value - 1].second, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEachIndexed { i, (e, name) ->
            val on = value == i + 1
            Box(Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(14.dp))
                .background(if (on) MaterialTheme.colorScheme.primary.copy(alpha = 0.35f) else extra.cardHigh)
                .selectable(on, role = Role.RadioButton) { onPick(i + 1) }.semantics { contentDescription = "$title: $name" }, contentAlignment = Alignment.Center) {
                Text(e, fontSize = 22.sp)
            }
        }
    }
}

@Composable
private fun WeekFaces(list: List<Checkin>) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        for (n in 6 downTo 0) {
            val d = Time.todayDate().minusDays(n.toLong())
            val m = list.firstOrNull { it.day == Time.format(d) }?.mood ?: 0
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (m > 0) MOODS[m - 1].first else "·", fontSize = 20.sp, color = extra.muted, textAlign = TextAlign.Center)
                Text(DAY_LETTERS[d.dayOfWeek.value - 1], style = MaterialTheme.typography.labelSmall, color = extra.muted)
            }
        }
    }
}

// ---------------------------------------------------------------------- experiments

@Composable
private fun ExperimentSection() {
    val all = watch { Grow.experiments() }
    val cur = all.lastOrNull { !it.closed }
    var pick by remember { mutableStateOf(false) }
    var stop by remember { mutableStateOf(false) }
    SectionTitle("7-day experiment", action = if (cur != null && !cur.over()) "Stop" else null) { stop = true }
    AppCard(Modifier.fillMaxWidth()) {
        if (cur == null) {
            Text("Change one thing for a week. Then see if it helped you.", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            GhostButton("Pick an experiment") { pick = true }
        } else {
            val out by produceState<Grow.Outcome?>(null, cur, Time.today()) { value = Grow.outcome(cur) }
            Text(cur.title, style = MaterialTheme.typography.titleMedium)
            if (cur.over()) {
                val o = out ?: return@AppCard
                val text = Grow.resultText(cur.metric, o)
                Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 8.dp),
                    color = if (o.verdict == Grow.Verdict.HELPED) tone.Mint else MaterialTheme.colorScheme.onSurface)
                Text("You did it on ${cur.did.size} of ${Grow.EXPERIMENT_DAYS} days. One week is a hint, not proof.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(12.dp))
                BigButton("Keep it as a habit", height = 50.dp) {
                    val e = Grow.EXPERIMENTS.firstOrNull { it.title == cur.title }?.emoji ?: "🧪"
                    App.scope.launch { App.db.grow().upsert(Habit(name = cur.title, emoji = e, createdDay = Time.today())) }
                    Grow.closeExperiment(text)
                }
                Spacer(Modifier.height(8.dp))
                GhostButton("Finish") { Grow.closeExperiment(text) }
            } else {
                Text("Day ${cur.dayNumber()} of ${Grow.EXPERIMENT_DAYS}, watching ${cur.metric.label}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Spacer(Modifier.height(8.dp))
                Bar(cur.dayNumber().toFloat() / Grow.EXPERIMENT_DAYS, color = tone.Sky)
                SwitchRow("I did it today", Time.today() in cur.did) { Grow.markExperiment(it) }
                out?.takeIf { it.verdict != Grow.Verdict.UNKNOWN }?.let {
                    Text("So far: ${Grow.num(cur.metric, it.before)} → ${Grow.num(cur.metric, it.after)} a day", style = MaterialTheme.typography.bodyMedium)
                }
                if (cur.metric.checkin) Text("Check in each day, or there is nothing to compare.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        val past = all.filter { it.closed }.takeLast(5).reversed()
        if (past.isNotEmpty()) Text("Past experiments", style = MaterialTheme.typography.labelLarge, color = extra.muted, modifier = Modifier.padding(top = 16.dp))
        past.forEach {
            Text(it.title, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
            Text(it.result, style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
    }
    if (pick) ExperimentDialog { pick = false }
    if (stop) AlertDialog(
        onDismissRequest = { stop = false },
        title = { Text("Stop this experiment?") },
        text = { Text("It is removed, and there is no result.") },
        confirmButton = { TextButton(onClick = { stop = false; Grow.closeExperiment("") }) { Text("Stop") } },
        dismissButton = { TextButton(onClick = { stop = false }) { Text("Keep going") } },
    )
}

@Composable
private fun ExperimentDialog(onClose: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var metric by remember { mutableStateOf(Grow.Metric.MOOD) }
    val base by produceState<Int?>(null, metric) { value = null; value = Grow.baselineDays(metric) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Pick an experiment") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Grow.EXPERIMENTS.forEach { p ->
                    val on = title == p.title
                    Text("${p.emoji} ${p.title}", style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (on) FontWeight.Bold else null, color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.RadioButton) { title = p.title; metric = p.metric }.padding(vertical = 10.dp))
                }
                OutlinedTextField(title, { title = it.take(80) }, Modifier.fillMaxWidth().padding(top = 8.dp), label = { Text("Or write your own") }, shape = RoundedCornerShape(14.dp))
                Text("What should it change?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 14.dp, bottom = 6.dp))
                Choices(Grow.Metric.entries, metric, {
                    when (it) { Grow.Metric.SCROLL -> "Scrolling"; Grow.Metric.PICKUPS -> "Pickups"; else -> it.label.replaceFirstChar { c -> c.uppercase() } }
                }) { metric = it }
                base?.takeIf { it < 3 }?.let {
                    Text("The app has $it ${if (it == 1) "day" else "days"} of data on this from the last week. It needs 3 to compare. " +
                        if (metric.checkin) "For a clear result, check in for 3 days first." else "For a clear result, start in ${3 - it} ${if (it == 2) "day" else "days"}.",
                        style = MaterialTheme.typography.bodySmall, color = tone.Gold, modifier = Modifier.padding(top = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(enabled = title.isNotBlank(), onClick = { Grow.startExperiment(title, metric); onClose() }) { Text("Start today") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

// ---------------------------------------------------------------------- what helps you

@Composable
private fun HelpsSection() {
    val checkins by remember { App.db.grow().checkins(Time.daysAgo(60)) }.collectAsState(emptyList())
    val links by produceState<List<Grow.Link>?>(null, checkins) { value = Grow.links() }
    val n = checkins.count { it.mood > 0 }
    SectionTitle("What helps you")
    AppCard(Modifier.fillMaxWidth()) {
        val l = links
        when {
            n < 8 -> {
                Text("Check in on ${8 - n} more ${if (n == 7) "day" else "days"} to see what goes with your better days.", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(10.dp))
                Bar(n / 8f, color = tone.Gold)
            }
            l.isNullOrEmpty() -> Text("No clear pattern yet. Keep checking in.", style = MaterialTheme.typography.bodyMedium)
            else -> {
                l.forEach {
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Days when ${it.what}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        Text("${if (it.diff > 0) "+" else "−"}${"%.1f".format(kotlin.math.abs(it.diff))} mood", style = MaterialTheme.typography.labelLarge,
                            color = if (it.diff > 0) tone.Mint else tone.Rose, modifier = Modifier.padding(start = 10.dp))
                    }
                }
                Text("From $n check-ins, on a scale of 1 to 5. These things happen together. That is not proof that one causes the other.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------- speech input

/** Uses the phone's own speech input. Not shown when the phone has none. */
@Composable
internal fun MicButton(onText: (String) -> Unit) {
    val ctx = LocalContext.current
    val intent = remember { Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM) }
    val ok = remember { intent.resolveActivity(ctx.packageManager) != null }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    if (ok) IconButton(onClick = { try { launcher.launch(intent) } catch (_: Exception) {} }) { Icon(Icons.Rounded.Mic, "Speak") }
}
