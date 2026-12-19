package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.School
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Timetable
import com.lockedin.morning.learn.Week
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.Medal
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle as DayStyle
import java.util.Locale

private const val TOP = 7 * 60
private const val BOTTOM = 22 * 60

/** The next 7 days: when you study for each exam, around your classes. You can send it to your calendar app. */
@Composable
fun WeekScreen(onBack: () -> Unit, onShare: () -> Unit = {}) = GrowPage("Week plan", onBack) { pad ->
    val ctx = LocalContext.current
    val today = remember { Time.todayDate() }
    val classes = remember { Timetable.all() }
    val exams = remember { Exams.coming() }
    val days = remember {
        val s = App.settings
        Week.days(today, classes, exams, s.planFrom, s.planTo, s.planMost, Time.minuteOfDay())
    }
    val palette = listOf(tone.Mint, tone.Gold, tone.Rose, tone.Sky)
    val colors = exams.mapIndexed { i, e -> e.key to palette[i % palette.size] }.toMap()
    val blocks = days.sumOf { it.blocks.size }

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
        if (exams.isEmpty()) {
            Column(Modifier.fillMaxWidth().padding(top = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Medal("🗓️", tint = tone.Sky)
                Spacer(Modifier.height(14.dp))
                Text("No week plan yet", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text("Add an exam in Study. Then the app plans your next 7 days around your classes.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            }
            return@Column
        }
        Text("Study blocks for the next 7 days. Soft blocks are your classes.", color = extra.muted, modifier = Modifier.padding(bottom = 12.dp))
        Grid(days, today, colors)
        Row(Modifier.padding(top = 10.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            val used = days.flatMap { d -> d.blocks.map { it.key } }.toSet()
            exams.filter { it.key in used }.forEach { e ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(colors[e.key] ?: Color.Gray))
                    Text(e.title, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        if (blocks == 0) Text("No free time is left for study in the next 7 days. Change your study hours in Settings.", color = extra.muted, modifier = Modifier.padding(vertical = 12.dp))
        val day = DateTimeFormatter.ofPattern("EEEE d MMMM")
        for (d in days.filter { it.blocks.isNotEmpty() }) {
            Text((if (d.date == today) "Today, " else "") + d.date.format(day), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
            Group {
                d.blocks.forEachIndexed { i, b ->
                    if (i > 0) GroupLine()
                    LineRow(Icons.Rounded.School, b.title, "${Time.hhmm(b.start)} to ${Time.hhmm(b.end)}", tint = colors[b.key] ?: MaterialTheme.colorScheme.primary,
                        end = { Text("${b.end - b.start} min", style = MaterialTheme.typography.labelLarge, color = extra.muted) })
                }
            }
        }
        if (blocks > 0) {
            Spacer(Modifier.height(20.dp))
            BigButton("Add to your calendar", Modifier.fillMaxWidth()) {
                try { Week.share(ctx, days) } catch (x: Exception) { android.widget.Toast.makeText(ctx, "Could not share the plan: ${x.message}", android.widget.Toast.LENGTH_LONG).show() }
            }
        }
        Spacer(Modifier.height(10.dp))
        GhostButton("Share timeline with a friend", onClick = onShare)
        Spacer(Modifier.height(24.dp))
    }
}

/** Seven columns, one for each day. Time goes down. Classes are soft, study blocks have the colour of the exam. */
@Composable
private fun Grid(days: List<Week.Day>, today: java.time.LocalDate, colors: Map<String, Color>) {
    val measure = rememberTextMeasurer()
    val muted = extra.muted
    val stroke = extra.stroke
    val ink = MaterialTheme.colorScheme.onSurface
    val primary = MaterialTheme.colorScheme.primary
    val label = TextStyle(fontSize = 11.sp, color = muted)
    val head = TextStyle(fontSize = 12.sp, color = ink)
    val headToday = TextStyle(fontSize = 12.sp, color = primary, fontWeight = FontWeight.Bold)
    val desc = days.joinToString(". ") { d -> d.date.dayOfWeek.getDisplayName(DayStyle.FULL, Locale.ENGLISH) + ": " + (if (d.blocks.isEmpty()) "no study" else d.blocks.joinToString(", ") { "${it.title} ${Time.hhmm(it.start)}" }) }
    Canvas(Modifier.fillMaxWidth().height(380.dp).clip(MaterialTheme.shapes.large).background(extra.card).semantics { contentDescription = desc }) {
        val left = 34.dp.toPx(); val right = size.width - 8.dp.toPx(); val top = 34.dp.toPx(); val bottom = size.height - 16.dp.toPx()
        val col = (right - left) / days.size
        fun y(m: Int) = top + (bottom - top) * ((m.coerceIn(TOP, BOTTOM) - TOP) / (BOTTOM - TOP).toFloat())
        for (h in listOf(7, 10, 13, 16, 19, 22)) {
            drawLine(stroke, Offset(left, y(h * 60)), Offset(right, y(h * 60)), 1.dp.toPx())
            val t = measure.measure("$h:00", label)
            drawText(t, topLeft = Offset(left - t.size.width - 4.dp.toPx(), y(h * 60) - t.size.height / 2f))
        }
        days.forEachIndexed { i, d ->
            val x = left + col * i
            val now = d.date == today
            if (now) drawRoundRect(primary.copy(alpha = 0.10f), Offset(x + 1.dp.toPx(), 4.dp.toPx()), Size(col - 2.dp.toPx(), bottom - 4.dp.toPx()), CornerRadius(10.dp.toPx()))
            val t = measure.measure(d.date.dayOfWeek.getDisplayName(DayStyle.SHORT, Locale.ENGLISH).take(3), if (now) headToday else head)
            drawText(t, topLeft = Offset(x + (col - t.size.width) / 2, 8.dp.toPx()))
            val n = measure.measure("${d.date.dayOfMonth}", label)
            drawText(n, topLeft = Offset(x + (col - n.size.width) / 2, 8.dp.toPx() + t.size.height))
            val pad = 2.dp.toPx()
            for (c in d.classes) {
                if (c.end <= TOP || c.start >= BOTTOM) continue
                drawRoundRect(muted.copy(alpha = 0.22f), Offset(x + pad, y(c.start)), Size(col - 2 * pad, (y(c.end) - y(c.start)).coerceAtLeast(3.dp.toPx())), CornerRadius(5.dp.toPx()))
            }
            for (b in d.blocks) {
                if (b.end <= TOP || b.start >= BOTTOM) continue
                drawRoundRect(colors[b.key] ?: primary, Offset(x + pad * 2, y(b.start)), Size(col - 4 * pad, (y(b.end) - y(b.start)).coerceAtLeast(4.dp.toPx())), CornerRadius(6.dp.toPx()))
            }
        }
    }
}
