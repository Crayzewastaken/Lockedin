package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Results
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/** Your exam marks, and the hours that you studied for each exam. */
@Composable
fun ResultsScreen(onBack: () -> Unit) = GrowPage("Exam results", onBack) { pad ->
    var version by remember { mutableIntStateOf(0) }
    var points by remember { mutableStateOf<List<Results.Point>?>(null) }
    LaunchedEffect(version) { points = Results.points() }
    val past = remember(version) { Exams.past() }
    var edit by remember { mutableStateOf<Exams.Exam?>(null) }
    val list = points ?: return@GrowPage

    LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp)) {
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Scatter(list)
                Text(Results.say(list), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 12.dp))
            }
            Text("Hours count the study sessions for an exam, from the day you added it. Study from a lesson or cards is not in them.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp))
        }
        item { SectionTitle("Your exams") }
        if (past.isEmpty()) item {
            Text("No exams are over yet. Add your exams on the Study tab.", color = extra.muted)
        } else item {
            Group {
                past.forEachIndexed { i, e ->
                    if (i > 0) GroupLine()
                    val p = list.firstOrNull { it.exam.id == e.id }
                    LineRow(null, e.title,
                        e.day.format(DateTimeFormatter.ofPattern("d MMM yyyy")) + (p?.let { ". ${Time.hm(it.minutes * 60L)} of study" } ?: ""),
                        onClick = { edit = e },
                        end = {
                            if (e.mark in 0..100) Text("${e.mark}%", style = MaterialTheme.typography.titleLarge, color = moodColor(e.mood))
                            else Text("Add mark", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        })
                }
            }
        }
    }
    edit?.let { e -> MarkDialog(e, onClose = { edit = null; version++ }) }
}

@Composable
private fun moodColor(mood: Int) = when (mood) { 1 -> tone.Rose; 2 -> tone.Gold; 3 -> tone.Mint; else -> MaterialTheme.colorScheme.primary }

/** Hours of study across, mark up. One dot for each exam; the dashed line is the trend. */
@Composable
private fun Scatter(points: List<Results.Point>) {
    val measure = rememberTextMeasurer()
    val muted = extra.muted
    val grid = extra.stroke
    val ink = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val colors = points.map { moodColor(it.exam.mood) }
    val hours = points.map { it.minutes / 60.0 }
    val maxH = ceil((hours.maxOrNull() ?: 0.0).coerceAtLeast(1.0) * 1.15).coerceAtLeast(2.0)
    val fit = Results.fit(hours.zip(points.map { it.mark.toDouble() }))
    val label = TextStyle(fontSize = 11.sp, color = muted)
    val name = TextStyle(fontSize = 12.sp, color = ink)
    Canvas(Modifier.fillMaxWidth().height(230.dp).semantics {
        contentDescription = points.joinToString(". ") { "${it.exam.title}: ${it.mark}% after ${Time.hm(it.minutes * 60L)}" }.ifEmpty { "No marks yet" }
    }) {
        val left = 34.dp.toPx(); val bottom = size.height - 22.dp.toPx(); val top = 8.dp.toPx(); val right = size.width - 8.dp.toPx()
        fun x(h: Double) = (left + (right - left) * (h / maxH)).toFloat()
        fun y(m: Double) = (bottom - (bottom - top) * (m / 100.0)).toFloat()
        for (m in listOf(0, 50, 100)) {
            drawLine(grid, Offset(left, y(m.toDouble())), Offset(right, y(m.toDouble())), 1.dp.toPx())
            val t = measure.measure("$m%", label)
            drawText(t, topLeft = Offset(left - t.size.width - 6.dp.toPx(), y(m.toDouble()) - t.size.height / 2))
        }
        val step = if (maxH <= 6) 1 else if (maxH <= 15) 3 else if (maxH <= 40) 10 else 20
        var h = 0
        while (h <= maxH) {
            val t = measure.measure("${h}h", label)
            drawText(t, topLeft = Offset(x(h.toDouble()) - t.size.width / 2, bottom + 4.dp.toPx()))
            h += step
        }
        fit?.let { f ->
            val a = f.intercept.coerceIn(0.0, 100.0)
            val b = (f.intercept + f.slope * maxH).coerceIn(0.0, 100.0)
            drawLine(primary.copy(alpha = 0.7f), Offset(x(0.0), y(a)), Offset(x(maxH), y(b)), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
        }
        points.forEachIndexed { i, p ->
            val c = Offset(x(hours[i]), y(p.mark.toDouble()))
            drawCircle(colors[i], 7.dp.toPx(), c)
            drawCircle(ink.copy(alpha = 0.25f), 7.dp.toPx(), c, style = Stroke(1.dp.toPx()))
            val t = measure.measure(p.exam.title.take(14), name)
            val tx = (c.x + 10.dp.toPx()).let { if (it + t.size.width > right) c.x - 10.dp.toPx() - t.size.width else it }
            drawText(t, topLeft = Offset(tx, (c.y - t.size.height / 2).coerceIn(0f, bottom - t.size.height)))
        }
    }
}

@Composable
private fun MarkDialog(e: Exams.Exam, onClose: () -> Unit) {
    var text by remember { mutableStateOf(if (e.mark in 0..100) "${e.mark}" else "") }
    val n = text.trim().removeSuffix("%").toIntOrNull()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Your mark for ${e.title}") },
        text = {
            Column {
                OutlinedTextField(text, { text = it.filter { c -> c.isDigit() }.take(3) }, Modifier.fillMaxWidth(), singleLine = true,
                    label = { Text("Percent, 0 to 100") }, suffix = { Text("%") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Spacer(Modifier.height(6.dp))
                Text("Only you see it.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        },
        confirmButton = { TextButton(enabled = n != null && n in 0..100, onClick = { Exams.setMark(e.id, n!!); onClose() }) { Text("Save") } },
        dismissButton = {
            if (e.mark in 0..100) TextButton(onClick = { Exams.setMark(e.id, -1); onClose() }) { Text("Remove", color = tone.Rose) }
            else TextButton(onClick = onClose) { Text("Cancel") }
        },
    )
}
