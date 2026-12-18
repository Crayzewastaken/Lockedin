package com.lockedin.morning.ui.main

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.App
import com.lockedin.morning.core.Haptics
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Calm
import com.lockedin.morning.learn.Grow
import com.lockedin.morning.learn.Progress
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.GhostButton
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.isActive
import androidx.compose.runtime.withFrameMillis
import androidx.compose.foundation.layout.width

private val WORDS = mapOf(
    Calm.Phase.In to "Breathe in", Calm.Phase.Hold to "Hold",
    Calm.Phase.Out to "Breathe out", Calm.Phase.HoldOut to "Hold",
)
private val LEVELS = listOf("Calm", "Fine", "A bit tense", "Stressed", "Very stressed")

/** Breathing with a circle, and a daily check-in on how you feel about your exams. */
@Composable
fun CalmScreen(onBack: () -> Unit) = GrowPage("Calm", onBack) { pad ->
    val ctx = LocalContext.current
    val view = LocalView.current
    var pattern by remember { mutableStateOf(Calm.PATTERNS[0]) }
    var minutes by remember { mutableStateOf(3) }
    var running by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var stress by remember { mutableStateOf(App.settings.stress) }
    val level = Calm.parse(stress)[Time.today()]
    val high = level != null && level >= 4
    // If you did not check in today, the check-in comes first (the Today banner leads here).
    val askFirst = remember { level == null }

    // The screen stays on while you breathe.
    DisposableEffect(running) { view.keepScreenOn = running; onDispose { view.keepScreenOn = false } }
    LaunchedEffect(running) {
        if (!running) { elapsed = 0; return@LaunchedEffect }
        val total = Calm.sessionMs(pattern, minutes)
        var last = Calm.Phase.HoldOut
        val t0 = withFrameMillis { it }
        while (isActive) {
            val e = withFrameMillis { it } - t0
            if (e >= total) break
            elapsed = e
            val ph = Calm.phaseAt(pattern, e).phase
            if (ph != last) { last = ph; Haptics.tick(ctx) }
        }
        elapsed = 0
        running = false; done = true
        val first = App.settings.calmDay != Time.today()
        if (first) Grow.calmDone() else Progress.log("calm", "Breathing session")
        Haptics.tick(ctx)
    }

    val tick = Calm.phaseAt(pattern, elapsed)
    val size = if (running) Calm.sizeAt(tick) else 0.5f

    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        if (askFirst && !running) {
            CheckIn(level, stress) { l -> Calm.save(l); stress = App.settings.stress }
            SectionTitle("Breathe")
        }
        if (!running) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Calm.PATTERNS.forEach { p -> SelectChip(p.name, p == pattern) { pattern = p; done = false } }
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Calm.LENGTHS.forEach { m -> SelectChip("$m min", m == minutes) { minutes = m; done = false } }
            }
        }
        Box(Modifier.fillMaxWidth().heightIn(max = 340.dp).aspectRatio(1f).padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            BreathCircle(size, running)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (running) WORDS.getValue(tick.phase) else if (done) "Well done" else "Ready?", style = MaterialTheme.typography.headlineSmall)
                if (running) Text("${tick.left}", style = MaterialTheme.typography.displaySmall, color = extra.muted)
            }
        }
        Text(
            if (running) "If you feel dizzy, stop and breathe normally."
            else if (done) "Well done. Your body is calmer now."
            else pattern.about,
            style = MaterialTheme.typography.bodyMedium, color = extra.muted, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(16.dp))
        if (running) GhostButton("Stop") { running = false }
        else BigButton(if (done) "Again" else "Start", color = if (high) tone.Sky else MaterialTheme.colorScheme.primary) { done = false; running = true }

        if (!running && !askFirst) {
            SectionTitle("Check in")
            CheckIn(level, stress) { l -> Calm.save(l); stress = App.settings.stress }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun BreathCircle(size: Float, running: Boolean) {
    val sky = tone.Sky; val mint = tone.Mint
    Canvas(Modifier.fillMaxSize().semantics { contentDescription = if (running) "Breathing circle" else "Breathing circle, at rest" }) {
        val c = Offset(this.size.width / 2, this.size.height / 2)
        val max = this.size.minDimension / 2
        val r = max * size
        // Soft rings spread out from the circle.
        for (i in 3 downTo 1) {
            drawCircle(sky.copy(alpha = 0.06f + 0.02f * (4 - i)), (r + i * 0.07f * max).coerceAtMost(max), c)
        }
        drawCircle(Brush.radialGradient(listOf(mint.copy(alpha = 0.55f), sky.copy(alpha = 0.40f), sky.copy(alpha = 0.22f)), c, r), r, c)
        drawCircle(sky.copy(alpha = 0.7f), r, c, style = Stroke(2.dp.toPx()))
        drawCircle(mint.copy(alpha = 0.35f), r * 0.82f, c, style = Stroke(1.dp.toPx()))
    }
}

@Composable
private fun CheckIn(level: Int?, json: String, onPick: (Int) -> Unit) {
    AppCard(Modifier.fillMaxWidth()) {
        Column {
            Text("How do you feel about your exams today?", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (l in 1..5) Face(l, l == level) { onPick(l) }
            }
            if (level != null) {
                if (level >= 4) Text(
                    "That is a lot. You are not alone. Try a breathing session now, then take a short walk.",
                    Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium, color = extra.muted,
                )
                Spacer(Modifier.height(12.dp))
                StressChart(Calm.last(json, Time.todayDate()))
                Text("Last 14 days. This stays on your phone.", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
    }
}

@Composable
private fun faceColors(): List<Color> = listOf(tone.Mint, tone.Sky, tone.Gold, tone.Rose, tone.Rose)

@Composable
private fun Face(l: Int, selected: Boolean, onClick: () -> Unit) {
    val col = faceColors()[l - 1]
    val ink = MaterialTheme.colorScheme.onSurface
    Column(Modifier.width(58.dp).clip(MaterialTheme.shapes.medium).clickable(onClick = onClick).padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(44.dp).semantics { contentDescription = LEVELS[l - 1] + if (selected) ", chosen" else "" }) {
            val c = center; val r = this.size.minDimension / 2 - 2.dp.toPx()
            drawCircle(col.copy(alpha = if (selected) 0.45f else 0.18f), r, c)
            drawCircle(col, r, c, style = Stroke(if (selected) 3.dp.toPx() else 1.5.dp.toPx()))
            val eye = r * 0.12f
            drawCircle(ink, eye, Offset(c.x - r * 0.35f, c.y - r * 0.2f))
            drawCircle(ink, eye, Offset(c.x + r * 0.35f, c.y - r * 0.2f))
            // Mouth: from a smile (1) to a frown (5).
            val bend = (3 - l) * r * 0.22f
            val y = c.y + r * 0.35f
            val p = Path().apply { moveTo(c.x - r * 0.4f, y); quadraticTo(c.x, y + bend * 1.6f, c.x + r * 0.4f, y) }
            drawPath(p, ink, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }
        Text(LEVELS[l - 1], fontSize = 10.sp, lineHeight = 12.sp, textAlign = TextAlign.Center, color = if (selected) ink else extra.muted, maxLines = 2)
    }
}

@Composable
private fun StressChart(values: List<Int?>) {
    val measure = rememberTextMeasurer()
    val muted = extra.muted; val grid = extra.stroke
    val line = tone.Sky
    val faces = faceColors()
    val label = TextStyle(fontSize = 11.sp, color = muted)
    val desc = values.mapIndexedNotNull { i, v -> v?.let { "${values.size - 1 - i} days ago: $it" } }.joinToString(". ").ifEmpty { "No check-ins yet" }
    Canvas(Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Stress check-ins, 1 calm to 5 very stressed. $desc" }) {
        val left = 18.dp.toPx(); val right = size.width - 6.dp.toPx(); val top = 8.dp.toPx(); val bottom = size.height - 8.dp.toPx()
        fun y(v: Int) = bottom - (bottom - top) * (v - 1) / 4f
        fun x(i: Int) = left + (right - left) * i / (values.size - 1).coerceAtLeast(1)
        for (v in 1..5) {
            drawLine(grid, Offset(left, y(v)), Offset(right, y(v)), 1.dp.toPx())
            if (v == 1 || v == 3 || v == 5) {
                val t = measure.measure("$v", label)
                drawText(t, topLeft = Offset(0f, y(v) - t.size.height / 2))
            }
        }
        // The line joins days that follow each other.
        for (i in 1 until values.size) {
            val a = values[i - 1]; val b = values[i]
            if (a != null && b != null) drawLine(line, Offset(x(i - 1), y(a)), Offset(x(i), y(b)), 2.dp.toPx(), cap = StrokeCap.Round)
        }
        values.forEachIndexed { i, v ->
            if (v != null) {
                drawCircle(faces[v - 1], 5.dp.toPx(), Offset(x(i), y(v)))
                drawCircle(Color.Black.copy(alpha = 0.2f), 5.dp.toPx(), Offset(x(i), y(v)), style = Stroke(1.dp.toPx()))
            }
        }
    }
}
