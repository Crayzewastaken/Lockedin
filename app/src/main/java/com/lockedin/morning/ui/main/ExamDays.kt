package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Minutes of study for [e] on each day. */
fun examMinutes(e: Exams.Exam, sessions: List<com.lockedin.morning.data.StudySession>): Map<String, Int> =
    sessions.filter { Exams.forSubject(it.subject)?.id == e.id }.groupBy { it.day }.mapValues { (_, l) -> l.sumOf { it.sec } / 60 }

/**
 * One square for each day from the day you added the exam to the exam day.
 * A filled square is a day that you studied for it: the more minutes, the stronger the colour.
 */
@Composable
fun ExamDays(e: Exams.Exam, today: LocalDate, modifier: Modifier = Modifier) {
    val start = (Time.parse(e.created) ?: today).let { if (ChronoUnit.DAYS.between(it, e.day) > 59) e.day.minusDays(59) else it }
    val sessions by remember(e.id, start) { App.db.study().since(Time.format(start)) }.collectAsState(emptyList())
    val mins = remember(sessions, e) { examMinutes(e, sessions) }
    val days = (0..ChronoUnit.DAYS.between(start, e.day).toInt().coerceAtLeast(0)).map { start.plusDays(it.toLong()) }
    val past = days.filter { !it.isAfter(today) }
    val studied = past.count { (mins[Time.format(it)] ?: 0) > 0 }
    val total = mins.values.sum()
    val top = (mins.values.maxOrNull() ?: 1).coerceAtLeast(1)
    val mint = tone.Mint; val gold = tone.Gold; val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest; val stroke = extra.stroke
    val say = if (past.isEmpty()) "The days to the exam" else "You studied for it on $studied of ${past.size} days"

    Column(modifier) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val gap = 4.dp
            // Up to 30 squares in a row; bigger squares when there are few days.
            val perRow = days.size.coerceIn(1, 30)
            val cell = min((maxWidth - gap * (perRow - 1)) / perRow, 26.dp)
            val rows = (days.size + perRow - 1) / perRow
            Canvas(Modifier.fillMaxWidth().height(cell * rows + gap * (rows - 1)).semantics { contentDescription = "$say. ${Time.hm(total * 60L)} in all." }) {
                val c = cell.toPx(); val g = gap.toPx(); val r = CornerRadius(c * 0.28f)
                days.forEachIndexed { i, d ->
                    val o = Offset((i % perRow) * (c + g), (i / perRow) * (c + g))
                    val m = mins[Time.format(d)] ?: 0
                    when {
                        d == e.day -> drawRoundRect(gold, o, Size(c, c), r)
                        d.isAfter(today) -> drawRoundRect(stroke, o, Size(c, c), r, style = Stroke(1.dp.toPx()))
                        m > 0 -> drawRoundRect(mint.copy(alpha = 0.35f + 0.65f * m / top), o, Size(c, c), r)
                        else -> drawRoundRect(track, o, Size(c, c), r)
                    }
                    if (d == today && d != e.day) drawRoundRect(primary, o, Size(c, c), r, style = Stroke(2.dp.toPx()))
                }
            }
        }
        Text(
            if (past.isEmpty()) "Each square is a day. The gold one is the exam."
            else "$say. " + (if (total > 0) "${Time.hm(total * 60L)} in all." else "Start a study session for this exam to fill the squares."),
            style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 8.dp),
        )
    }
}
