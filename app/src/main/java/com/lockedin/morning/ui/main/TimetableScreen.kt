package com.lockedin.morning.ui.main

import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Study
import com.lockedin.morning.learn.Timetable
import com.lockedin.morning.ui.lock.rememberStudyStart
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.Pill
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.watch
import kotlinx.coroutines.delay

private val DAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
private val HOUR = 46.dp
private val RULER = 34.dp

/** The same subject has the same colour each day. */
internal fun tint(name: String, classes: List<Timetable.Lesson>): Color {
    val n = name.trim().lowercase()
    val i = classes.map { it.name.trim().lowercase() }.distinct().indexOf(n)
    return COLORS[if (i >= 0) i % COLORS.size else COLORS.size - 1 - Math.floorMod(n.hashCode(), 3)]
}
private val COLORS = listOf(Brand.Sky, Brand.Gold, Brand.Mint, Brand.Rose, Color(0xFFB9A5FF), Brand.Flame, Color(0xFF2FC6B5), Color(0xFFFF9BD2), Color(0xFFC6D65A))

/** Minutes since midnight. It goes on while the screen is open. */
@Composable
internal fun minute() = produceState(Time.minuteOfDay()) { while (true) { value = Time.minuteOfDay(); delay(10_000) } }.value

@Composable
internal fun planOf(all: List<StudySession>, min: Int): Timetable.Plan {
    val change = watch { with(App.settings) { listOf(classes, exams, homework, subjectGoals, studySubjects, studyPlans, planFrom, planTo, planMost, planPeak, bestHour) } }
    return remember(all, min, change) { Timetable.today(all) }
}

/** The week with your classes, and the study plan of today. */
@Composable
fun TimetableScreen(onBack: () -> Unit, onStudy: () -> Unit) = GrowPage("Timetable", onBack) { pad ->
    val s = App.settings
    val classes = watch { Timetable.all() }
    val all by App.db.study().all().collectAsState(emptyList())
    val min = minute()
    val plan = planOf(all, min)
    var edit by remember { mutableStateOf<Timetable.Lesson?>(null) }
    var time by remember { mutableStateOf<String?>(null) }
    val fresh = Timetable.Lesson("", "", 0, 9 * 60, 10 * 60)

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 24.dp)) {
        if (classes.isNotEmpty()) item {
            SectionTitle("Study plan for today")
            PlanList(plan, classes, all, onStudy)
        }
        item {
            if (classes.isEmpty()) AppCard(Modifier.fillMaxWidth()) {
                Text("Add your classes", style = MaterialTheme.typography.titleMedium)
                Text("The app then plans your study each day around them. It looks at your exams, your goals for subjects and the classes of the day.",
                    style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 4.dp))
            } else {
                SectionTitle("Your week", Modifier.padding(top = 14.dp))
                Week(classes, plan, min) { edit = it }
            }
            Spacer(Modifier.height(12.dp))
            BigButton("+ Add a class", height = 50.dp) { edit = classes.lastOrNull()?.let { fresh.copy(start = it.start, end = it.end) } ?: fresh }
        }
        item {
            SectionTitle("When you can study", Modifier.padding(top = 14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                TimeBox("From", watch { s.planFrom }, Modifier.weight(1f)) { time = "from" }
                TimeBox("Until", watch { s.planTo }, Modifier.weight(1f)) { time = "to" }
            }
            IntSlider("At most each day", watch { s.planMost }, 30..300, step = 15, format = { Time.hm(it * 60L) }) { s.planMost = it }
            SwitchRow("Tell me when it is time", watch { s.planTell }, "A notice when a part of the plan begins.") { s.planTell = it }
            SwitchRow("Block distracting apps in class", watch { s.classBlock }, "The same apps as in a focus session. You can always hold to exit.") { s.classBlock = it }
        }
    }
    edit?.let { e -> ClassDialog(e) { edit = null } }
    time?.let { w ->
        TimeDialog(if (w == "from") "From" else "Until", if (w == "from") s.planFrom else s.planTo, onDismiss = { time = null }) {
            if (w == "from") { s.planFrom = it; if (s.planTo < it + 30) s.planTo = minOf(it + 180, 1439) } else { s.planTo = it; if (s.planFrom > it - 30) s.planFrom = maxOf(it - 180, 0) }
        }
    }
}

