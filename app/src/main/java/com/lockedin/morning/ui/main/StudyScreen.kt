package com.lockedin.morning.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Guard
import com.lockedin.morning.guard.GuardService
import com.lockedin.morning.guard.Schedules
import com.lockedin.morning.guard.Noise
import com.lockedin.morning.guard.Sounds
import com.lockedin.morning.guard.Study
import com.lockedin.morning.ui.lock.rememberStudyStart
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Plans
import com.lockedin.morning.learn.Recall
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BarChart
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch

/** Your exams, your reading plans that are not finished (as keys, see [Study.label]), the built-in subjects and your own. */
fun studySubjects(): List<String> = Exams.coming().map { it.key } + Plans.all().filter { !it.done }.map { it.key } + Study.SUBJECTS + App.settings.studySubjects.split("\n").filter { it.isNotBlank() }

/** The subject that is selected. A plan that is finished or deleted gives way to a normal subject. */
fun chosenSubject(): String = App.settings.studySubject.let { k ->
    if (k.startsWith("exam:")) k.takeIf { Exams.byKey(k)?.past(Time.todayDate()) == false } ?: Study.SUBJECTS[1]
    else if (k.startsWith("plan:") && Plans.byKey(k)?.done != false) Study.label(k) else k
}

private fun streakOf(all: List<StudySession>) =
    Study.streak(all.filter { it.reached }.map { it.day }.toSet(), Time.todayDate(), if (App.settings.studyDaily) App.settings.studyDays else 0x7F)

