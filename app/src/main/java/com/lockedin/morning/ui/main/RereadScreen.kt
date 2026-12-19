package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Reread
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM")

/** Spaced re-reading plan for an exam's chapters: 1, 3, 7, 14 and 30 days after you read them. */
@Composable
fun RereadScreen(id: String, onBack: () -> Unit) = GrowPage("Re-read plan", onBack) { pad ->
    val e = watch { Exams.byId(id) }
    if (e == null) {
        Text("This exam is gone.", Modifier.padding(pad).padding(20.dp))
        return@GrowPage
    }
    val today = remember { Time.todayDate() }
    val all = watch { Reread.items(e, today) }
    val due = all.filter { it.state == Reread.State.Due }.sortedBy { it.daysUntil }
    val soon = all.filter { it.state == Reread.State.Soon }.sortedBy { it.daysUntil }
    val ready = all.filter { it.state == Reread.State.Ready }
    val unread = all.filter { it.state == Reread.State.Unread }
    val ctx = LocalContext.current

    LazyColumn(
        Modifier.fillMaxSize().padding(pad),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { Hero(e.title, due.size, soon.size, ready.size) }

        if (due.isNotEmpty()) item {
            SectionTitle("Due now")
            Group {
                due.forEachIndexed { i, item ->
                    if (i > 0) GroupLine(16.dp)
                    DueRow(item) {
                        Haptics.tick(ctx)
                        Reread.mark(e.id, item.chapter.name, today)
                    }
                }
            }
        }

        if (soon.isNotEmpty()) item {
            SectionTitle("Coming up")
            Group {
                soon.forEachIndexed { i, item ->
                    if (i > 0) GroupLine(16.dp)
                    SoonRow(item, today, onMark = {
                        Haptics.tick(ctx)
                        Reread.mark(e.id, item.chapter.name, today)
                    }, onUndo = {
                        Reread.unmark(e.id, item.chapter.name, today)
                    })
                }
            }
        }

        if (ready.isNotEmpty()) item {
            SectionTitle("Ready for the exam")
            Group {
                ready.forEachIndexed { i, item ->
                    if (i > 0) GroupLine(16.dp)
                    ReadyRow(item, today) { Reread.unmark(e.id, item.chapter.name, today) }
                }
            }
        }

        if (unread.isNotEmpty()) item {
            SectionTitle("Read first")
            Group {
                unread.forEachIndexed { i, item ->
                    if (i > 0) GroupLine(16.dp)
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Tick(false, "Mark ${item.chapter.name} as read") {
                            Haptics.tick(ctx)
                            Exams.setDone(e.id, item.chapter.name, true)
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.chapter.name, style = MaterialTheme.typography.titleMedium)
                            Text("Tick when you finish reading it once", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                    }
                }
            }
        }

        item {
            Text(
                "Each chapter comes back after 1, 3, 7, 14 and 30 days. A re-read due on or after the exam moves to the day before.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
    }
}

/** Shows how many chapters are due and illustrates how spaced re-reads keep memory strong. */
@Composable
private fun Hero(title: String, due: Int, soon: Int, ready: Int) {
    val mint = tone.Mint
    val gold = tone.Gold
    val stroke = extra.stroke
    val muted = extra.muted
    val measurer = rememberTextMeasurer()
    val axisStyle = TextStyle(fontSize = 10.sp, color = muted)
    val headline = when {
        due == 1 -> "1 chapter due"
        due > 1 -> "$due chapters due"
        soon > 0 -> "All caught up"
        ready > 0 -> "Ready for $title"
        else -> "Start with one chapter"
    }
    val sub = when {
        due > 0 -> "Re-read briefly today, before it fades."
        soon > 0 -> "$soon waiting for their next day."
        ready > 0 -> "Every finished chapter is fresh."
        else -> "Tick a chapter below to start its schedule."
    }
    AppCard(Modifier.fillMaxWidth(), padding = PaddingValues(0.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(120.dp).padding(start = 18.dp, end = 18.dp, top = 16.dp)
                .semantics { contentDescription = "Re-reading curve: memory lifts again at 1, 3, 7 and 14 days." },
        ) {
            val padX = 6.dp.toPx()
            val w = size.width - padX * 2
            val h = size.height
            val base = h - 22.dp.toPx()
            val top = 10.dp.toPx()
            val maxDay = 30f
            val xOf = { d: Float -> padX + (d / maxDay) * w }
            val yOf = { s: Float -> base - (base - top) * s }

            // Subtle baseline.
            drawLine(stroke, Offset(padX, base), Offset(padX + w, base), 1.5.dp.toPx(), StrokeCap.Round)

            // Path rises straight up at each re-read stop (day 1, 4, 11, 25).
            val path = Path()
            val steps = 180
            for (i in 0..steps) {
                val d = (i / steps.toFloat()) * maxDay
                val pt = Offset(xOf(d), yOf(Reread.curve(d)))
                if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
            }
            drawPath(path, mint, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))

            // Dots and subtle interval labels at each re-read moment.
            listOf(0f to "0", 1f to "+1d", 4f to "+3d", 11f to "+7d", 25f to "+14d").forEachIndexed { idx, (d, label) ->
                val x = xOf(d)
                drawCircle(if (idx == 0) gold else mint, 4.5.dp.toPx(), Offset(x, yOf(1f)))
                if (idx != 1) { // +1d sits close to 0; skip its text so labels stay clean
                    val m = measurer.measure(label, axisStyle)
                    drawText(m, topLeft = Offset((x - m.size.width / 2f).coerceIn(0f, size.width - m.size.width), base + 5.dp.toPx()))
                }
            }
        }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp, top = 6.dp)) {
            Text(headline, style = MaterialTheme.typography.headlineMedium, color = if (due > 0) gold else mint)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 2.dp))
        }
    }
}

