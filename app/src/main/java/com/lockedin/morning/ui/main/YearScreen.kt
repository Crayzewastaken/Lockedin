package com.lockedin.morning.ui.main

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Year
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class Look(val name: String, val back: Pair<Int, Int>, val ink: Int, val soft: Int, /** From January to December. */ val ray: List<Int>)

private val LOOKS = listOf(
    Look("Night", 0xFF12131C.toInt() to 0xFF0A0B10.toInt(), 0xFFF4F3FA.toInt(), 0xFF8D90A6.toInt(), listOf(0xFF4CC3FF, 0xFF7C5CFF, 0xFFFF5A8A, 0xFFFF8A3D, 0xFFFFC53D, 0xFF3DDC97, 0xFF4CC3FF).map { it.toInt() }),
    Look("Sunrise", 0xFFFF9D5C.toInt() to 0xFFE0447C.toInt(), 0xFFFFFFFF.toInt(), 0xFFFFE3DA.toInt(), listOf(0xFFFFFFFF.toInt(), 0xFFFFF0C2.toInt(), 0xFFFFFFFF.toInt())),
    Look("Paper", 0xFFF6F3EC.toInt() to 0xFFEDE8DC.toInt(), 0xFF23243A.toInt(), 0xFF77768A.toInt(), listOf(0xFF2B4BDB, 0xFF8A3FD1, 0xFFD9423E, 0xFFE07B1A, 0xFF1E8F6A, 0xFF2B4BDB).map { it.toInt() }),
)

