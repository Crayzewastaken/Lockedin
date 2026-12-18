package com.lockedin.morning.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Hours
import com.lockedin.morning.ui.theme.Dot
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import com.lockedin.morning.ui.theme.watch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** A 24-hour clock: midday at the top, as the sun goes. A ray for each hour: long = much work, bright = good work. */
@Composable
fun HoursScreen(onBack: () -> Unit) = GrowPage("Best hours", onBack) { pad ->
    val hours by produceState<List<Hours.Hour>?>(null) { value = Hours.load(); Hours.refresh() }
    val l = hours ?: return@GrowPage
    val best = Hours.best(l)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(Unit) { grow.animateTo(1f, tween(900)) }
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
        val work = l.map { it.min + it.reviews / 6f }
        val most = work.max().coerceAtLeast(1f)
        val scores = l.mapNotNull { it.score }
        val lo = scores.minOrNull() ?: 0f; val hi = scores.maxOrNull() ?: 1f
        val good = tone.Gold; val weak = tone.Sky; val none = extra.muted.copy(alpha = 0.45f); val line = extra.stroke
        val ink = extra.muted; val type = MaterialTheme.typography.labelLarge; val measure = rememberTextMeasurer()
        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val inner = size.minDimension * 0.2f; val outer = size.minDimension * 0.41f
                fun at(h: Float, r: Float): Offset { val a = h / 24f * 2 * PI + PI / 2; return Offset(center.x + r * cos(a).toFloat(), center.y + r * sin(a).toFloat()) }
                drawCircle(line, inner - 8.dp.toPx(), style = Stroke(1.dp.toPx()))
                l.forEachIndexed { i, h ->
                    val c = h.score?.let { if (hi - lo < 0.05f) good else lerp(weak, good, (it - lo) / (hi - lo)) } ?: none
                    val long = if (work[i] <= 0f) 0f else 0.08f + 0.92f * work[i] / most
                    val w = size.minDimension * 0.034f
                    if (long == 0f) drawCircle(none, 2.dp.toPx(), at(i + 0.5f, inner + 4.dp.toPx()))
                    else drawLine(c, at(i + 0.5f, inner + w / 2), at(i + 0.5f, inner + w / 2 + (outer - inner - w) * long * grow.value), w, StrokeCap.Round)
                }
                for (h in listOf(0, 6, 12, 18)) {
                    val t = measure.measure(Time.hhmm(h * 60), type)
                    val p = at(h.toFloat(), size.minDimension * 0.46f)
                    drawText(t, ink, Offset((p.x - t.size.width / 2f).coerceIn(0f, size.width - t.size.width), (p.y - t.size.height / 2f).coerceIn(0f, size.height - t.size.height)))
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (best != null) Time.hhmm(best * 60) else "?", style = MaterialTheme.typography.headlineLarge)
                Text("best hour", style = MaterialTheme.typography.bodySmall, color = extra.muted)
            }
        }
        Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Dot(good); Text("good", style = MaterialTheme.typography.bodySmall, color = extra.muted); Spacer(Modifier.width(8.dp))
            Dot(weak); Text("less good", style = MaterialTheme.typography.bodySmall, color = extra.muted); Spacer(Modifier.width(8.dp))
            Dot(none); Text("too little to say", style = MaterialTheme.typography.bodySmall, color = extra.muted)
        }
        val say = Hours.say(l) { Time.hhmm(it) }
        Text(say ?: if (scores.size < 3) "Study and review at different hours. With three hours to compare, you see your best one." else "All your hours are about the same. Choose the time that you like.", style = MaterialTheme.typography.titleMedium)
        Text("A long ray is an hour in which you work a lot. The colour shows how many cards you get right, and how often voices stop your silent study. It looks at the last ${Hours.DAYS} days.",
            style = MaterialTheme.typography.bodyMedium, color = extra.muted, modifier = Modifier.padding(top = 8.dp))
        Spacer(Modifier.height(16.dp))
        SwitchRow("Plan hard work at your best hour", watch { App.settings.planPeak }, "Exams and homework go there, if the hour is free in your timetable.") { App.settings.planPeak = it }
        Spacer(Modifier.height(24.dp))
    }
}