@Composable
private fun DueRow(it: Reread.Item, onMark: () -> Unit) {
    val late = -it.daysUntil
    val sub = buildString {
        if (late <= 0) append("Due today") else append(if (late == 1) "1 day late" else "$late days late")
        append(" · re-read ${it.passes.size + 1}")
    }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(it.chapter.name, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (late > 0) tone.Rose else tone.Gold)
            Spacer(Modifier.height(6.dp))
            PassDots(it.passes.size)
        }
        Spacer(Modifier.width(10.dp))
        TextButton(onClick = onMark) { Text("Done", color = tone.Mint) }
    }
}

@Composable
private fun SoonRow(it: Reread.Item, today: LocalDate, onMark: () -> Unit, onUndo: () -> Unit) {
    val didToday = today in it.passes
    val nextLabel = it.next?.let { d ->
        val day = d.format(SHORT_DAY)
        if (it.daysUntil == 1) "Next: tomorrow ($day)" else "Next: $day (in ${it.daysUntil} days)"
    } ?: ""
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(it.chapter.name, style = MaterialTheme.typography.titleMedium)
            Text(nextLabel, style = MaterialTheme.typography.bodySmall, color = extra.muted)
            Spacer(Modifier.height(6.dp))
            PassDots(it.passes.size)
        }
        Spacer(Modifier.width(8.dp))
        if (didToday) TextButton(onClick = onUndo) { Text("Undo", color = extra.muted) }
        else TextButton(onClick = onMark) { Text("Done", color = extra.muted) }
    }
}

@Composable
private fun ReadyRow(it: Reread.Item, today: LocalDate, onUndo: () -> Unit) {
    val didToday = today in it.passes
    val n = it.passes.size
    val sub = when {
        n == 0 -> "Read close to the exam"
        n == 1 -> "Re-read once before the exam"
        else -> "Re-read $n times before the exam"
    }
    LineRow(
        Icons.Rounded.Check, it.chapter.name, sub, tint = tone.Mint,
        end = if (didToday) ({ TextButton(onClick = onUndo) { Text("Undo", color = extra.muted) } }) else null,
    )
}

/** Shows the 5 spaced re-read stops: filled for done, outlined for remaining. */
@Composable
private fun PassDots(done: Int) {
    val mint = tone.Mint
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    Row(
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = "$done of ${Reread.GAPS.size} re-reads done" },
    ) {
        repeat(Reread.GAPS.size) { i ->
            Box(Modifier.size(8.dp).clip(CircleShape).background(if (i < done) mint else track))
        }
        if (done > Reread.GAPS.size) Text("+$done", style = MaterialTheme.typography.labelSmall, color = mint)
    }
}
