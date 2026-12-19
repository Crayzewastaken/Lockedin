package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Paper
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.Group
import com.lockedin.morning.ui.theme.GroupLine
import com.lockedin.morning.ui.theme.LineRow
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.delay

/** Time a real paper. The phone is the clock, and shows the mark that you should be at. */
@Composable
fun PaperScreen(id: String, onBack: () -> Unit, onOpen: (String) -> Unit = {}) = GrowPage("Past paper", onBack) { pad ->
    val e = remember(id) { Exams.byId(id) }
    // 0 setup, 1 running, 2 score, 3 result
    var phase by rememberSaveable { mutableStateOf(0) }
    var minutes by rememberSaveable { mutableStateOf("60") }
    var marks by rememberSaveable { mutableStateOf("60") }
    var reading by rememberSaveable { mutableStateOf("0") }
    var startMs by rememberSaveable { mutableStateOf(0L) }
    var pausedTotal by rememberSaveable { mutableStateOf(0L) }
    var pausedAt by rememberSaveable { mutableStateOf(0L) }   // 0 = running
    var usedSec by rememberSaveable { mutableStateOf(0) }
    var score by rememberSaveable { mutableStateOf("") }
    var savedScore by rememberSaveable { mutableStateOf(0) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val totalMin = minutes.toIntOrNull() ?: 0
    val total = marks.toIntOrNull() ?: 0
    val read = reading.toIntOrNull() ?: 0

    if (phase == 1) {
        val view = LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
        LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(250) } }
    }
    fun elapsedSec(): Int = (((if (pausedAt > 0) pausedAt else now) - startMs - pausedTotal) / 1000).toInt().coerceAtLeast(0)

    Box(Modifier.fillMaxSize().padding(pad)) {
        if (e == null) { Text("This exam is gone.", Modifier.padding(20.dp)); return@Box }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
            when (phase) {
                0 -> Setup(e.title, e.id, minutes, marks, reading, { minutes = it }, { marks = it }, { reading = it }) {
                    startMs = System.currentTimeMillis(); now = startMs; pausedTotal = 0; pausedAt = 0; phase = 1
                }
                1 -> Running(
                    elapsed = elapsedSec(), totalMin = totalMin, marks = total, readingMin = read, paused = pausedAt > 0,
                    onPause = {
                        if (pausedAt > 0) { pausedTotal += System.currentTimeMillis() - pausedAt; pausedAt = 0 }
                        else pausedAt = System.currentTimeMillis()
                    },
                    onFinish = { usedSec = elapsedSec(); pausedAt = if (pausedAt > 0) pausedAt else System.currentTimeMillis(); phase = 2 },
                )
                2 -> {
                    val n = score.toIntOrNull()
                    Text(e.title, style = MaterialTheme.typography.headlineSmall)
                    Text("You used ${Paper.clock(usedSec)}.", color = extra.muted, modifier = Modifier.padding(top = 4.dp))
                    OutlinedTextField(
                        score, { score = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth().padding(top = 20.dp), singleLine = true,
                        label = { Text("Your score") }, suffix = { Text("of $total") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        isError = n != null && n > total,
                        supportingText = { Text(if (n != null && n > total) "The score cannot be more than $total." else "Mark your paper. Type the marks that you got.") },
                    )
                    Spacer(Modifier.height(16.dp))
                    BigButton("Save", Modifier.fillMaxWidth(), enabled = n != null && n in 0..total) {
                        val mins = ((usedSec + 30) / 60).coerceAtLeast(1)
                        Paper.save(e.id, Paper.Attempt(Time.today(), mins, n!!, total))
                        Progress.log("study", "Past paper: $n of $total in $mins min", e.title)
                        savedScore = n; phase = 3
                    }
                }
                else -> Result(e.id, savedScore, total, usedSec, onBack) { onOpen("mistakes/${e.id}") }
            }
        }
    }
}