/** Your year as a picture: each ray is a day, and a long ray is a busy day. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YearScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val now = Time.todayDate()
    var year by rememberSaveable { mutableIntStateOf(Year.season(now) ?: now.year) }
    var look by rememberSaveable { mutableIntStateOf(0) }
    var name by rememberSaveable { mutableStateOf(false) }
    val years by produceState(emptyList<Int>()) { value = Year.years() }
    val sum by produceState<Year.Sum?>(null, year) { value = Year.load(year) }
    val picture by produceState<Bitmap?>(null, sum, look, name) { value = sum?.let { withContext(Dispatchers.Default) { draw(it, LOOKS[look], if (name) App.settings.name.trim() else "") } } }
    LaunchedEffect(year) { if (year == Year.season(now)) App.settings.yearSeen = year }
    GrowPage("Your year", onBack) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val p = picture
            if (p != null) Image(p.asImageBitmap(), sum?.let { s -> "Your ${s.year}: " + s.facts.joinToString { "${it.value} ${it.label}" } },
                Modifier.fillMaxWidth(0.86f).aspectRatio(W / H.toFloat()).clip(RoundedCornerShape(24.dp)))
            else Spacer(Modifier.fillMaxWidth(0.86f).aspectRatio(W / H.toFloat()))
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LOOKS.forEachIndexed { i, l -> SelectChip(l.name, look == i) { look = i } }
                if (App.settings.name.isNotBlank()) SelectChip("My name", name) { name = !name }
                if (years.size > 1) years.forEach { y -> SelectChip("$y", year == y) { year = y } }
            }
            Spacer(Modifier.height(14.dp))
            BigButton("Share the picture", enabled = p != null && (sum?.active ?: 0) > 0) { if (p != null) scope.launch { share(ctx, p, year) } }
            Text("Each ray is one day. A long ray is a day on which you learned a lot. Your phone makes the picture. It leaves your phone only if you share it.",
                style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 10.dp, bottom = 24.dp))
        }
    }
}

private suspend fun share(ctx: Context, b: Bitmap, year: Int) {
    try {
        val f = withContext(Dispatchers.IO) { File(File(ctx.cacheDir, "share").apply { mkdirs() }, "my-$year.png").also { f -> f.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } } }
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val i = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = android.content.ClipData.newRawUri("", uri)
        ctx.startActivity(Intent.createChooser(i, "Share your year"))
    } catch (_: Exception) {}
}

private const val W = 1080
private const val H = 1620

private fun draw(s: Year.Sum, look: Look, name: String): Bitmap {
    val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    val c = Canvas(b)
    c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, W * 0.3f, H.toFloat(), look.back.first, look.back.second, Shader.TileMode.CLAMP) })
    fun ink(size: Float, color: Int = look.ink, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size; this.color = color; textAlign = align; typeface = Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL) }
    fun text(t: String, x: Float, y: Float, p: TextPaint, max: Float = W - 160f) = c.drawText(TextUtils.ellipsize(t, p, max, TextUtils.TruncateAt.END).toString(), x, y, p)

    // The year as a sun: a ray for each day, clockwise from 1 January at the top.
    val cx = W / 2f; val cy = 560f; val inner = 218f; val outer = 452f
    val ray = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.ROUND; strokeWidth = 4.6f }
    s.days.forEachIndexed { i, v ->
        val turn = i / s.days.size.toDouble()
        val a = turn * 2 * PI - PI / 2
        val len = if (v <= 0f) 7f else 24f + (outer - inner - 24f) * v
        ray.color = if (v <= 0f) (look.soft and 0xFFFFFF) or (0x55 shl 24) else blend(look.ray, turn.toFloat())
        c.drawLine(cx + inner * cos(a).toFloat(), cy + inner * sin(a).toFloat(), cx + (inner + len) * cos(a).toFloat(), cy + (inner + len) * sin(a).toFloat(), ray)
    }
    // The months, inside the ring.
    val small = ink(21f, look.soft, align = Paint.Align.CENTER)
    for (m in 1..12) {
        val a = (LocalDate.of(s.year, m, 15).dayOfYear / s.days.size.toDouble()) * 2 * PI - PI / 2
        c.drawText(java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.NARROW_STANDALONE, java.util.Locale.getDefault()), cx + (inner - 30) * cos(a).toFloat(), cy + (inner - 30) * sin(a).toFloat() + 8, small)
    }
    text("${s.year}", cx, cy + 30, ink(118f, bold = true, align = Paint.Align.CENTER))
    text("${s.active} ${if (s.active == 1) "day" else "days"}", cx, cy + 78, ink(32f, look.soft, align = Paint.Align.CENTER), 320f)

    // The numbers, in two columns.
    val left = 84f; val mid = W / 2f + 24f; val wide = W / 2f - 108f
    s.facts.forEachIndexed { i, f ->
        val x = if (i % 2 == 0) left else mid
        val y = 1150f + (i / 2) * 148f
        text(f.value, x, y, ink(70f, bold = true), wide)
        text(f.label, x, y + 40, ink(28f, look.soft), wide)
    }
    val more = listOfNotNull(
        s.streak.takeIf { it > 1 }?.let { "$it days in a row" },
        s.subject?.let { (n, m) -> "Most studied: ${n.dropWhile { !it.isLetterOrDigit() }} (${if (m < 120) "$m min" else "${m / 60} h"})" },
        s.month?.let { "Best month: $it" })
    val line = ink(32f)
    var y = 1150f + ((s.facts.size + 1) / 2) * 148f - 10f
    // Two short facts share a line, if they fit.
    val rows = mutableListOf<String>()
    for (m in more) { val l = rows.lastOrNull(); if (l != null && line.measureText("$l   ·   $m") < W - 168) rows[rows.lastIndex] = "$l   ·   $m" else rows.add(m) }
    rows.take(2).forEach { text(it, left, y, line); y += 46 }
    c.drawText("Locked In", W - 84f, 92f, ink(28f, look.soft, align = Paint.Align.RIGHT))
    text(if (name.isEmpty()) "My year" else "$name’s year", left, 92f, ink(28f, look.ink), 600f)
    return b
}

/** The colour at [t] (0..1) on a line of colours. */
private fun blend(l: List<Int>, t: Float): Int {
    val p = t.coerceIn(0f, 0.9999f) * (l.size - 1)
    return androidx.core.graphics.ColorUtils.blendARGB(l[p.toInt()], l[p.toInt() + 1], p - p.toInt())
}

/** On the Today page in December and January, and always on the You page. */
@Composable
fun YearCard(onOpen: () -> Unit) {
    val y = Year.season(Time.todayDate()) ?: Time.todayDate().year
    com.lockedin.morning.ui.theme.AppCard(Modifier.fillMaxWidth(), onClick = onOpen) {
        Text("☀️  Your $y in one picture", style = MaterialTheme.typography.titleMedium)
        Text("Every day that you learned, as a ray of light. You can share it.", style = MaterialTheme.typography.bodySmall, color = extra.muted, modifier = Modifier.padding(top = 2.dp))
    }
}
