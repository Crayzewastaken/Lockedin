package com.lockedin.morning.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * The road to an exam: from the day that you added it to a flag on the exam day.
 * Filled dots = chapters done (on the day you did them), rings = chapters still open, the gold part = days only for review.
 */
@Composable
fun ExamRoad(e: Exams.Exam, today: LocalDate, modifier: Modifier = Modifier) {
    val start = minOf(Time.parse(e.created) ?: today, today, e.day.minusDays(1))
    val span = ChronoUnit.DAYS.between(start, e.day).coerceAtLeast(1).toFloat()
    fun at(d: LocalDate) = (ChronoUnit.DAYS.between(start, d) / span).coerceIn(0f, 1f)
    val grow = remember { Animatable(0f) }
    LaunchedEffect(e.id) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val measure = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelMedium
    val line = extra.stroke; val muted = extra.muted; val walk = MaterialTheme.colorScheme.primary
    val gold = tone.Gold; val mint = tone.Mint; val flag = tone.Rose; val page = MaterialTheme.colorScheme.background
    val done = e.chapters.filter { it.done.isNotEmpty() }.mapNotNull { Time.parse(it.done) }
    val open = e.open.size
    val now = at(today)
    val review = at(e.reviewFrom)
    Canvas(modifier.fillMaxWidth().height(118.dp).semantics {
        contentDescription = "From ${nice(start)} to the exam on ${nice(e.day)}. ${done.size} of ${e.chapters.size} chapters done."
    }) {
        val left = 10.dp.toPx(); val right = size.width - 26.dp.toPx(); val w = right - left
        val y = size.height * 0.52f
        fun x(t: Float) = left + w * t
        drawLine(line, Offset(x(0f), y), Offset(x(1f), y), 5.dp.toPx(), StrokeCap.Round)
        // The review days: this part of the road is gold.
        if (review < 1f) {
            drawLine(gold.copy(alpha = 0.55f), Offset(x(review), y), Offset(x(1f), y), 5.dp.toPx(), StrokeCap.Round)
            val r = measure.measure("review", label.copy(color = gold))
            drawText(r, topLeft = Offset((x(1f) - 8.dp.toPx() - r.size.width).coerceAtLeast(0f), y - 30.dp.toPx()))
        }
        drawLine(walk, Offset(x(0f), y), Offset(x(now * grow.value), y), 5.dp.toPx(), StrokeCap.Round)
        // Chapters done, on the day that you did them. Two on one day go one above the other.
        done.groupBy { it }.forEach { (d, l) -> l.indices.forEach { k -> drawCircle(mint, 5.dp.toPx(), Offset(x(at(d)), y - k * 12.dp.toPx())) } }
        // Chapters still open, spread over the days that are left for learning.
        val to = if (review > now) review else 1f
        repeat(open.coerceAtMost(24)) { i ->
            val t = now + (to - now) * (i + 1) / (open.coerceAtMost(24) + 1)
            drawCircle(page, 5.dp.toPx(), Offset(x(t), y)); drawCircle(muted, 5.dp.toPx(), Offset(x(t), y), style = Stroke(2.dp.toPx()))
        }
        // You are here.
        if (!e.past(today)) {
            val c = Offset(x(now * grow.value), y)
            drawCircle(walk.copy(alpha = 0.25f), 13.dp.toPx(), c); drawCircle(walk, 7.dp.toPx(), c)
            val t = measure.measure("today", label.copy(color = walk))
            drawText(t, topLeft = Offset((c.x - t.size.width / 2).coerceIn(0f, size.width - t.size.width), y + 18.dp.toPx()))
        }
        // The flag on the exam day.
        val fx = x(1f); val top = y - 40.dp.toPx()
        drawLine(muted, Offset(fx, y + 6.dp.toPx()), Offset(fx, top), 2.dp.toPx(), StrokeCap.Round)
        drawPath(Path().apply { moveTo(fx, top); lineTo(fx + 20.dp.toPx(), top + 7.dp.toPx()); lineTo(fx, top + 14.dp.toPx()); close() }, flag)
        val d = measure.measure(e.day.format(java.time.format.DateTimeFormatter.ofPattern("d MMM")), label.copy(color = muted))
        drawText(d, topLeft = Offset((fx - d.size.width / 2).coerceAtMost(size.width - d.size.width), y + 18.dp.toPx()))
        val s = measure.measure(start.format(java.time.format.DateTimeFormatter.ofPattern("d MMM")), label.copy(color = muted))
        if (now > 0.2f) drawText(s, topLeft = Offset(0f, y + 18.dp.toPx()))
    }
}
