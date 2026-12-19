package com.lockedin.morning.ui.main

import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/**
 * All coming exams on one time line: a bar for each exam from the day you added it to the exam day.
 * The filled part is the share of chapters done. The line is today. You see which exams crowd together.
 */
@Composable
fun ExamSeason(exams: List<Exams.Exam>, today: LocalDate, onOpen: (String) -> Unit) {
    if (exams.size < 2) return
    val first = minOf(today, exams.minOf { Time.parse(it.created)?.coerceAtMost(it.day) ?: today })
    val last = exams.maxOf { it.day }
    val span = ChronoUnit.DAYS.between(first, last).coerceAtLeast(1).toFloat()
    fun at(d: LocalDate) = ChronoUnit.DAYS.between(first, d) / span
    val primary = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val gold = tone.Gold; val mint = tone.Mint; val rose = tone.Rose
    val fmt = DateTimeFormatter.ofPattern("d MMM")
    // Two exams within 3 days of each other: the second one needs an early start.
    val close = exams.sortedBy { it.day }.zipWithNext().filter { (a, b) -> ChronoUnit.DAYS.between(a.day, b.day) <= 3 }.flatMap { listOf(it.first.id, it.second.id) }.toSet()

    AppCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Exam season", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("Share", style = MaterialTheme.typography.labelLarge, color = primary, modifier = Modifier.clickable { onOpen("timeline") }.padding(vertical = 4.dp, horizontal = 4.dp))
        }
        Text(
            if (close.isNotEmpty()) "Some exams are close together. Start the later one early." else "${exams.size} exams. The line is today.",
            style = MaterialTheme.typography.bodySmall, color = if (close.isNotEmpty()) rose else extra.muted, modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
        )
        exams.sortedBy { it.day }.forEach { e ->
            Row(Modifier.fillMaxWidth().clickable { onOpen("exam/${e.id}") }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.width(92.dp)) {
                    Text(e.title, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(e.day.format(fmt), style = MaterialTheme.typography.labelSmall, color = if (e.id in close) rose else extra.muted)
                }
                BoxWithConstraints(Modifier.weight(1f).height(22.dp)) {
                    val from = at(Time.parse(e.created)?.coerceAtMost(e.day) ?: today)
                    val to = at(e.day)
                    val now = at(today)
                    Canvas(Modifier.fillMaxWidth().height(22.dp).semantics { contentDescription = "${e.title}: ${e.say(today)}" }) {
                        val h = 10.dp.toPx(); val y = (size.height - h) / 2; val r = CornerRadius(h / 2)
                        val x0 = size.width * from; val x1 = size.width * to
                        drawRoundRect(track, Offset(x0, y), Size((x1 - x0).coerceAtLeast(h), h), r)
                        val done = (x1 - x0) * e.fraction
                        if (done > 0f) drawRoundRect(mint, Offset(x0, y), Size(done.coerceAtLeast(h), h), r)
                        drawCircle(gold, h * 0.75f, Offset(x1, size.height / 2))
                        val tx = size.width * now
                        drawLine(primary, Offset(tx, 0f), Offset(tx, size.height), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)))
                    }
                }
            }
        }
    }
}

/** Opens the calendar app with the exam as an all-day event. No permission is needed: you save it there. */
fun addToCalendar(ctx: Context, e: Exams.Exam) {
    val zone = ZoneId.of("UTC")
    val start = e.day.atStartOfDay(zone).toInstant().toEpochMilli()
    val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
        .putExtra(CalendarContract.Events.TITLE, "${e.title} exam")
        .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true)
        .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
        .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 86_400_000L)
        .putExtra(CalendarContract.Events.DESCRIPTION, "Chapters: " + e.chapters.joinToString(", ") { it.name })
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try { ctx.startActivity(i) } catch (_: Exception) {
        android.widget.Toast.makeText(ctx, "No calendar app found.", android.widget.Toast.LENGTH_SHORT).show()
    }
}
