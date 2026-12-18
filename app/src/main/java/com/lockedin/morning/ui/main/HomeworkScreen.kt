package com.lockedin.morning.ui.main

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Homework
import com.lockedin.morning.learn.Subjects
import com.lockedin.morning.learn.Timetable
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch

/** All homework, the first deadline on top. */
@Composable
fun HomeworkScreen(onBack: () -> Unit, onStudy: () -> Unit) = GrowPage("Homework", onBack) { pad ->
    val date = Time.todayDate()
    val all = watch { Homework.all() }
    val open = all.filter { it.open }.sortedBy { it.due }
    val done = all.filter { !it.open }.sortedByDescending { it.done }
    var edit by remember { mutableStateOf<Homework.Task?>(null) }
    val fresh = Homework.Task("", "", "", Time.format(date.plusDays(1)), 30)

    Column(Modifier.fillMaxSize().padding(pad)) {
        LazyColumn(Modifier.fillMaxWidth().weight(1f), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (open.isEmpty()) item {
                Text(if (done.isEmpty()) "No homework yet" else "All homework is done", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 8.dp))
                Text("Type what it is, when it is due and how long it takes. The app divides the work over the days before, and puts it in your study plan.", color = extra.muted, modifier = Modifier.padding(top = 6.dp))
            }
            open.forEach { t ->
                item(key = t.id) {
                    AppCard(Modifier.fillMaxWidth(), onClick = { edit = t }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(t.title, style = MaterialTheme.typography.titleMedium)
                                Text(listOf(t.subject, t.dueIn(date)).filter { it.isNotEmpty() }.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = if (t.daysLeft(date) <= 1) tone.Rose else extra.muted)
                            }
                            Tick(false, "${t.title} is finished") { Homework.setDone(t.id, true) }
                        }
                        Spacer(Modifier.height(12.dp))
                        Bar(t.did / t.min.coerceAtLeast(1).toFloat(), height = 6.dp)
                        Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${t.did} of ${t.min} min" + t.today(date).let { if (it > 0 && t.daysLeft(date) > 1) ", $it min today" else "" }, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.weight(1f))
                            TextButton(onClick = { pick(t.key, t.today(date).coerceAtLeast(15)); onStudy() }) { Text("Work on it") }
                        }
                    }
                }
            }
            if (done.isNotEmpty()) item {
                SectionTitle("Finished")
                Group {
                    done.take(10).forEachIndexed { i, t ->
                        if (i > 0) GroupLine()
                        LineRow(null, t.title, t.subject, faded = true, onClick = { edit = t }, lead = { Tick(true, "${t.title} is finished") { Homework.setDone(t.id, false) } })
                    }
                }
            }
        }
        BigButton("Add homework", Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) { edit = fresh }
    }
    edit?.let { e -> TaskDialog(e) { edit = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskDialog(first: Homework.Task, onClose: () -> Unit) {
    var t by remember { mutableStateOf(first) }
    var pick by remember { mutableStateOf(false) }
    val date = Time.todayDate()
    val names = remember { (Timetable.all().map { it.name } + App.settings.studySubjects.split("\n").map { it.substringAfter(' ') } + Subjects.goals().keys.filter { it.startsWith("✏️") }.map { it.substringAfter(' ') })
        .map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(8) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (first.id.isEmpty()) "New homework" else "Change homework") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(t.title, { t = t.copy(title = it.replace("\n", " ").take(60)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("What, for example page 42") })
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(t.subject, { t = t.copy(subject = it.replace("\n", "").replace(":", "").take(30)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Subject (optional)") })
                if (names.isNotEmpty()) FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    names.forEach { n -> SelectChip(n, t.subject.trim().equals(n, true)) { t = t.copy(subject = n) } }
                }
                Text("Due", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val quick = listOf("Today" to 0L, "Tomorrow" to 1L, "In a week" to 7L)
                    quick.forEach { (n, d) -> SelectChip(n, t.due == Time.format(date.plusDays(d))) { t = t.copy(due = Time.format(date.plusDays(d))) } }
                    SelectChip(if (quick.any { t.due == Time.format(date.plusDays(it.second)) }) "Another day" else nice(t.day), quick.none { t.due == Time.format(date.plusDays(it.second)) }) { pick = true }
                }
                Text("How long does it take?", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (listOf(15, 30, 60, 120, 240) + first.min).distinct().sorted().forEach { m -> SelectChip(Time.hm(m * 60L), t.min == m) { t = t.copy(min = m) } }
                }
                if (first.id.isNotEmpty()) TextButton(onClick = { Homework.remove(first.id); onClose() }, Modifier.padding(top = 8.dp)) { Text("Delete this homework", color = tone.Rose) }
            }
        },
        confirmButton = { TextButton(enabled = t.title.isNotBlank(), onClick = { Homework.save(t.copy(title = t.title.trim(), subject = t.subject.trim())); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    if (pick) PickDay(t.day, { pick = false }) { t = t.copy(due = Time.format(it)) }
}

/** On the "Study done" screen. */
@Composable
fun TaskDone(id: String) {
    val t = watch { Homework.byId(id) } ?: return
    Text(if (!t.open) "${t.title} is finished" else if (t.left > 0) "${t.did} of ${t.min} min. Is ${t.title} finished?" else "Is ${t.title} finished?", style = MaterialTheme.typography.titleMedium, color = if (!t.open) tone.Mint else MaterialTheme.colorScheme.onSurface)
    Spacer(Modifier.height(10.dp))
    GhostButton(if (!t.open) "Undo" else "Yes, it is finished", color = if (!t.open) extra.muted else tone.Mint) { Homework.setDone(t.id, t.open) }
    Spacer(Modifier.height(24.dp))
}
