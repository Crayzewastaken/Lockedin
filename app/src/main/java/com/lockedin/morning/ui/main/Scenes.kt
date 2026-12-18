package com.lockedin.morning.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lockedin.morning.ui.theme.Brand
import com.lockedin.morning.ui.theme.extra
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private fun DrawScope.glow(c: Offset, r: Float, color: Color, strength: Float = 0.55f) {
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = strength), color.copy(alpha = 0f)), c, r * 4f), r * 4f, c)
    drawCircle(color, r, c)
}

/**
 * A timer for the lock screens: the sun goes from one side of the hill to the other while the time runs. [done] = 0 to 1.
 * When the timer stands still, the sun loses its light.
 */
@Composable
fun SunTimer(done: Float, color: Color, modifier: Modifier = Modifier, still: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    val at by animateFloatAsState(done.coerceIn(0f, 1f), tween(600), label = "sun")
    val light by animateFloatAsState(if (still) 0f else 1f, tween(500), label = "light")
    val track = extra.stroke
    Box(modifier.widthIn(max = 420.dp).fillMaxWidth().height(250.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val base = size.height - 46.dp.toPx(); val rx = size.width / 2 - 26.dp.toPx(); val ry = base - 26.dp.toPx()
            fun on(t: Float) = Offset(size.width / 2 - rx * cos(PI * t).toFloat(), base - ry * sin(PI * t).toFloat())
            fun way(to: Float) = Path().apply { val n = maxOf(2, (to * 90).toInt()); for (i in 0..n) on(to * i / n).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            drawPath(way(1f), track, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round))
            if (at > 0.004f) drawPath(way(at), color, style = Stroke(6.dp.toPx(), cap = StrokeCap.Round))
            val w = size.width
            val hill = Path().apply { moveTo(0f, base + 2.dp.toPx()); cubicTo(w * 0.25f, base + 14.dp.toPx(), w * 0.42f, base - 10.dp.toPx(), w * 0.66f, base + 4.dp.toPx()); cubicTo(w * 0.82f, base + 12.dp.toPx(), w * 0.92f, base + 2.dp.toPx(), w, base) }
            drawPath(hill, track, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
            val c = on(at)
            if (light > 0f) glow(c, 13.dp.toPx(), lerp(track, color, light), 0.45f * light) else { drawCircle(track, 13.dp.toPx(), c); drawCircle(color, 13.dp.toPx(), c, style = Stroke(2.dp.toPx())) }
        }
        Column(Modifier.align(Alignment.BottomCenter).height(190.dp), horizontalAlignment = Alignment.CenterHorizontally, content = content)
    }
}

/** Your level as a mountain: the way goes up to the next level, and the light on it is you. [fraction] = how far you are in this level. */
@Composable
fun Climb(fraction: Float, min: Int, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val page = MaterialTheme.colorScheme.background
    val go = remember { Animatable(0f) }
    LaunchedEffect(fraction) { go.animateTo(fraction.coerceIn(0.02f, 1f), tween(1300, easing = FastOutSlowInEasing)) }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            val w = size.width; val h = size.height
            val (top, low) = Sky.at(min)
            val night = Sky.night(min)
            drawRect(Brush.verticalGradient(listOf(top, lerp(top, low, 0.35f), low)))
            if (night > 0f) Sky.STARS.forEach { (x, y, a) -> drawCircle(Color.White.copy(alpha = a * night * 0.7f), 1.dp.toPx(), Offset(x * w, y * h)) }
            val ground = h - 22.dp.toPx()
            val peak = Offset(w * 0.74f, h * 0.30f)
            val back = Path().apply { moveTo(0f, h * 0.74f); lineTo(w * 0.16f, h * 0.58f); lineTo(w * 0.27f, h * 0.68f); lineTo(w * 0.44f, h * 0.5f); lineTo(w * 0.62f, h * 0.7f); lineTo(w, h * 0.56f); lineTo(w, h); lineTo(0f, h); close() }
            drawPath(back, lerp(lerp(low, top, 0.5f), page, 0.22f))
            val rock = lerp(lerp(top, page, 0.55f), Color.Black, 0.06f)
            val front = Path().apply { moveTo(w * 0.14f, h); lineTo(w * 0.42f, h * 0.68f); lineTo(w * 0.5f, h * 0.71f); lineTo(peak.x, peak.y); lineTo(w * 0.87f, h * 0.55f); lineTo(w * 0.93f, h * 0.53f); lineTo(w * 1.08f, h * 0.8f); lineTo(w * 1.08f, h); close() }
            drawPath(front, rock, style = Stroke(6.dp.toPx(), join = StrokeJoin.Round)); drawPath(front, rock)
            // The snow on the top.
            val snow = Path().apply { moveTo(peak.x, peak.y); lineTo(w * 0.793f, h * 0.402f); lineTo(w * 0.765f, h * 0.43f); lineTo(w * 0.745f, h * 0.395f); lineTo(w * 0.715f, h * 0.44f); lineTo(w * 0.69f, h * 0.418f); close() }
            drawPath(snow, Color.White.copy(alpha = 0.85f - 0.4f * night))
            val way = Path().apply {
                moveTo(w * 0.2f, ground + 4.dp.toPx())
                cubicTo(w * 0.46f, h * 0.9f, w * 0.86f, h * 0.9f, w * 0.8f, h * 0.76f)
                cubicTo(w * 0.75f, h * 0.67f, w * 0.52f, h * 0.76f, w * 0.585f, h * 0.645f)
                cubicTo(w * 0.63f, h * 0.575f, w * 0.83f, h * 0.62f, w * 0.79f, h * 0.515f)
                cubicTo(w * 0.77f, h * 0.465f, w * 0.71f, h * 0.45f, peak.x, peak.y + 8.dp.toPx())
            }
            drawPath(way, Color.White.copy(alpha = 0.38f), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, pathEffect = PathEffect.dashPathEffect(floatArrayOf(1f, 7.dp.toPx()))))
            val m = PathMeasure().apply { setPath(way, false) }
            val been = Path().also { m.getSegment(0f, m.length * go.value, it, true) }
            drawPath(been, Brand.Gold, style = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            // The flag of the next level.
            drawLine(Color.White, peak, Offset(peak.x, peak.y - 22.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
            drawPath(Path().apply { moveTo(peak.x, peak.y - 22.dp.toPx()); lineTo(peak.x + 16.dp.toPx(), peak.y - 17.dp.toPx()); lineTo(peak.x, peak.y - 11.dp.toPx()); close() }, Brand.Gold)
            glow(m.getPosition(m.length * go.value), 6.dp.toPx(), Color(0xFFFFE9B8), 0.7f)
            val near = Path().apply {
                moveTo(0f, ground); cubicTo(w * 0.25f, ground - 16.dp.toPx(), w * 0.45f, ground + 16.dp.toPx(), w * 0.7f, ground + 4.dp.toPx())
                cubicTo(w * 0.85f, ground - 2.dp.toPx(), w * 0.95f, ground + 4.dp.toPx(), w, ground + 8.dp.toPx()); lineTo(w, h + 1f); lineTo(0f, h + 1f); close()
            }
            drawPath(near, page)
        }
        content()
    }
}

/** The way between the units of a learning path. [xs] = where each stop is, from -1 (left) to 1 (right). Each stop is [step] high. */
@Composable
fun Trail(xs: List<Float>, reached: Int, step: Dp, swing: Dp, modifier: Modifier) {
    val rest = extra.stroke; val gold = MaterialTheme.colorScheme.primary
    Canvas(modifier) {
        fun stop(i: Int) = Offset(size.width / 2 + xs[i] * swing.toPx(), (i + 0.5f) * step.toPx())
        fun way(to: Int) = Path().apply {
            stop(0).let { moveTo(it.x, it.y) }
            for (i in 1..to) { val a = stop(i - 1); val b = stop(i); val half = (b.y - a.y) / 2; cubicTo(a.x, a.y + half, b.x, b.y - half, b.x, b.y) }
        }
        if (xs.size < 2) return@Canvas
        drawPath(way(xs.lastIndex), rest, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
        if (reached > 0) drawPath(way(reached.coerceAtMost(xs.lastIndex)), gold, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** A night town where the light is still on in some windows: the people who learn with you. [lit] = how many have light. */
@Composable
fun Town(modifier: Modifier, lit: Int = 4) {
    val page = Brand.Ink
    Canvas(modifier) {
        val w = size.width; val h = size.height; val u = 1.dp.toPx()
        val (top, low) = Sky.at(1225)
        drawRect(Brush.verticalGradient(listOf(top, low)))
        Sky.STARS.forEach { (x, y, a) -> drawCircle(Color.White.copy(alpha = a * 0.7f), u, Offset(x * w, y * h * 0.8f)) }
        glow(Offset(w * 0.84f, h * 0.24f), 9 * u, Color(0xFFF3F0E2), 0.2f)
        val far = lerp(lerp(low, top, 0.6f), page, 0.3f)
        drawPath(Path().apply { moveTo(0f, h * 0.7f); cubicTo(w * 0.2f, h * 0.5f, w * 0.36f, h * 0.66f, w * 0.55f, h * 0.6f); cubicTo(w * 0.74f, h * 0.52f, w * 0.86f, h * 0.66f, w, h * 0.56f); lineTo(w, h); lineTo(0f, h); close() }, far)
        val wall = lerp(far, page, 0.6f)
        val r = Random(3)
        val homes = listOf(0.1f, 0.25f, 0.385f, 0.56f, 0.7f, 0.87f)
        homes.forEachIndexed { i, x ->
            val bw = (38 + r.nextInt(14)) * u; val bh = (34 + r.nextInt(22)) * u
            val b = h - 20 * u - (sin(x * PI) * 9).toFloat() * u
            val l = x * w - bw / 2
            drawRect(wall, Offset(l, b - bh), Size(bw, bh + 30 * u))
            drawPath(Path().apply { moveTo(l - 5 * u, b - bh); lineTo(x * w, b - bh - 18 * u); lineTo(l + bw + 5 * u, b - bh); close() }, wall)
            val on = i in listOf(1, 3, 0, 4, 2, 5).take(lit)
            val win = Size(11 * u, 13 * u); val p = Offset(x * w - win.width / 2, b - bh + 9 * u)
            if (on) drawCircle(Brush.radialGradient(listOf(Brand.Gold.copy(alpha = 0.4f), Color.Transparent), Offset(x * w, p.y + win.height / 2), 30 * u), 30 * u, Offset(x * w, p.y + win.height / 2))
            drawRoundRect(if (on) Brand.Gold else lerp(wall, Color.White, 0.1f), p, win, CornerRadius(2 * u))
        }
        drawPath(Path().apply { moveTo(0f, h - 12 * u); cubicTo(w * 0.3f, h - 30 * u, w * 0.6f, h - 8 * u, w, h - 18 * u); lineTo(w, h + 1); lineTo(0f, h + 1); close() }, page)
    }
}
