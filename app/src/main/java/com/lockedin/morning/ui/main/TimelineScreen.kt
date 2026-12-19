package com.lockedin.morning.ui.main

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.widget.Toast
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Timeline
import com.lockedin.morning.learn.Timetable
import com.lockedin.morning.learn.Week
import com.lockedin.morning.ui.theme.BigButton
import com.lockedin.morning.ui.theme.Medal
import com.lockedin.morning.ui.theme.SelectChip
import com.lockedin.morning.ui.theme.extra
import com.lockedin.morning.ui.theme.tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private class CardLook(
    val name: String,
    val back: Pair<Int, Int>,
    val card: Int,
    val ink: Int,
    val soft: Int,
    val track: Int,
    val mint: Int,
    val gold: Int,
    val rose: Int,
    val sky: Int,
)

private val CARD_LOOKS = listOf(
    CardLook("Night", 0xFF1F2B47.toInt() to 0xFF0E1424.toInt(), 0x1EFFFFFF, 0xFFF4F6FA.toInt(), 0xFFA2AEC6.toInt(), 0x26FFFFFF, 0xFF3DDC97.toInt(), 0xFFFFC53D.toInt(), 0xFFFF6B8A.toInt(), 0xFF5CA8FF.toInt()),
    CardLook("Sunrise", 0xFFFF9A5A.toInt() to 0xFFD93F78.toInt(), 0x22FFFFFF, 0xFFFFFFFF.toInt(), 0xFFFFE5DB.toInt(), 0x38FFFFFF, 0xFFB8FFE0.toInt(), 0xFFFFF0A8.toInt(), 0xFFFFFFFF.toInt(), 0xFFDDF0FF.toInt()),
    CardLook("Paper", 0xFFF8F5EE.toInt() to 0xFFECE6D8.toInt(), 0xFFFFFFFF.toInt(), 0xFF1B2133.toInt(), 0xFF697286.toInt(), 0xFFE3DDD0.toInt(), 0xFF1F9167.toInt(), 0xFFD48806.toInt(), 0xFFC93B5B.toInt(), 0xFF285EB8.toInt()),
)

private const val IMG_W = 1080
private const val IMG_H = 1440

