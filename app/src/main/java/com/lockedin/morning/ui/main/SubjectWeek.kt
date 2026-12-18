package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Subjects
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Bar
import com.lockedin.morning.ui.theme.BarChart
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch

/** On the Study page: minutes for each subject in this week, and the goals. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SubjectWeek(all: List<StudySession>) {
    val today = Time.todayDate()
    val week = remember(all, today) { Subjects.week(all, Subjects.monday(today)) }
    val goals = watch { Subjects.goals() }
    val rows = Subjects.rows(week, goals)
    var open by remember { mutableStateOf<String?>(null) }
    var add by remember { mutableStateOf(false) }

    SectionTitle("This week by subject", action = "+ Goal") { add = true }
    AppCard(Modifier.fillMaxWidth(), onClick = if (rows.isEmpty()) ({ add = true }) else null) {
        if (rows.isEmpty()) {
            Text("Set a goal for a subject", style = MaterialTheme.typography.titleMedium)
            Text("For example 2 hours of maths a week. You see how far you are, and how much a day is left.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        val most = rows.maxOfOrNull { it.min }?.coerceAtLeast(1) ?: 1
        rows.forEach { r ->
            Column(Modifier.fillMaxWidth().clickable { open = r.name }.padding(vertical = 8.dp)) {
                Row {
                    Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(if (r.goal > 0) "${r.min} of ${r.goal} min" else "${r.min} min", style = MaterialTheme.typography.labelLarge, color = if (r.done) tone.Mint else extra.muted)
                }
                Spacer(Modifier.height(6.dp))
                Bar(if (r.goal > 0) r.min / r.goal.toFloat() else r.min / most.toFloat(), color = if (r.done) tone.Mint else if (r.goal > 0) MaterialTheme.colorScheme.primary else extra.muted)
                Subjects.say(r, today)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 4.dp)) }
            }
        }
    }

    if (add) AlertDialog(
        onDismissRequest = { add = false },
        title = { Text("A goal for…") },
        text = {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (studySubjects().map { Subjects.of(Study.label(it)) } + week.keys).distinct().forEach { n -> SelectChip(n, n in goals) { add = false; open = n } }
            }
        },
        confirmButton = { TextButton(onClick = { add = false }) { Text("Cancel") } },
    )
    open?.let { name ->
        var min by remember(name) { mutableStateOf(goals[name] ?: 0) }
        AlertDialog(
            onDismissRequest = { open = null },
            title = { Text(name) },
            text = {
                Column {
                    IntSlider("Goal for each week", min, 0..600, step = 15, format = { if (it == 0) "No goal" else if (it < 60) "$it min" else "${it / 60} h" + if (it % 60 > 0) " ${it % 60} min" else "" }) { min = it }
                    Spacer(Modifier.height(14.dp))
                    Text("Minutes in the last 6 weeks", style = MaterialTheme.typography.labelMedium, color = extra.muted)
                    Spacer(Modifier.height(10.dp))
                    val weeks = (5L downTo 0L).map { Subjects.monday(today).minusWeeks(it) }
                    val mins = remember(all, name) { weeks.map { Subjects.week(all, it)[name] ?: 0 } }
                    BarChart(mins.map { it.toFloat() }, mins.map { "$it" }, Modifier.fillMaxWidth(), color = tone.Mint)
                }
            },
            confirmButton = { TextButton(onClick = { Subjects.setGoal(name, min); open = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { open = null }) { Text("Cancel") } },
        )
    }
}
