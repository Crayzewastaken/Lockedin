package com.lockedin.morning.ui.main

import androidx.compose.ui.text.drawText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.lockedin.morning.ui.theme.tone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Report
import com.lockedin.morning.ui.theme.AppCard
import com.lockedin.morning.ui.theme.SectionTitle
import com.lockedin.morning.ui.theme.extra
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportScreen(onBack: () -> Unit) {
    val week by produceState<Report.Week?>(null) { value = Report.build() }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Weekly report", style = MaterialTheme.typography.headlineMedium) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
                actions = {
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    week?.let { w ->
                        IconButton(onClick = {
                            ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND)
                                .setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, Report.shareText(w)), null))
                        }) { Icon(Icons.Rounded.Share, "Share") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { pad ->
        val w = week
        if (w == null) {
            Box(Modifier.fillMaxSize().padding(pad), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Headline(w) }
            item {
                // Two tiles a row, the same height.
                val tiles = listOf(
                    Triple("Learning", Time.hm(w.now.learnSec.toLong()), Report.change(w.now.learnSec, w.before.learnSec) to true),
                    Triple("Distracting apps", Time.hm(w.now.distractSec.toLong()), Report.change(w.now.distractSec, w.before.distractSec) to false),
                    Triple("Lessons", "${w.now.lessons}", Report.change(w.now.lessons, w.before.lessons) to true),
                    Triple("Reviews", "${w.now.reviews}", Report.change(w.now.reviews, w.before.reviews) to true),
                    Triple("Focus", Time.hm(w.now.focusMin * 60L), Report.change(w.now.focusMin, w.before.focusMin) to true),
                    Triple("Back-outs", "${w.now.backOuts}", Report.change(w.now.backOuts, w.before.backOuts) to true),
                ) + com.lockedin.morning.core.Pickups.let { p ->
                    val now = p.total(7); val before = p.total(7, 7)
                    listOf(Triple("Pickups / day", "${now / 7}", Report.change(now, before) to false))
                }
                AppCard(Modifier.fillMaxWidth(), padding = PaddingValues(vertical = 6.dp)) {
                    tiles.chunked(2).forEachIndexed { i, row ->
                        if (i > 0) Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).height(1.dp).background(extra.stroke.copy(alpha = 0.6f)))
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            row.forEach { (label, value, ch) -> StatTile(label, value, ch.first, ch.second, Modifier.weight(1f).fillMaxHeight()) }
                            if (row.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
            item {
                SectionTitle("Day by day", Modifier.padding(top = 8.dp, start = 4.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    PairBars(w.days)
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Legend(tone.Mint, "Learning"); Spacer(Modifier.width(16.dp)); Legend(tone.Rose, "Distracting apps")
                    }
                }
            }
            if (w.apps.isNotEmpty()) item {
                SectionTitle("Where the time went", Modifier.padding(top = 8.dp, start = 4.dp))
                AppCard(Modifier.fillMaxWidth()) {
                    val max = w.apps.maxOf { it.sec }.coerceAtLeast(1)
                    w.apps.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(a.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${Time.hm(a.sec.toLong())}, ${a.opens} opens", style = MaterialTheme.typography.bodySmall, color = extra.muted)
                        }
                        Box(Modifier.padding(top = 4.dp, bottom = 4.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(extra.stroke)) {
                            Box(Modifier.fillMaxWidth(a.sec.toFloat() / max).height(6.dp).clip(CircleShape).background(tone.Rose))
                        }
                    }
                }
            }
            if (w.reasons.isNotEmpty()) item { Reasons(w.reasons) }
            if (w.triggers.hasEnough) item { TriggerClock(w.triggers) }
            item { Notes(w) }
        }
    }
}

@Composable
private fun Headline(w: Report.Week) {
    val c = Report.change(w.now.distractSec, w.before.distractSec)
    val (title, color) = when {
        c == null -> "Your first week" to MaterialTheme.colorScheme.primary
        c <= -5 -> "${-c}% less screen time" to tone.Mint
        c >= 5 -> "$c% more screen time" to tone.Rose
        else -> "Steady week" to MaterialTheme.colorScheme.primary
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Text("Last 7 days", style = MaterialTheme.typography.titleSmall, color = extra.muted)
        Text(title, style = MaterialTheme.typography.headlineLarge, color = color)
        Text(Report.headline(w), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        Suns(w.days, Modifier.padding(top = 18.dp, bottom = 4.dp))
        Text("${w.now.activeDays} of 7 days with a lesson or 10+ reviews, ${w.now.xp} XP. Long rays: much learning.", style = MaterialTheme.typography.bodySmall,
            color = extra.muted, modifier = Modifier.padding(top = 6.dp))
    }
}

/** [higherIsBetter] picks the colour of the change: green when it moved the good way. */
@Composable
private fun StatTile(label: String, value: String, change: Int?, higherIsBetter: Boolean, modifier: Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = extra.muted, maxLines = 2)
        Spacer(Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        if (change != null) {
            val good = if (higherIsBetter) change >= 0 else change <= 0
            Text("${if (change >= 0) "up" else "down"} ${kotlin.math.abs(change)}% on last week", style = MaterialTheme.typography.labelSmall,
                color = if (change == 0) extra.muted else if (good) tone.Mint else tone.Rose)
        } else Text("No data last week", style = MaterialTheme.typography.labelSmall, color = extra.muted)
    }
}

/** Learning (green) and distracting time (red) side by side for each day. */
@Composable
private fun PairBars(days: List<Report.Day>) {
    val max = days.maxOf { maxOf(it.learnSec, it.distractSec) }.coerceAtLeast(60)
    Row(Modifier.fillMaxWidth().height(130.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        days.forEach { d ->
            Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.weight(1f).fillMaxHeight((d.learnSec.toFloat() / max).coerceAtLeast(0.02f)).clip(RoundedCornerShape(4.dp)).background(tone.Mint))
                Box(Modifier.weight(1f).fillMaxHeight((d.distractSec.toFloat() / max).coerceAtLeast(0.02f)).clip(RoundedCornerShape(4.dp)).background(tone.Rose))
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { d ->
            Text(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), Modifier.weight(1f),
                style = MaterialTheme.typography.labelSmall, color = extra.muted, textAlign = TextAlign.Center, maxLines = 1)
        }
    }
}

@Composable
private fun Legend(c: Color, text: String) {
    Box(Modifier.size(10.dp).clip(CircleShape).background(c))
    Text(text, style = MaterialTheme.typography.labelMedium, color = extra.muted, modifier = Modifier.padding(start = 6.dp))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Reasons(reasons: List<Pair<String, Int>>) {
    SectionTitle("Why you opened them", Modifier.padding(top = 8.dp, start = 4.dp))
    AppCard(Modifier.fillMaxWidth()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            reasons.forEach { (r, n) ->
                Text("$r, $n", style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(extra.cardHigh).padding(horizontal = 12.dp, vertical = 8.dp))
            }
        }
        val bored = reasons.firstOrNull { it.first == "Just bored" }?.second ?: 0
        val total = reasons.sumOf { it.second }
        if (total > 0 && bored * 3 >= total) {
            Text("Boredom was a top reason. Next time, try 5 review cards from the gate instead.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

/** 24-hour radial clock showing when you hit the mindful gate most often. */
@Composable
private fun TriggerClock(s: com.lockedin.morning.learn.Triggers.Summary) {
    val peak = s.peakHour ?: return
    val max = (s.hours.maxOrNull() ?: 1).coerceAtLeast(1)
    val rose = tone.Rose
    val muted = extra.muted
    val stroke = extra.stroke
    val ink = MaterialTheme.colorScheme.onSurface
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val axisStyle = androidx.compose.ui.text.TextStyle(fontSize = 11.sp, color = muted)
    val centerStyle = MaterialTheme.typography.titleLarge.copy(color = rose)
    val subStyle = MaterialTheme.typography.labelSmall.copy(color = muted)

    SectionTitle("When urges hit", Modifier.padding(top = 8.dp, start = 4.dp))
    AppCard(Modifier.fillMaxWidth()) {
        Text(com.lockedin.morning.learn.Triggers.headline(s), style = MaterialTheme.typography.titleMedium)
        Text(com.lockedin.morning.learn.Triggers.tip(peak), style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.padding(top = 2.dp))
        androidx.compose.foundation.Canvas(
            Modifier.fillMaxWidth().height(210.dp).padding(top = 12.dp).semantics {
                contentDescription = "${com.lockedin.morning.learn.Triggers.headline(s)}. ${s.total} gate opens across the last 7 days."
            },
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            val inner = 46.dp.toPx()
            val outer = 78.dp.toPx()
            drawCircle(stroke.copy(alpha = 0.45f), inner - 2.dp.toPx(), androidx.compose.ui.geometry.Offset(cx, cy), style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            for (h in 0 until 24) {
                val angle = (h / 24.0) * 2.0 * kotlin.math.PI - kotlin.math.PI / 2.0
                val n = s.hours[h]
                val len = if (n == 0) 5.dp.toPx() else 8.dp.toPx() + (outer - inner - 8.dp.toPx()) * (n.toFloat() / max)
                val x0 = cx + inner * kotlin.math.cos(angle).toFloat()
                val y0 = cy + inner * kotlin.math.sin(angle).toFloat()
                val x1 = cx + (inner + len) * kotlin.math.cos(angle).toFloat()
                val y1 = cy + (inner + len) * kotlin.math.sin(angle).toFloat()
                val c = when {
                    h == peak -> rose
                    n > 0 -> rose.copy(alpha = 0.35f + 0.55f * (n.toFloat() / max))
                    else -> stroke
                }
                drawLine(c, androidx.compose.ui.geometry.Offset(x0, y0), androidx.compose.ui.geometry.Offset(x1, y1), if (h == peak) 6.dp.toPx() else 4.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
            }
            val labelR = outer + 16.dp.toPx()
            listOf(0 to "12am", 6 to "6am", 12 to "12pm", 18 to "6pm").forEach { (h, text) ->
                val a = (h / 24.0) * 2.0 * kotlin.math.PI - kotlin.math.PI / 2.0
                val m = measurer.measure(text, axisStyle)
                val lx = cx + labelR * kotlin.math.cos(a).toFloat() - m.size.width / 2f
                val ly = cy + labelR * kotlin.math.sin(a).toFloat() - m.size.height / 2f
                drawText(m, topLeft = androidx.compose.ui.geometry.Offset(lx, ly))
            }
            val pm = measurer.measure(Time.hhmm(peak * 60), centerStyle)
            drawText(pm, topLeft = androidx.compose.ui.geometry.Offset(cx - pm.size.width / 2f, cy - pm.size.height / 2f - 6.dp.toPx()))
            val sm = measurer.measure("peak", subStyle)
            drawText(sm, topLeft = androidx.compose.ui.geometry.Offset(cx - sm.size.width / 2f, cy + pm.size.height / 2f - 8.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("Morning" to s.morning, "Afternoon" to s.afternoon, "Evening" to s.evening, "Night" to s.night).forEach { (lbl, count) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("$count", style = MaterialTheme.typography.titleSmall, color = if (count > 0) ink else muted)
                    Text(lbl, style = MaterialTheme.typography.labelSmall, color = muted)
                }
            }
        }
    }
}

/** Short, plain highlights. */
@Composable
private fun Notes(w: Report.Week) {
    val lines = buildList {
        w.best?.let { add("Best day: ${it.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} with ${it.xp} XP.") }
        if (w.now.gateOpens > 0) add("You backed out ${w.now.backOuts} of ${w.now.gateOpens} times the gate opened.")
        val most = w.days.maxByOrNull { it.distractSec }
        if (most != null && most.distractSec >= 600) add("Most screen time: ${most.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} (${Time.hm(most.distractSec.toLong())}).")
        if (w.now.activeDays == 7) add("A lesson or reviews on all 7 days. Great week.")
    }
    if (lines.isEmpty()) return
    SectionTitle("Highlights", Modifier.padding(top = 8.dp, start = 4.dp))
    AppCard(Modifier.fillMaxWidth()) {
        lines.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 3.dp)) }
    }
}


/** A sun for each day. The rays are long on a day with much learning. A day with none is a small, dark sun. */
@Composable
private fun Suns(days: List<Report.Day>, modifier: Modifier = Modifier) {
    val most = days.maxOf { it.learnSec }.coerceAtLeast(600)
    val sun = tone.Gold; val off = extra.stroke
    val measure = androidx.compose.ui.text.rememberTextMeasurer()
    val label = MaterialTheme.typography.labelSmall.copy(color = extra.muted)
    val grow = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) { grow.animateTo(1f, androidx.compose.animation.core.tween(900)) }
    androidx.compose.foundation.Canvas(modifier.fillMaxWidth().height(92.dp).semantics {
        contentDescription = days.joinToString(", ") { "${it.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())} ${Time.hm(it.learnSec.toLong())}" }
    }) {
        val step = size.width / days.size; val cy = 36.dp.toPx()
        days.forEachIndexed { i, d ->
            val c = androidx.compose.ui.geometry.Offset(step * i + step / 2, cy)
            val f = d.learnSec.toFloat() / most
            if (d.learnSec < 60) drawCircle(off, 6.dp.toPx(), c)
            else {
                val r = 7.dp.toPx()
                // The longest ray ends just before the next sun.
                val room = (step / 2 - r - 6.dp.toPx()).coerceAtLeast(4.dp.toPx())
                val ray = (3.dp.toPx() + (room - 3.dp.toPx()) * f) * grow.value
                repeat(12) { k ->
                    val a = k * Math.PI / 6
                    val dx = kotlin.math.cos(a).toFloat(); val dy = kotlin.math.sin(a).toFloat()
                    drawLine(sun.copy(alpha = 0.8f), androidx.compose.ui.geometry.Offset(c.x + dx * (r + 3.dp.toPx()), c.y + dy * (r + 3.dp.toPx())),
                        androidx.compose.ui.geometry.Offset(c.x + dx * (r + 3.dp.toPx() + ray), c.y + dy * (r + 3.dp.toPx() + ray)), 2.dp.toPx(), androidx.compose.ui.graphics.StrokeCap.Round)
                }
                drawCircle(sun, r, c)
            }
            val t = measure.measure(d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()), label)
            drawText(t, topLeft = androidx.compose.ui.geometry.Offset(c.x - t.size.width / 2, size.height - t.size.height))
        }
    }
}