/** Build a shareable picture (or text) of your exam timeline and next 7 days of study for friends. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TimelineScreen(onBack: () -> Unit) = GrowPage("Share timeline", onBack) { pad ->
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val today = remember { Time.todayDate() }
    val exams = remember { Exams.coming() }
    val classes = remember { Timetable.all() }
    val sessions by remember(today) { App.db.study().since(Time.format(today.minusDays(6))) }.collectAsState(emptyList())
    val weekStudyMin = remember(sessions) { sessions.sumOf { it.sec } / 60 }

    var look by rememberSaveable { mutableIntStateOf(0) }
    var showName by rememberSaveable { mutableStateOf(false) }
    var showDetails by rememberSaveable { mutableStateOf(true) }
    var hiddenIds by rememberSaveable { mutableStateOf("") }
    val hidden = hiddenIds.split(',').filter { it.isNotEmpty() }.toSet()
    val picked = remember(exams, hidden) { exams.filter { it.id !in hidden } }

    val summary = remember(picked, classes, today, weekStudyMin, showName) {
        val s = App.settings
        val days = Week.days(today, classes, picked, s.planFrom, s.planTo, s.planMost, Time.minuteOfDay())
        Timeline.build(picked, days, today, weekStudyMin, if (showName) s.name else "")
    }
    val picture by produceState<Bitmap?>(null, summary, look, showDetails) {
        value = withContext(Dispatchers.Default) { drawTimeline(summary, CARD_LOOKS[look], showDetails) }
    }

    Column(
        Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (exams.isEmpty()) {
            Spacer(Modifier.height(48.dp))
            Medal("🗓️", tint = tone.Sky)
            Spacer(Modifier.height(14.dp))
            Text("No exams to share yet", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            Text("Add an exam in Study. Then you can share your timeline with friends.", color = extra.muted, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            return@Column
        }

        val p = picture
        if (p != null) {
            Image(
                p.asImageBitmap(),
                contentDescription = Timeline.plainText(summary, showDetails),
                Modifier.fillMaxWidth(0.88f).aspectRatio(IMG_W / IMG_H.toFloat()).clip(RoundedCornerShape(24.dp)),
            )
        } else {
            Spacer(Modifier.fillMaxWidth(0.88f).aspectRatio(IMG_W / IMG_H.toFloat()))
        }

        Spacer(Modifier.height(14.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CARD_LOOKS.forEachIndexed { i, l -> SelectChip(l.name, look == i) { look = i } }
            if (App.settings.name.isNotBlank()) SelectChip("My name", showName) { showName = !showName }
            SelectChip("Progress", showDetails) { showDetails = !showDetails }
        }

        if (exams.size > 1) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                exams.forEach { e ->
                    val on = e.id !in hidden
                    SelectChip(e.title, on) {
                        val next = if (on && picked.size > 1) hidden + e.id else hidden - e.id
                        hiddenIds = next.joinToString(",")
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        BigButton("Share the timeline", enabled = p != null && picked.isNotEmpty()) {
            if (p != null) scope.launch { shareTimeline(ctx, p) }
        }
        TextButton(onClick = {
            val txt = Timeline.plainText(summary, showDetails)
            val cm = ctx.getSystemService(ClipboardManager::class.java)
            cm?.setPrimaryClip(ClipData.newPlainText("Study timeline", txt))
            Toast.makeText(ctx, "Timeline copied as text", Toast.LENGTH_SHORT).show()
        }) { Text("Copy as text") }
        Text(
            "Your phone makes the picture. It leaves your phone only if you share it.",
            style = MaterialTheme.typography.bodySmall, color = extra.muted,
            modifier = Modifier.padding(top = 4.dp, bottom = 24.dp),
        )
    }
}

private suspend fun shareTimeline(ctx: Context, b: Bitmap) {
    try {
        val f = withContext(Dispatchers.IO) {
            File(File(ctx.cacheDir, "share").apply { mkdirs() }, "study-timeline.png").also { file ->
                file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        val i = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            .apply { clipData = ClipData.newRawUri("", uri) }
        val chooser = Intent.createChooser(i, "Share your study timeline")
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(ctx, MainActivity::class.java)))
        ctx.startActivity(chooser)
    } catch (x: Exception) {
        Toast.makeText(ctx, "Could not share: ${x.message}", Toast.LENGTH_SHORT).show()
    }
}

private fun drawTimeline(s: Timeline.Summary, look: CardLook, showDetails: Boolean): Bitmap {
    val bmp = Bitmap.createBitmap(IMG_W, IMG_H, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawPaint(Paint().apply {
        shader = LinearGradient(0f, 0f, IMG_W * 0.35f, IMG_H.toFloat(), look.back.first, look.back.second, Shader.TileMode.CLAMP)
    })

    fun ink(size: Float, color: Int = look.ink, bold: Boolean = false, align: Paint.Align = Paint.Align.LEFT) =
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            textAlign = align
            typeface = Typeface.create(if (bold) "sans-serif-black" else "sans-serif-medium", Typeface.NORMAL)
        }

    fun drawEllipsized(text: String, x: Float, y: Float, paint: TextPaint, maxW: Float) {
        c.drawText(TextUtils.ellipsize(text, paint, maxW, TextUtils.TruncateAt.END).toString(), x, y, paint)
    }

    val m = 72f
    val right = IMG_W - m

    // Top bar
    c.drawText(s.dateLabel, m, 96f, ink(30f, look.soft))
    c.drawText("Locked In", right, 96f, ink(30f, look.soft, align = Paint.Align.RIGHT))
    drawEllipsized(s.heading, m, 186f, ink(68f, bold = true), IMG_W - m * 2)

    val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.card }

    // Exams section card
    val examsTop = 248f
    val shownBars = s.bars.take(6)
    val rowH = if (shownBars.size <= 3) 108f else if (shownBars.size <= 5) 90f else 78f
    val examsCardH = 112f + shownBars.size * rowH + if (s.bars.size > 6) 44f else 18f
    c.drawRoundRect(RectF(m, examsTop, right, examsTop + examsCardH), 36f, 36f, cardPaint)

    c.drawText("EXAMS", m + 42f, examsTop + 62f, ink(24f, look.soft, bold = true))
    if (s.closeExamIds.isNotEmpty()) {
        c.drawText("Close together", right - 42f, examsTop + 62f, ink(24f, look.rose, align = Paint.Align.RIGHT))
    }

    val barLeft = m + 42f
    val barRight = right - 224f
    val barW = (barRight - barLeft).coerceAtLeast(100f)
    val todayX = barLeft + barW * s.todayAt

    // Vertical dashed Today line across all exam rows (drawn lightly behind labels and bars).
    val dash = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = look.sky
        alpha = 140
        strokeWidth = 3.5f
        pathEffect = DashPathEffect(floatArrayOf(10f, 10f), 0f)
    }
    val lineTop = examsTop + 104f
    c.drawText("Today", todayX.coerceIn(barLeft + 30f, barRight - 30f), examsTop + 92f, ink(21f, look.sky, align = Paint.Align.CENTER))
    c.drawLine(todayX, lineTop, todayX, examsTop + 114f + 26f, dash)
    shownBars.forEachIndexed { idx, _ ->
        val ty = examsTop + 114f + idx * rowH + 26f
        c.drawLine(todayX, ty, todayX, ty + 34f, dash)
    }

    shownBars.forEachIndexed { idx, b ->
        val y = examsTop + 114f + idx * rowH
        val isClose = b.id in s.closeExamIds
        val label = if (showDetails && b.total > 0) "${b.title} · ${b.done}/${b.total}" else b.title
        drawEllipsized(label, barLeft, y + 12f, ink(30f, bold = true), barW - 10f)

        val dayTxt = Exams.inDays(b.daysLeft)
        c.drawText(b.dayLabel, right - 42f, y + 12f, ink(25f, if (isClose) look.rose else look.soft, align = Paint.Align.RIGHT))
        c.drawText(dayTxt, right - 42f, y + 48f, ink(27f, if (b.daysLeft <= 3) look.rose else look.ink, bold = true, align = Paint.Align.RIGHT))

        val ty = y + 32f
        val th = 22f
        val x0 = barLeft + barW * b.startAt
        val x1 = (barLeft + barW * b.endAt).coerceAtLeast(x0 + th)
        c.drawRoundRect(RectF(x0, ty, x1, ty + th), th / 2f, th / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.track })
        if (showDetails && b.fraction > 0f) {
            val fillEnd = x0 + ((x1 - x0) * b.fraction).coerceAtLeast(th)
            c.drawRoundRect(RectF(x0, ty, fillEnd.coerceAtMost(x1), ty + th), th / 2f, th / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = look.mint })
        }
        c.drawCircle(x1, ty + th / 2f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (isClose) look.rose else look.gold })
    }
    if (s.bars.size > 6) {
        c.drawText("+${s.bars.size - 6} more exams", barLeft, examsTop + examsCardH - 22f, ink(24f, look.soft))
    }

    // Next 7 days strip
    val weekTop = examsTop + examsCardH + 38f
    val weekH = 310f
    c.drawRoundRect(RectF(m, weekTop, right, weekTop + weekH), 36f, 36f, cardPaint)
    c.drawText("NEXT 7 DAYS", m + 42f, weekTop + 62f, ink(24f, look.soft, bold = true))

    val days = s.week.ifEmpty { emptyList() }
    if (days.isNotEmpty()) {
        val most = days.maxOf { it.minutes }.coerceAtLeast(30)
        val innerL = m + 42f
        val innerW = right - 42f - innerL
        val col = innerW / days.size
        val barBottom = weekTop + weekH - 76f
        val maxH = 128f
        days.forEachIndexed { i, d ->
            val cx = innerL + col * i + col / 2f
            val bw = (col * 0.56f).coerceAtMost(64f)
            val bh = if (d.minutes <= 0) 10f else (d.minutes / most.toFloat() * maxH).coerceAtLeast(20f)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = if (d.minutes > 0) look.sky else look.track }
            c.drawRoundRect(RectF(cx - bw / 2f, barBottom - bh, cx + bw / 2f, barBottom), 14f, 14f, p)
            if (d.minutes > 0) {
                c.drawText(Timeline.shortDuration(d.minutes), cx, barBottom - bh - 14f, ink(22f, look.ink, align = Paint.Align.CENTER))
            }
            c.drawText(d.shortDay, cx, barBottom + 36f, ink(24f, if (i == 0) look.gold else look.soft, bold = i == 0, align = Paint.Align.CENTER))
            c.drawText("${d.dateNum}", cx, barBottom + 62f, ink(20f, look.soft, align = Paint.Align.CENTER))
        }
    }

    // Footer stats
    val statY = weekTop + weekH + 92f
    val stats = buildList {
        add("${s.bars.size}" to if (s.bars.size == 1) "exam coming" else "exams coming")
        if (showDetails && s.chaptersTotal > 0) add("${s.chaptersDone}/${s.chaptersTotal}" to "chapters done")
        if (showDetails && s.weekStudyMin > 0) add(Timeline.shortDuration(s.weekStudyMin) to "studied (7d)")
    }
    if (stats.isNotEmpty()) {
        val gap = (IMG_W - m * 2) / stats.size
        stats.forEachIndexed { i, (value, label) ->
            val x = m + i * gap
            c.drawText(value, x, statY, ink(56f, bold = true))
            c.drawText(label, x, statY + 38f, ink(26f, look.soft))
        }
    }

    c.drawText("Made on my phone with Locked In", m, IMG_H - 64f, ink(24f, look.soft))
    return bmp
}
