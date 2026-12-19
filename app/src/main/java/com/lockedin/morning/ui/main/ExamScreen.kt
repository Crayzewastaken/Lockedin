package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.More
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Quiz
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Backpack
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.Icons
import kotlinx.coroutines.launch
import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Practice
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Ring
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

internal fun nice(d: LocalDate) = d.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))

/** A day from today to three years from now. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PickDay(start: LocalDate, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val today = Time.todayDate()
    fun ms(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = ms(maxOf(start, today)),
        yearRange = today.year..today.year + 3,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= ms(today)
            override fun isSelectableYear(year: Int) = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(enabled = state.selectedDateMillis != null, onClick = {
                state.selectedDateMillis?.let { onPick(java.time.Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    ) { DatePicker(state) }
}

/** Make an exam plan: name, day and chapters. */
@Composable
fun NewExamScreen(onBack: () -> Unit, onDone: (String) -> Unit) = GrowPage("New exam", onBack) { pad ->
    var title by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var text by rememberSaveable { mutableStateOf("") }
    var pick by remember { mutableStateOf(false) }
    val day = Time.parse(date)
    val chapters = Exams.chapters(text)
    val taken = Exams.all().any { it.title.equals(title.trim(), ignoreCase = true) }

    val last = remember { Exams.lessons().firstOrNull() }
    LazyColumn(Modifier.fillMaxSize().padding(pad).imePadding(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (last != null) item {
            com.lockedin.morning.ui.theme.Group {
                com.lockedin.morning.ui.theme.LineRow(null, "“${last.lesson}”", "You wrote this after ${last.title}.", lead = { com.lockedin.morning.ui.theme.Pic("💡", 24.dp) })
            }
        }
        item {
            OutlinedTextField(title, { title = it.replace("\n", "").replace(":", "").take(30) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Exam, for example Biology") }, isError = taken, supportingText = if (taken) ({ Text("You have an exam with this name.") }) else null)
        }
        item {
            AppCard(Modifier.fillMaxWidth(), onClick = { pick = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    com.lockedin.morning.ui.theme.Pic("📅", 24.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (day == null) "Choose the day of the exam" else nice(day), style = MaterialTheme.typography.titleMedium)
                        if (day != null) Text(Exams.inDays(java.time.temporal.ChronoUnit.DAYS.between(Time.todayDate(), day).toInt()).replaceFirstChar { it.uppercase() },
                            style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
            }
        }
        item {
            OutlinedTextField(text, { text = it.take(6000) }, Modifier.fillMaxWidth(), minLines = 4, label = { Text("Chapters") },
                placeholder = { Text("12\nor one name on each line:\nCells\nPhotosynthesis") })
            Text("Type how many chapters there are, or write one name on each line.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
        }
        item {
            if (day != null && chapters.isNotEmpty()) AppCard(Modifier.fillMaxWidth()) {
                val e = Exams.Exam("", title, date, chapters.map { Exams.Chapter(it) }, Time.today())
                Text("Your plan", style = MaterialTheme.typography.titleMedium)
                Text(Exams.summary(e, Time.todayDate()), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
                Text("If you miss a day, the plan divides the rest again.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            }
            Spacer(Modifier.height(16.dp))
            BigButton("Start the plan", enabled = title.isNotBlank() && !taken && day != null && chapters.isNotEmpty()) {
                val e = Exams.add(title, day!!, chapters)
                App.settings.studySubject = e.key
                onDone(e.id)
            }
        }
    }
    if (pick) PickDay(day ?: Time.todayDate().plusDays(14), { pick = false }) { date = Time.format(it) }
}

/** One exam: what is for today, and the list of chapters. */
@Composable
fun ExamScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit) {
    val e = watch { Exams.byId(id) }
    var pick by remember { mutableStateOf(false) }
    var sure by remember { mutableStateOf(false) }
    GrowPage(e?.title ?: "Exam", onBack) { pad ->
        if (e == null) return@GrowPage
        val today = Time.todayDate()
        val todo = e.todo(today).map { it.name }.toSet()
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
            item {
                Row(verticalAlignment = Alignment.Bottom) {
                    val left = e.daysLeft(today)
                    Text(if (e.past(today)) "Over" else if (left == 0) "Today" else "$left", style = MaterialTheme.typography.displayMedium)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.padding(bottom = 8.dp)) {
                        if (!e.past(today) && left > 0) Text(if (left == 1) "day left" else "days left", style = MaterialTheme.typography.titleMedium)
                        Text("${nice(e.day)}, ${e.chapters.size - e.open.size} of ${e.chapters.size} chapters done", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                    }
                }
                Spacer(Modifier.height(6.dp))
                ExamRoad(e, today)
                Spacer(Modifier.height(12.dp))
                ExamDays(e, today)
                Spacer(Modifier.height(16.dp))
                if (!e.past(today)) {
                    Text(e.say(today), style = MaterialTheme.typography.titleMedium)
                    Text(Exams.summary(e, today), style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 2.dp, bottom = 12.dp))
                    BigButton(if (e.open.isEmpty()) "Study for this exam" else "Study ${e.open.first().name}") { App.settings.studySubject = e.key; onOpen("study") }
                    Spacer(Modifier.height(10.dp))
                }
                val last = watch { Practice.scores(e.id).lastOrNull() }
                val ready by androidx.compose.runtime.produceState<com.lockedin.morning.learn.Ready.Report?>(
                    null, e, today, watch { App.settings.kits }, watch { App.settings.mornings }, watch { App.settings.rereads },
                    watch { App.settings.tests }, watch { App.settings.papers }, watch { App.settings.blurts }, watch { App.settings.taught },
                ) { value = com.lockedin.morning.learn.Ready.load(e, today) }
                com.lockedin.morning.ui.theme.Group {
                    if (!e.past(today)) {
                        LineRow(Icons.Rounded.Verified, "Exam readiness",
                            ready?.let { r -> "${r.score}% · ${r.next?.let { "Next: ${it.title}" } ?: r.label}" } ?: "See how ready you are in one score",
                            tint = when { (ready?.score ?: 0) >= 85 -> tone.Mint; (ready?.score ?: 0) >= 60 -> tone.Gold; else -> MaterialTheme.colorScheme.primary },
                            onClick = { onOpen("ready/${e.id}") }, end = { More() })
                        GroupLine()
                    }
                    LineRow(Icons.Rounded.Quiz, "Practice test", last?.let { "Last score: ${it.percent}%" } ?: "Questions from the cards of this exam", onClick = { onOpen("test/${e.id}") }, end = { More() })
                    GroupLine()
                    val paper = remember(e.id) { com.lockedin.morning.learn.Paper.history(e.id).lastOrNull() }
                    LineRow(Icons.Rounded.Timer, "Past paper", paper?.let { "Last time: ${it.percent}%" } ?: "Time a real paper. Stay on pace.",
                        onClick = { onOpen("paper/${e.id}") }, end = { More() })
                    GroupLine()
                    val mistakeOpen = remember(e.id) { com.lockedin.morning.learn.Mistakes.openCount(e.id) }
                    val mistakeTop = remember(e.id) { com.lockedin.morning.learn.Mistakes.top(e.id) }
                    LineRow(Icons.Rounded.Bookmarks, "Mistake notebook",
                        if (mistakeOpen > 0 && mistakeTop != null) "$mistakeOpen open. Top reason: ${mistakeTop.label.lowercase()}" else "Log what went wrong and fix it",
                        onClick = { onOpen("mistakes/${e.id}") }, end = { More() })
                    if (e.notes.isNotEmpty()) {
                        GroupLine()
                        val blurt = remember(e.id) { com.lockedin.morning.learn.Blurt.last(e.id) }
                        LineRow(Icons.Rounded.EditNote, "Blurt", blurt?.let { "Last time your text held $it% of the cards" } ?: "Write all you know. See what you missed",
                            onClick = { onOpen("blurt/${e.id}") }, end = { More() })
                        GroupLine()
                        val best = watch { com.lockedin.morning.learn.Teach.best(e.key) }
                        LineRow(Icons.Rounded.Lightbulb, "Teach it back", best?.let { "Best clarity: $it%" } ?: "Explain it simply and answer student questions",
                            onClick = { onOpen("teach/${e.key}") }, end = { More() })
                    }
                    if (e.notes.isNotEmpty() && !e.past(today)) {
                        GroupLine()
                        LineRow(Icons.Rounded.Bolt, "Cram", "Up to ${Exams.CRAM} cards, the weakest first. Missed cards come back until you know them",
                            onClick = { onOpen("cram/${e.id}") }, end = { More() })
                    }
                    GroupLine()
                    LineRow(Icons.Rounded.PhotoCamera, "Make cards from a book page", if (e.notes.isEmpty()) "Cards that you make here come back before the exam"
                        else "${e.notes.size} ${if (e.notes.size == 1) "set" else "sets"} of cards. All come back once more from ${e.reviewFrom.format(DateTimeFormatter.ofPattern("d MMM"))}",
                        onClick = { onOpen("photo/${e.id}") }, end = { More() })
                    if (!e.past(today)) {
                        GroupLine()
                        val dueReread = watch { com.lockedin.morning.learn.Reread.dueCount(e, today) }
                        LineRow(Icons.Rounded.Replay, "Re-read plan",
                            when {
                                dueReread == 1 -> "1 chapter due to re-read today"
                                dueReread > 1 -> "$dueReread chapters due to re-read today"
                                else -> "Re-read chapters after 1, 3, 7, 14 and 30 days"
                            },
                            onClick = { onOpen("reread/${e.id}") }, end = { More() })
                        GroupLine()
                        val (ticked, total) = watch { com.lockedin.morning.learn.Kit.packed(e.id) }
                        LineRow(Icons.Rounded.Backpack, "Exam-day kit", if (ticked > 0) "$ticked of $total packed" else "Pack what you need for the exam",
                            onClick = { onOpen("kit/${e.id}") }, end = { More() })
                        GroupLine()
                        val mp = watch { if (com.lockedin.morning.learn.Morning.has(e.id)) com.lockedin.morning.learn.Morning.clock(com.lockedin.morning.learn.Morning.wake(com.lockedin.morning.learn.Morning.plan(e.id))) else null }
                        LineRow(Icons.Rounded.WbSunny, "Exam morning", if (mp != null) "Wake up at $mp" else "Plan your wake-up, breakfast and leaving time",
                            onClick = { onOpen("morning/${e.id}") }, end = { More() })
                        GroupLine()
                        val gs = watch { com.lockedin.morning.learn.Grades.summary(com.lockedin.morning.learn.Grades.plan(e.id)) }
                        LineRow(Icons.Rounded.Calculate, "Grade goal", gs ?: "What mark do you need on the final?",
                            onClick = { onOpen("grades/${e.id}") }, end = { More() })
                        GroupLine()
                        val cs = watch { com.lockedin.morning.learn.CheatSheet.notes(e.id).size }
                        LineRow(Icons.Rounded.PushPin, "Cheat sheet",
                            if (cs == 0) "Pin formulas, dates and key facts" else "$cs pinned ${if (cs == 1) "item" else "items"}. Export as PDF",
                            onClick = { onOpen("cheatsheet/${e.id}") }, end = { More() })
                    }
                    GroupLine()
                    LineRow(Icons.Rounded.CalendarMonth, "Change the day", nice(e.day), onClick = { pick = true }, end = { More() })
                    if (!e.past(today)) {
                        GroupLine()
                        val cctx = androidx.compose.ui.platform.LocalContext.current
                        LineRow(Icons.Rounded.EventAvailable, "Add to your calendar", "The exam day in your calendar app", onClick = { addToCalendar(cctx, e) }, end = { More() })
                    }
                    if (e.notes.isNotEmpty()) {
                        GroupLine()
                        val ctx = androidx.compose.ui.platform.LocalContext.current
                        val scope = androidx.compose.runtime.rememberCoroutineScope()
                        var making by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
                        LineRow(Icons.Rounded.Print, "Revision sheet", if (making) "Making the PDF …" else "All cards on paper. Print it or send it",
                            onClick = {
                                if (!making) { making = true; scope.launch {
                                    try { com.lockedin.morning.core.Sheet.share(ctx, com.lockedin.morning.core.Sheet.make(ctx, e), e.title) }
                                    catch (x: Exception) { android.widget.Toast.makeText(ctx, "Could not make the sheet: ${x.message}", android.widget.Toast.LENGTH_LONG).show() }
                                    making = false
                                } }
                            }, end = { More() })
                    }
                }
                SectionTitle("Chapters")
            }
            items(e.chapters, key = { it.name }) { c ->
                val done = c.done.isNotEmpty()
                Row(Modifier.fillMaxWidth().clickable { Exams.setDone(e.id, c.name, !done) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Tick(done, "${c.name} is done") { Exams.setDone(e.id, c.name, !done) }
                    Spacer(Modifier.width(14.dp))
                    Text(c.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), color = if (done) extra.muted else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (done) TextDecoration.LineThrough else null)
                    if (c.name in todo) Text("Today", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }
            item {
                Spacer(Modifier.height(18.dp))
                TextButton(onClick = { if (sure) { Exams.remove(e.id); onBack() } else sure = true }) { Text(if (sure) "Tap again to delete" else "Delete this exam", color = tone.Rose) }
                if (sure) Text("Your cards stay in Review.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            }
        }
        if (pick) PickDay(e.day, { pick = false }) { Exams.setDate(e.id, it) }
    }
}

/** On the Study page and on Today. */
@Composable
fun ExamCard(e: Exams.Exam, onOpen: () -> Unit) {
    val today = Time.todayDate()
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(e.fraction, Modifier.size(48.dp), color = tone.Mint, stroke = 5.dp) { Text(if (e.past(today)) "✓" else Exams.EMOJI, fontSize = 18.sp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (e.past(today)) e.title else "${e.title} ${Exams.inDays(e.daysLeft(today))}", style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(e.say(today), style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** On the "done" screen of a study session: "Did you finish Chapter 3?" */
@Composable
fun ExamDone(key: String) {
    val id = key.substringBefore('\n'); val name = key.substringAfter('\n')
    val c = watch { Exams.byId(id)?.chapters?.firstOrNull { it.name == name } } ?: return
    val done = c.done.isNotEmpty()
    Text(if (done) "$name is done" else "Did you finish $name?", style = MaterialTheme.typography.titleMedium, color = if (done) tone.Mint else MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(10.dp))
    GhostButton(if (done) "Undo" else "✓ Yes, it is done", color = if (done) extra.muted else tone.Mint) { Exams.setDone(id, name, !done) }
    Spacer(Modifier.height(24.dp))
}
