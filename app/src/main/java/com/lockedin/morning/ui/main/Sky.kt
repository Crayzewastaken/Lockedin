package com.lockedin.morning.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

/** The sky at a minute of the day: the colour at the top and at the horizon. White text is easy to read on the top half. */
object Sky {
    private class Key(val at: Int, top: Long, low: Long) { val top = Color(top); val low = Color(low) }
    private val KEYS = listOf(
        Key(0, 0xFF0B1530, 0xFF1C2C55), Key(270, 0xFF0F1C3F, 0xFF34477A), Key(345, 0xFF27437C, 0xFFD98E7B), Key(400, 0xFF36669F, 0xFFFFC58C),
        Key(480, 0xFF2F6BAF, 0xFFA9D2EE), Key(720, 0xFF2766B4, 0xFF8FC6EC), Key(960, 0xFF2E66A9, 0xFFC4D6DA), Key(1065, 0xFF38579A, 0xFFFFBF80),
        Key(1140, 0xFF2E3C75, 0xFFEE8468), Key(1215, 0xFF1A2753, 0xFF6A5580), Key(1290, 0xFF0F1A3A, 0xFF27365F), Key(1440, 0xFF0B1530, 0xFF1C2C55),
    )
    fun at(min: Int): Pair<Color, Color> {
        val m = min.coerceIn(0, 1439)
        val i = KEYS.indexOfLast { it.at <= m }
        val a = KEYS[i]; val b = KEYS[i + 1]
        val t = (m - a.at) / (b.at - a.at).toFloat()
        return lerp(a.top, b.top, t) to lerp(a.low, b.low, t)
    }
    /** 0 = day, 1 = full night. */
    fun night(min: Int): Float = when {
        min < 270 || min >= 1290 -> 1f
        min < 390 -> 1f - (min - 270) / 120f
        min >= 1140 -> (min - 1140) / 150f
        else -> 0f
    }
    /** Where a minute is on the arc, 0 to 1. The arc goes from 5 in the morning to midnight. */
    fun turn(min: Int): Float = ((min - FROM) / (1440f - FROM)).coerceIn(0f, 1f)
    private const val FROM = 300
    internal val STARS = Random(7).let { r -> List(46) { Triple(r.nextFloat(), r.nextFloat() * 0.75f, 0.35f + r.nextFloat() * 0.65f) } }
}

/** A part of the day on the arc. [solid] = it is fixed, for example a class. Not solid = planned. */
data class Span(val start: Int, val end: Int, val color: Color, val solid: Boolean)

private fun DrawScope.stars(amount: Float) {
    if (amount > 0f) Sky.STARS.forEach { (x, y, a) -> drawCircle(Color.White.copy(alpha = a * amount * 0.8f), (if (a > 0.85f) 1.6f else 1f).dp.toPx(), Offset(x * size.width, y * size.height)) }
}

private fun moon(c: Offset, r: Float) = Path().apply {
    val whole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, r)) }
    val cut = Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset(c.x + r * 0.48f, c.y - r * 0.28f), r * 0.86f)) }
    op(whole, cut, androidx.compose.ui.graphics.PathOperation.Difference)
}

/** The sky now, the sun on its way over the day, the [spans] of today on that way, and hills that go over into the page. */
@Composable
fun SkyScene(min: Int, spans: List<Span>, modifier: Modifier, content: @Composable BoxScope.() -> Unit) {
    val page = MaterialTheme.colorScheme.background
    val turn = remember { Animatable(0f) }
    // Once when the page opens, the sun comes up to where it is now.
    LaunchedEffect(min) { turn.animateTo(Sky.turn(min), tween(1100, easing = FastOutSlowInEasing)) }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) {
            val (top, low) = Sky.at(min)
            val night = Sky.night(min)
            val ground = size.height - 34.dp.toPx()
            drawRect(Brush.verticalGradient(0f to top, 0.45f to lerp(top, low, 0.35f), 1f to low, endY = ground))
            stars(night)

            val left = 30.dp.toPx(); val wide = size.width - 2 * left
            val high = 104.dp.toPx(); val base = ground + 2.dp.toPx()
            fun on(t: Float) = Offset(left + wide * t, base - high * sin(PI * t).toFloat())
            fun way(a: Float, b: Float) = Path().apply {
                val n = maxOf(2, ((b - a) * 60).toInt())
                for (i in 0..n) on(a + (b - a) * i / n).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
            }
            drawPath(way(0f, 1f), Color.White.copy(alpha = 0.28f), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
            spans.forEach { s ->
                val p = way(Sky.turn(s.start), Sky.turn(s.end))
                if (s.solid) drawPath(p, s.color, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
                else { drawPath(p, s.color, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round)); drawPath(p, lerp(top, low, 0.4f), style = Stroke(3.dp.toPx(), cap = StrokeCap.Round)) }
            }
            val c = on(turn.value)
            val r = 13.dp.toPx()
            if (night < 0.5f) {
                val warm = lerp(Color(0xFFFFE9B8), Color(0xFFFFB56B), maxOf(0f, 1f - min.coerceIn(300, 540).minus(300) / 240f, (min - 960) / 180f).coerceIn(0f, 1f))
                drawCircle(Brush.radialGradient(listOf(warm.copy(alpha = 0.6f), warm.copy(alpha = 0f)), c, r * 4.2f), r * 4.2f, c)
                drawCircle(warm, r, c)
            } else {
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.22f), Color.Transparent), c, r * 3f), r * 3f, c)
                drawPath(moon(c, r), Color(0xFFF3F0E2))
            }

            val w = size.width; val h = size.height
            val far = Path().apply {
                moveTo(0f, ground - 4.dp.toPx()); cubicTo(w * 0.18f, ground - 34.dp.toPx(), w * 0.34f, ground - 10.dp.toPx(), w * 0.5f, ground - 8.dp.toPx())
                cubicTo(w * 0.68f, ground - 6.dp.toPx(), w * 0.8f, ground - 40.dp.toPx(), w, ground - 16.dp.toPx()); lineTo(w, h); lineTo(0f, h); close()
            }
            drawPath(far, lerp(lerp(low, top, 0.55f), page, 0.35f))
            val near = Path().apply {
                moveTo(0f, ground + 16.dp.toPx()); cubicTo(w * 0.22f, ground + 22.dp.toPx(), w * 0.4f, ground - 12.dp.toPx(), w * 0.64f, ground + 6.dp.toPx())
                cubicTo(w * 0.8f, ground + 18.dp.toPx(), w * 0.9f, ground + 6.dp.toPx(), w, ground + 2.dp.toPx()); lineTo(w, h + 1f); lineTo(0f, h + 1f); close()
            }
            drawPath(near, page)
        }
        content()
    }
}

/** Behind the lock screens: the sky of this hour, dark enough to read on. */
@Composable
fun LockSky(min: Int) {
    val page = MaterialTheme.colorScheme.background
    Canvas(Modifier.fillMaxSize()) {
        val (top, low) = Sky.at(min)
        drawRect(Brush.verticalGradient(0f to lerp(top, page, 0.45f), 0.3f to lerp(lerp(top, low, 0.3f), page, 0.62f), 0.62f to page))
        stars(0.25f + 0.5f * Sky.night(min))
        // Text can be anywhere: below the first third there are no stars.
        drawRect(Brush.verticalGradient(0.18f to Color.Transparent, 0.4f to page.copy(alpha = 0.85f), 0.6f to page))
    }
}
