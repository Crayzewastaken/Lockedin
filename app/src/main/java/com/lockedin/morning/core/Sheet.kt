package com.lockedin.morning.core

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.lockedin.morning.App
import com.lockedin.morning.R
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.learn.Exams
import com.lockedin.morning.learn.Hard
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.format.DateTimeFormatter

/**
 * A revision sheet for an exam, as a PDF on A4: the chapters, then every card as a question and its answer.
 * Fold the page on the dashed line to test yourself on paper.
 */
object Sheet {
    private const val W = 595
    private const val H = 842
    private const val M = 44f
    private const val INK = 0xFF0F192B.toInt()
    private const val MUTED = 0xFF5B6577.toInt()
    private const val LINE = 0xFFD9DEE7.toInt()
    private const val SKY = 0xFF1F4E96.toInt()
    private const val GOLD = 0xFFE0A21B.toInt()

    data class Row(val q: String, val a: String, val hard: Boolean)
    data class Part(val title: String, val rows: List<Row>)

    fun answer(c: Card) = if (c.kind == CardKind.MCQ) c.optionList().getOrNull(c.answer) ?: c.back else c.back

    suspend fun parts(e: Exams.Exam): List<Part> = withContext(Dispatchers.IO) {
        if (e.notes.isEmpty()) return@withContext emptyList()
        val cards = App.db.cards().ofVideos(e.notes.toList())
        cards.groupBy { it.videoId }.map { (id, cs) ->
            Part(App.db.videos().get(id)?.title?.ifBlank { null } ?: e.title,
                cs.sortedByDescending { it.lapses }.map { Row(it.front.trim(), answer(it).trim(), Hard.isHard(it)) })
        }.filter { it.rows.isNotEmpty() }
    }

    /** Writes the PDF and returns a link that other apps can open. */
    suspend fun make(ctx: Context, e: Exams.Exam): Uri = withContext(Dispatchers.IO) {
        val parts = parts(e)
        val body = ResourcesCompat.getFont(ctx, R.font.albert_sans) ?: Typeface.DEFAULT
        val display = ResourcesCompat.getFont(ctx, R.font.alumni_sans) ?: Typeface.DEFAULT_BOLD
        val doc = PdfDocument()
        var n = 0
        var page: PdfDocument.Page? = null
        var c: Canvas? = null
        var y = 0f
        fun text(size: Float, color: Int, face: Typeface, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size; this.color = color
            typeface = if (!bold) face else if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(face, 700, false) else Typeface.create(face, Typeface.BOLD)
        }
        val qPaint = text(10.5f, INK, body, bold = true)
        val aPaint = text(10.5f, INK, body)
        val small = text(8.5f, MUTED, body)
        val line = Paint().apply { color = LINE; strokeWidth = 0.7f }
        val fold = Paint().apply { color = MUTED; strokeWidth = 0.6f; style = Paint.Style.STROKE; pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f) }
        val colGap = 18f
        val qW = ((W - 2 * M - colGap) * 0.48f).toInt()
        val aX = M + qW + colGap
        val aW = (W - M - aX).toInt()
        val foldX = M + qW + colGap / 2

        fun layout(s: String, p: TextPaint, w: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build()
        fun finish() { page?.let { pg -> c?.drawText("${e.title} revision sheet. Page $n.", M, H - 24f, small); doc.finishPage(pg) } }
        fun newPage() {
            finish()
            n++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, n).create())
            c = page!!.canvas
            y = M
        }
        fun room(h: Float) { if (y + h > H - 48f) newPage() }

        newPage()
        val cv = c!!
        // Header: the exam name in the display face, and the day.
        val today = Time.todayDate()
        cv.drawText(e.title, M, y + 40f, text(44f, INK, display, bold = true))
        y += 56f
        val left = e.daysLeft(today)
        val day = e.day.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))
        cv.drawText(if (left >= 0) "Exam on $day. ${Exams.inDays(left).replaceFirstChar { it.uppercase() }}." else "Exam was on $day.", M, y, text(11f, MUTED, body))
        y += 22f
        // Chapters as boxes you can tick with a pen, done ones already filled.
        if (e.chapters.isNotEmpty()) {
            val box = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = 1f }
            var x = M
            val chP = text(10f, INK, body)
            for (ch in e.chapters) {
                val w = 16f + chP.measureText(ch.name) + 16f
                if (x + w > W - M) { x = M; y += 18f }
                box.style = if (ch.done.isNotEmpty()) Paint.Style.FILL else Paint.Style.STROKE
                box.color = if (ch.done.isNotEmpty()) SKY else MUTED
                cv.drawRoundRect(RectF(x, y - 8f, x + 9f, y + 1f), 2f, 2f, box)
                cv.drawText(ch.name, x + 14f, y, chP)
                x += w
            }
            y += 22f
        }
        val count = parts.sumOf { it.rows.size }
        val hard = parts.sumOf { p -> p.rows.count { it.hard } }
        val intro = if (count == 0) "No cards yet. Make cards from a book page on the exam page, then make this sheet again."
            else "$count cards. Fold the page on the dashed line, read the question and say the answer. " +
                (if (hard > 0) "A gold mark shows the $hard ${if (hard == 1) "card" else "cards"} that you forget most." else "").trim()
        val il = layout(intro, text(10f, MUTED, body), (W - 2 * M).toInt())
        cv.save(); cv.translate(M, y); il.draw(cv); cv.restore()
        y += il.height + 16f

        for (part in parts) {
            room(40f)
            c!!.drawText(part.title, M, y + 14f, text(17f, SKY, display, bold = true))
            y += 24f
            for (r in part.rows) {
                val ql = layout(r.q, qPaint, qW)
                val al = layout(r.a, aPaint, aW)
                val h = maxOf(ql.height, al.height) + 14f
                room(h)
                val cc = c!!
                if (r.hard) cc.drawCircle(M - 10f, y + 7f, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD })
                cc.drawLine(foldX, y - 7f, foldX, y + h - 7f, fold)
                cc.save(); cc.translate(M, y); ql.draw(cc); cc.restore()
                cc.save(); cc.translate(aX, y); al.draw(cc); cc.restore()
                y += h
                cc.drawLine(M, y - 7f, W - M, y - 7f, line)
            }
            y += 10f
        }
        finish()
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "revision-${e.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "exam" }}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    }

    fun share(ctx: Context, uri: Uri, title: String) {
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "$title revision sheet").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Print or share the sheet").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Not back into this app: its share target makes lessons from a PDF.
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(ctx, com.lockedin.morning.ui.main.MainActivity::class.java)))
        ctx.startActivity(chooser)
    }
}