/** The grid: a column for each day. Filled = a class, outlined = study. The line is now. */
@Composable
private fun Week(classes: List<Timetable.Lesson>, plan: Timetable.Plan, now: Int, onClass: (Timetable.Lesson) -> Unit) {
    val today = Time.todayDate().dayOfWeek.value - 1
    val days = (0..6).filter { d -> d < 5 || d == today || classes.any { it.on(d) } }
    val first = (minOf(classes.minOf { it.start }, plan.blocks.minOfOrNull { it.start } ?: 1440)) / 60
    val last = ((maxOf(classes.maxOf { it.end }, plan.blocks.maxOfOrNull { it.end } ?: 0)) + 59) / 60
    val line = extra.stroke
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(extra.card).padding(top = 12.dp, bottom = 12.dp, end = 8.dp)) {
        Row(Modifier.padding(start = RULER, bottom = 8.dp)) {
            days.forEach { d ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(DAYS[d], style = MaterialTheme.typography.labelMedium, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal, color = if (d == today) MaterialTheme.colorScheme.primary else extra.muted)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().height(HOUR * (last - first) + 8.dp)) {
            val col = (maxWidth - RULER) / days.size
            fun y(min: Int) = HOUR * ((min - first * 60) / 60f) + 4.dp
            Canvas(Modifier.fillMaxSize()) {
                for (h in first..last) { val at = y(h * 60).toPx(); drawLine(line, Offset(RULER.toPx(), at), Offset(size.width, at), 1f) }
            }
            for (h in first until last) Text(Time.hhmm(h * 60), Modifier.width(RULER - 5.dp).offset(y = y(h * 60)), fontSize = 10.sp, maxLines = 1, color = extra.muted, textAlign = TextAlign.End)
            days.forEachIndexed { i, d ->
                val x = RULER + col * i
                if (d == today) Box(Modifier.offset(x = x).width(col).height(maxHeight).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.06f)))
                classes.filter { it.on(d) }.forEach { c ->
                    Box(Modifier.offset(x = x + 1.5.dp, y = y(c.start) + 1.dp).width(col - 3.dp).height((HOUR * ((c.end - c.start) / 60f) - 2.dp).coerceAtLeast(14.dp))
                        .clip(RoundedCornerShape(7.dp)).background(tint(c.name, classes).copy(alpha = 0.85f)).clickable { onClass(c) }.padding(horizontal = 4.dp, vertical = 2.dp)) {
                        Text(c.name, fontSize = 10.sp, lineHeight = 11.sp, fontWeight = FontWeight.SemiBold, color = Brand.Ink, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (d == today) {
                    plan.blocks.forEach { b ->
                        val t = tint(b.need.name.substringAfter(' '), classes)
                        Box(Modifier.offset(x = x + 1.5.dp, y = y(b.start) + 1.dp).width(col - 3.dp).height((HOUR * (b.min / 60f) - 2.dp).coerceAtLeast(10.dp))
                            .clip(RoundedCornerShape(7.dp)).background(t.copy(alpha = 0.18f)).border(1.5.dp, t, RoundedCornerShape(7.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
                            if (b.min >= 25) Text(b.need.name.substringAfter(' '), fontSize = 9.sp, lineHeight = 10.sp, color = t, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (now in first * 60..last * 60) Box(Modifier.offset(x = x, y = y(now) - 1.dp).width(col).height(2.dp).background(tone.Rose))
                }
            }
        }
    }
}

/** The blocks of today, each with a Start. */
@Composable
private fun PlanList(plan: Timetable.Plan, classes: List<Timetable.Lesson>, all: List<StudySession>, onStudy: () -> Unit) {
    val start = rememberStudyStart()
    val on = watch(App.lock) { App.lock.studyOn }
    AppCard(Modifier.fillMaxWidth(), onClick = if (on) onStudy else null) {
        if (on) { Text("You study now", style = MaterialTheme.typography.titleMedium); Text("Tap to see the timer.", style = MaterialTheme.typography.bodySmall, color = extra.muted); return@AppCard }
        if (plan.blocks.isEmpty()) {
            Text(if (all.any { it.day == Time.today() }) "Nothing more for today" else "Nothing planned", style = MaterialTheme.typography.titleMedium)
            Text(if (plan.left > 0) "There is no free time left before ${Time.hhmm(App.settings.planTo)}, or you did your minutes for today." else "Add an exam or a goal for a subject on the Study page. They come into this plan.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted)
            return@AppCard
        }
        plan.blocks.forEachIndexed { i, b ->
            Row(Modifier.fillMaxWidth().clickable { App.settings.studySubject = b.need.key; start(App.settings.studyKind, b.need.key, b.min * 60) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(width = 4.dp, height = 40.dp).clip(RoundedCornerShape(2.dp)).background(tint(b.need.name.substringAfter(' '), classes)))
                Spacer(Modifier.width(12.dp))
                Text(Time.hhmm(b.start), style = MaterialTheme.typography.titleSmall, maxLines = 1, modifier = Modifier.width(68.dp))
                Column(Modifier.weight(1f)) {
                    Text("${b.need.name}, ${b.min} min", style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(b.need.why, style = MaterialTheme.typography.bodySmall, color = extra.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Pill("Start", filled = i == 0)
            }
        }
        if (plan.left > 0) Text("${plan.left} min do not fit today. The app divides them over the next days.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/** On the Study page. */
@Composable
fun TimetableCard(all: List<StudySession>, onOpen: () -> Unit) {
    val classes = watch { Timetable.all() }
    val next = planOf(all, minute()).blocks.firstOrNull()
    AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            com.lockedin.morning.ui.theme.Pic("🗓️", 26.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(if (classes.isEmpty()) "Plan around your classes" else next?.let { "${Time.hhmm(it.start)}, ${it.need.name.substringAfter(' ')}, ${it.min} min" } ?: "Nothing more for today", style = MaterialTheme.typography.titleMedium)
                Text(if (classes.isEmpty()) "Type your timetable. The app finds the best time to study each day." else next?.need?.why ?: "Tap to see your week.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

@Composable
private fun ClassDialog(first: Timetable.Lesson, onClose: () -> Unit) {
    var c by remember { mutableStateOf(first) }
    var time by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(if (first.id.isEmpty()) "New class" else "Change class") },
        text = {
            Column {
                OutlinedTextField(c.name, { c = c.copy(name = it.replace("\n", "").replace(":", "").take(30)) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Subject, for example Maths") })
                DayPicker(c.days) { c = c.copy(days = it) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    TimeBox("Starts", c.start, Modifier.weight(1f)) { time = "start" }
                    TimeBox("Ends", c.end, Modifier.weight(1f)) { time = "end" }
                }
                if (c.end <= c.start) Text("The end must be after the start.", style = MaterialTheme.typography.bodySmall, color = tone.Rose, modifier = Modifier.padding(top = 6.dp))
                else Text("Is it at another time on another day? Add it again with the same name.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 6.dp))
                if (first.id.isNotEmpty()) TextButton(onClick = { Timetable.remove(first.id); onClose() }) { Text("Delete this class", color = tone.Rose) }
            }
        },
        confirmButton = { TextButton(enabled = c.name.isNotBlank() && c.days != 0 && c.end > c.start, onClick = { Timetable.save(c.copy(name = c.name.trim())); onClose() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } },
    )
    time?.let { w ->
        TimeDialog(if (w == "start") "Starts" else "Ends", if (w == "start") c.start else c.end, onDismiss = { time = null }) {
            c = if (w == "start") c.copy(start = it, end = (it + c.end - c.start).coerceIn(it + 5, 1439)) else c.copy(end = it)
        }
    }
}