@Composable
private fun Setup(title: String, id: String, minutes: String, marks: String, reading: String,
                  onMinutes: (String) -> Unit, onMarks: (String) -> Unit, onReading: (String) -> Unit, onStart: () -> Unit) {
    val history = remember(id) { Paper.history(id) }
    val m = minutes.toIntOrNull() ?: 0
    val t = marks.toIntOrNull() ?: 0
    val r = reading.toIntOrNull() ?: 0
    val ok = Paper.valid(m, t, r)
    Text(title, style = MaterialTheme.typography.headlineSmall)
    Text("Print a real paper. Write on paper. The phone keeps the time.", color = extra.muted, modifier = Modifier.padding(top = 4.dp, bottom = 16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        NumberField("Minutes", minutes, Modifier.weight(1f), "${Paper.MIN_MINUTES} to ${Paper.MAX_MINUTES}", m !in Paper.MIN_MINUTES..Paper.MAX_MINUTES, onMinutes)
        NumberField("Marks", marks, Modifier.weight(1f), "1 to ${Paper.MAX_MARKS}", t !in Paper.MIN_MARKS..Paper.MAX_MARKS, onMarks)
    }
    NumberField("Reading time (minutes)", reading, Modifier.fillMaxWidth().padding(top = 10.dp), "0 to ${Paper.MAX_READING}, part of the total time", r !in 0..Paper.MAX_READING || r >= m, onReading)
    if (ok) {
        val pace = Paper.pace(m, t, r)
        Text("Pace: %.1f min for each mark. You write for %d min.".format(pace, m - r), color = extra.muted, modifier = Modifier.padding(top = 12.dp))
    }
    Spacer(Modifier.height(16.dp))
    BigButton("Start the clock", Modifier.fillMaxWidth(), enabled = ok, onClick = onStart)
    if (history.isNotEmpty()) {
        SectionTitle("Your last papers")
        Group {
            history.takeLast(5).reversed().forEachIndexed { i, a ->
                if (i > 0) GroupLine()
                LineRow(null, "${a.score} of ${a.outOf} · ${a.percent}%", "${a.date} · ${a.minutes} min")
            }
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, modifier: Modifier, hint: String, error: Boolean, onChange: (String) -> Unit) =
    OutlinedTextField(
        value, { onChange(it.filter(Char::isDigit).take(3)) }, modifier, singleLine = true, label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), isError = error,
        supportingText = { Text(hint) },
    )

@Composable
private fun Running(elapsed: Int, totalMin: Int, marks: Int, readingMin: Int, paused: Boolean, onPause: () -> Unit, onFinish: () -> Unit) {
    val totalSec = totalMin * 60
    val left = (totalSec - elapsed).coerceAtLeast(0)
    val over = elapsed >= totalSec
    val reading = elapsed < readingMin * 60
    val exp = Paper.expected(elapsed, totalMin, marks, readingMin)
    val steps = remember(totalMin, marks, readingMin) { Paper.checkpoints(totalMin, marks, readingMin) }
    val track = extra.stroke
    val main = if (over) tone.Rose else if (left > 300) MaterialTheme.colorScheme.primary else tone.Gold
    val pace = tone.Sky
    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(280.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val w = 20.dp.toPx()
                val box = Size(size.width - w, size.height - w)
                val at = Offset(w / 2, w / 2)
                drawArc(track, 0f, 360f, false, at, box, style = Stroke(w))
                if (totalSec > 0 && left > 0) drawArc(main, -90f, 360f * left / totalSec, false, at, box, style = Stroke(w, cap = StrokeCap.Round))
                // Thin inner ring: the share of the marks that you should have by now.
                val gap = w + 10.dp.toPx()
                val tw = 6.dp.toPx()
                val ibox = Size(size.width - 2 * gap, size.height - 2 * gap)
                val iat = Offset(gap, gap)
                drawArc(track, 0f, 360f, false, iat, ibox, style = Stroke(tw))
                if (marks > 0 && exp > 0) drawArc(pace, -90f, (360f * exp / marks).toFloat(), false, iat, ibox, style = Stroke(tw, cap = StrokeCap.Round))
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(Paper.clock(left), fontSize = 52.sp, style = MaterialTheme.typography.displaySmall)
                Text(if (paused) "Paused" else "left", color = extra.muted, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
    Spacer(Modifier.height(12.dp))
    val line = when {
        over -> "Time is up. Put the pen down."
        reading -> "Reading time"
        else -> "Be at mark ${exp.toInt()} of $marks by now"
    }
    Text(line, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, color = if (over) tone.Rose else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth())
    if (reading) Text("Read the paper. Do not write yet. ${Paper.clock(readingMin * 60 - elapsed)} to go.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    Spacer(Modifier.height(16.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
        steps.forEach { c ->
            val done = elapsed >= c.atSec
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (done) "✓ ${c.percent}%" else "${c.percent}%", style = MaterialTheme.typography.titleSmall, color = if (done) tone.Mint else MaterialTheme.colorScheme.onSurface)
                Text("after ${Time.hm(c.atSec.toLong())}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                Text("mark ${c.marks}", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
    Spacer(Modifier.height(24.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!over) GhostButton(if (paused) "Go on" else "Pause", Modifier.weight(1f), onClick = onPause)
        // A wrong tap must not end a two-hour paper: before the time is up, ask first.
        var ask by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
        BigButton("Finish", Modifier.weight(1f), onClick = { if (over) onFinish() else ask = true })
        if (ask) androidx.compose.material3.AlertDialog(
            onDismissRequest = { ask = false },
            title = { Text("Finish the paper now?") },
            text = { Text("You still have ${Paper.clock(left)}. The clock stops.") },
            confirmButton = { androidx.compose.material3.TextButton({ ask = false; onFinish() }) { Text("Finish") } },
            dismissButton = { androidx.compose.material3.TextButton({ ask = false }) { Text("Go on") } },
        )
    }
}

@Composable
private fun Result(id: String, score: Int, marks: Int, usedSec: Int, onDone: () -> Unit, onLog: () -> Unit) {
    val history = remember(id) { Paper.history(id) }
    val p = Paper.percent(score, marks)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
        Text("$p", style = MaterialTheme.typography.displayMedium, color = tone.Mint)
        Text("%", style = MaterialTheme.typography.titleLarge, color = extra.muted, modifier = Modifier.padding(start = 2.dp, bottom = 10.dp))
    }
    Text("$score of $marks marks in ${Paper.clock(usedSec)}", textAlign = TextAlign.Center, color = extra.muted, modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
    if (history.size > 1) {
        val prev = history[history.size - 2].percent
        Text(
            when { p > prev -> "Up from $prev% last time."; p < prev -> "Down from $prev% last time. Check the questions that cost you marks."; else -> "The same as last time." },
            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
    }
    SectionTitle("Your papers")
    Bars(history.takeLast(10).map { it.percent })
    Spacer(Modifier.height(20.dp))
    BigButton("Done", Modifier.fillMaxWidth(), onClick = onDone)
    Spacer(Modifier.height(10.dp))
    GhostButton("Log mistakes", onClick = onLog)
}

/** One bar for each attempt, oldest on the left. The last bar is the new one. */
@Composable
private fun Bars(values: List<Int>) {
    val measurer = rememberTextMeasurer()
    val track = extra.stroke
    val old = tone.Sky
    val new = tone.Mint
    val label = MaterialTheme.typography.labelSmall.copy(color = extra.muted)
    Canvas(Modifier.fillMaxWidth().height(160.dp)) {
        if (values.isEmpty()) return@Canvas
        val top = 18.dp.toPx()
        val h = size.height - top
        val slot = size.width / values.size
        val bw = (slot * 0.6f).coerceAtMost(40.dp.toPx())
        values.forEachIndexed { i, v ->
            val x = i * slot + (slot - bw) / 2
            drawRoundRect(track, Offset(x, top), Size(bw, h), CornerRadius(6.dp.toPx()))
            val bh = h * v.coerceIn(0, 100) / 100f
            drawRoundRect(if (i == values.lastIndex) new else old, Offset(x, top + h - bh), Size(bw, bh.coerceAtLeast(2.dp.toPx())), CornerRadius(6.dp.toPx()))
            val t = measurer.measure("$v%", label)
            drawText(t, topLeft = Offset(x + (bw - t.size.width) / 2, top - t.size.height - 2.dp.toPx()))
        }
    }
}