/** Study mode: start a session, see the daily plan and the last week. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(onBack: () -> Unit, onSettings: () -> Unit, onOpen: (String) -> Unit) = GrowPage("Study", onBack) { pad ->
    val ctx = LocalContext.current
    val s = App.settings
    val all by App.db.study().all().collectAsState(emptyList())
    val subject = watch { chosenSubject() }
    val plans = watch { Plans.all() }
    val exams = watch { Exams.all() }
    val notes by App.db.videos().studyNotes().collectAsState(emptyList())
    val kind = watch { s.studyKind }
    val daily = watch { s.studyDaily }
    val goal = watch { s.studyMin }
    val done = watch(App.lock) { Study.todaySec() }
    val on = watch(App.lock) { App.lock.studyOn }
    val start = rememberStudyStart()
    // With a daily plan, the first choice is what is left of today.
    var min by rememberSaveable { mutableIntStateOf(0) }
    val length = if (min > 0) min else if (daily && Study.remainingSec() > 0) (Study.remainingSec() + 59) / 60 else goal
    var add by remember { mutableStateOf(false) }
    val mine = watch { studySubjects() }
    var friend by remember { mutableStateOf(false) }
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val waits = waits()
    val dates by com.lockedin.morning.guard.Dates.list.collectAsState()
    var group by remember { mutableStateOf(false) }
    var weekly by remember { mutableStateOf(false) }

    // The home screen widget asked for a start.
    val want by Study.wantStart.collectAsState()
    androidx.compose.runtime.LaunchedEffect(want) {
        if (!want) return@LaunchedEffect
        Study.wantStart.value = false
        if (!Study.on()) start(kind, subject, length * 60)
    }
    androidx.compose.runtime.LaunchedEffect(subject, goal, daily) { com.lockedin.morning.ui.widget.Widget.refreshSoon() }
    // A new invite or question is at the top.
    androidx.compose.runtime.LaunchedEffect(waits.key) { if (waits.any) list.animateScrollToItem(0) }
    Column(Modifier.fillMaxSize().padding(pad)) {
    LazyColumn(Modifier.fillMaxWidth().weight(1f), list, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth(), onClick = onSettings) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Ring(done / (goal * 60f), Modifier.size(76.dp), color = if (done >= goal * 60) Brand.Mint else MaterialTheme.colorScheme.primary, stroke = 8.dp) {
                        Text("${done / 60}", style = MaterialTheme.typography.titleLarge)
                    }
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (daily) "${done / 60} of $goal min today" else "${done / 60} min today", style = MaterialTheme.typography.titleMedium)
                        Text(if (daily) "${Schedules.daysLabel(watch { s.studyDays })} at ${Time.hhmm(watch { s.studyAtMin })}" else "Study every day: off",
                            style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        val n = streakOf(all)
                        if (n > 0) Text("🔥 $n ${if (n == 1) "day" else "days"} in a row", style = MaterialTheme.typography.bodySmall, color = Brand.Flame)
                    }
                    Pill(if (daily) "Change" else "Set up")
                }
            }
        }
        if (!on && waits.any) item { RoomCards(waits) }
        if (on) item { BigButton("Back to your study") { Guard.open(ctx, Guard.SCREEN_STUDY) } }
        else {
            item {
                SectionTitle("What")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    mine.forEach { SelectChip(Study.label(it), it == subject) { s.studySubject = it } }
                    SelectChip("+ Add", false) { add = true }
                }
            }
            item {
                SectionTitle("Exams", action = "+ New") { onOpen("exam") }
                if (exams.isEmpty()) AppCard(Modifier.fillMaxWidth(), onClick = { onOpen("exam") }) {
                    Text("Count down to an exam", style = MaterialTheme.typography.titleMedium)
                    Text("Type the day and the chapters. The app divides them over the days that are left.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { exams.sortedBy { it.past(Time.todayDate()) }.forEach { e -> ExamCard(e) { onOpen("exam/${e.id}") } } }
            }
            item {
                SectionTitle("Timetable")
                TimetableCard(all) { onOpen("timetable") }
            }
            item {
                SectionTitle("Reading plans", action = "+ New") { onOpen("plan") }
                if (plans.isEmpty()) AppCard(Modifier.fillMaxWidth(), onClick = { onOpen("plan") }) {
                    Text("Read a book step by step", style = MaterialTheme.typography.titleMedium)
                    Text("For example John, 1 chapter a day, or 10 pages of your textbook. Each session shows the next part.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) { plans.asReversed().forEach { PlanCard(it) } }
            }
            item {
                SectionTitle("How long")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(10, 20, 30, 45, 60, 90) + length).distinct().sorted().forEach { m -> SelectChip("$m min", m == length) { min = m } }
                }
            }
            item {
                SectionTitle("How")
                Kind("🤫  Silent study", "The timer stops when people talk. It runs again when the room is quiet.", kind == Study.SILENT) { s.studyKind = Study.SILENT }
                Spacer(Modifier.height(10.dp))
                Kind("⏱️  Plain timer", "You pause it and start it yourself. It does not listen.", kind == Study.TIMER) { s.studyKind = Study.TIMER }
            }
            item {
                val every = watch { s.studyEvery }
                SectionTitle("Breaks")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip("No breaks", every == 0) { s.studyEvery = 0 }
                    Study.EVERY.forEach { e -> SelectChip("$e + ${Study.breakMin(e)}", every == e) { s.studyEvery = e } }
                }
                val n = Study.breaksIn(length, every)
                Text(when {
                    every == 0 -> "You study without a stop."
                    n == 0 -> "$length min is too short for a break."
                    else -> "After each $every min you rest ${Study.breakMin(every)} min. This session has ${if (n == 1) "1 break" else "$n breaks"}. The phone stays locked, and breaks do not count as study time."
                } + if (every > 0) " There are no breaks when you study with others." else "", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            }
            item {
                val sound = watch { s.studySound }
                SectionTitle("Sound")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip("None", sound.isEmpty()) { s.studySound = ""; Sounds.tryOut("") }
                    Noise.ALL.forEach { (k, e, name) -> SelectChip("$e $name", sound == k) { s.studySound = k; Sounds.tryOut(k) } }
                }
                Text(if (sound.isEmpty()) "Rain, waves or noise can hide the sounds around you." else if (kind == Study.SILENT) "In silent study it plays only with headphones, because the phone listens to the room." else "It plays while the timer runs.",
                    style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
            }
        }
        if (!on) item {
            SectionTitle("With others")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("👤 Study with a friend now") { friend = true }
                GhostButton("👥 Study with a group now") { group = true }
                dates.forEach { DateCard(it) }
                GhostButton("📅 Study with a friend each week") { weekly = true }
            }
        }
        if (!on) item {
            SectionTitle("Remember it")
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("📷 Make cards from a book page") { onOpen("photo") }
                GhostButton("🧠 Learn a verse or a text by heart") { onOpen("texts") }
                GhostButton("📝 Practice test") { onOpen("test") }
            }
        }
        item { SubjectWeek(all) }
        if (all.isNotEmpty()) {
            item {
                SectionTitle("Last 7 days")
                AppCard(Modifier.fillMaxWidth()) {
                    val days = (6 downTo 0).map { Time.todayDate().minusDays(it.toLong()) }
                    val secs = days.map { d -> all.filter { it.day == Time.format(d) }.sumOf { it.sec } }
                    Text("${secs.sum() / 60} min", style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(10.dp))
                    BarChart(secs.map { it / 60f }, days.map { it.dayOfWeek.getDisplayName(java.time.format.TextStyle.NARROW, java.util.Locale.getDefault()) }, Modifier.fillMaxWidth(), color = Brand.Mint)
                }
            }
            item {
                SectionTitle("Last sessions")
                AppCard(Modifier.fillMaxWidth()) {
                    all.take(8).forEach { r ->
                        val id = Recall.id(r)
                        val has = id in notes
                        Row(Modifier.fillMaxWidth().clickable { onOpen(if (has) "video/$id" else "recall/${r.t}") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(r.subject, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                                val how = if (r.kind == Study.TIMER) "plain timer" else if (r.stops == 0) "no voices" else if (r.stops == 1) "voices: once" else "voices: ${r.stops} times"
                                Text("${if (r.day == Time.today()) "Today" else r.day} · $how", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                                Text(if (has) "See your cards" else "+ What did you learn?", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            }
                            Text("${r.sec / 60} min", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }
    }
    // Start stays in view, so you do not scroll past all the choices.
    if (!on) Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
        BigButton("Start $length min · ${Study.label(subject)}") { start(kind, subject, length * 60) }
        Text(if (GuardService.isRunning()) "Your phone is locked until the time is done. Calls and alarms still work." else "The accessibility service is off, so your phone is not locked. The timer still works.",
            style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
    }
    }
    if (add) AddSubject { add = false }
    if (group) HallDialog(length, kind, null, onFriends = { group = false; onOpen("friends") }) { group = false }
    if (weekly) DateDialog(null, length, kind, onFriends = { weekly = false; onOpen("friends") }) { weekly = false }
    if (friend) AskDialog(length, kind, onFriends = { friend = false; onOpen("friends") }) { friend = false }
}

@Composable
fun AddSubject(onClose: () -> Unit) {
    var t by remember { mutableStateOf("") }
    val s = App.settings
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("What do you study?") },
        text = { OutlinedTextField(t, { t = it.replace("\n", "").take(30) }, singleLine = true, label = { Text("For example Maths") }) },
        confirmButton = {
            TextButton(enabled = t.isNotBlank(), onClick = {
                val name = "✏️ ${t.trim()}"
                if (name !in studySubjects()) s.studySubjects = (s.studySubjects.split("\n").filter { it.isNotBlank() } + name).takeLast(10).joinToString("\n")
                s.studySubject = name
                onClose()
            }) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
}

@Composable
private fun Kind(title: String, text: String, selected: Boolean, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(if (selected) c.copy(alpha = 0.14f) else extra.card)
            .border(1.5.dp, if (selected) c else extra.stroke, RoundedCornerShape(18.dp)).clickable(onClick = onClick).padding(16.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = if (selected) c else MaterialTheme.colorScheme.onSurface)
        Text(text, style = MaterialTheme.typography.bodySmall, color = extra.muted)
    }
}

/** On the Today screen. */
@Composable
fun StudyCard(onOpen: () -> Unit) {
    val s = App.settings
    val all by App.db.study().all().collectAsState(emptyList())
    val daily = watch { s.studyDaily }
    val goal = watch { s.studyMin }
    val subject = watch { Study.label(chosenSubject()) }
    val at = watch { s.studyAtMin }
    val sec = watch(App.lock) { Study.todaySec() }
    val on = watch(App.lock) { App.lock.studyOn }
    val complete = daily && sec >= goal * 60
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (daily) Ring(sec / (goal * 60f), Modifier.size(44.dp), color = Brand.Mint, stroke = 5.dp) { Text(if (complete) "✓" else "📖", fontSize = 18.sp, color = Brand.Mint) }
            else Text("📖", fontSize = 30.sp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("Study", style = MaterialTheme.typography.titleMedium)
                val n = streakOf(all)
                Text(when {
                    on -> "The timer is on"
                    complete -> "Done for today" + if (n > 1) " · $n days in a row" else ""
                    daily && sec >= 60 -> "${sec / 60} of $goal min · $subject"
                    daily -> "$goal min at ${Time.hhmm(at)} · $subject"
                    s.studySubject.startsWith("plan:") || s.studySubject.startsWith("exam:") -> "Next: $subject"
                    else -> "A timer that stops when people talk"
                }, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1)
            }
            Pill(if (on) "Open" else if (complete) "More" else "Start")
        }
    }
}
