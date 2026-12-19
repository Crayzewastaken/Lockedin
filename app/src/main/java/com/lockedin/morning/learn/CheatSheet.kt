package com.lockedin.morning.learn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.format.DateTimeFormatter

/**
 * Per-exam cheat sheet: pin formulas, dates, definitions and reminders in one place.
 * Export it as a clean A4 PDF to glance at before entering the exam room.
 * Stored as JSON in Settings: [{"id": examId, "n": [{"t": title, "b": body, "k": kind, "p": pinned}]}].
 */
object CheatSheet {
    const val MAX_EXAMS = 30
    const val MAX_ITEMS = 40
    const val MAX_TITLE = 60
    const val MAX_BODY = 300

    val KINDS = listOf("Formula", "Key fact", "Date", "Reminder")

    data class Note(
        val title: String,
        val body: String,
        val kind: String = KINDS[0],
        val pinned: Boolean = false,
    )

    // ---- Pure helpers ----

    /** Sorts pinned notes first, preserving order inside each group. */
    fun ordered(notes: List<Note>): List<Note> =
        notes.filter { it.pinned } + notes.filterNot { it.pinned }

    /** Filters by [kind] (empty/All keeps everything), pinned first. */
    fun filter(notes: List<Note>, kind: String): List<Note> =
        ordered(if (kind.isEmpty() || kind == "All") notes else notes.filter { it.kind == kind })

    private fun readAll(json: String): List<Pair<String, List<Note>>> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val arr = o.optJSONArray("n") ?: JSONArray()
            val notes = (0 until arr.length()).mapNotNull { k ->
                val x = arr.optJSONObject(k) ?: return@mapNotNull null
                val t = x.optString("t", "").trim().take(MAX_TITLE)
                val b = x.optString("b", "").trim().take(MAX_BODY)
                val kind = x.optString("k", KINDS[0]).let { if (it in KINDS) it else KINDS[0] }
                if (t.isEmpty() && b.isEmpty()) null else Note(t, b, kind, x.optBoolean("p", false))
            }.take(MAX_ITEMS)
            id to notes
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())

    private fun writeAll(list: List<Pair<String, List<Note>>>): String = JSONArray().also { a ->
        list.forEach { (id, notes) ->
            val arr = JSONArray().also { items ->
                notes.forEach {
                    items.put(JSONObject().put("t", it.title).put("b", it.body).put("k", it.kind).put("p", it.pinned))
                }
            }
            a.put(JSONObject().put("id", id).put("n", arr))
        }
    }.toString()

    fun notesOf(json: String, examId: String): List<Note> =
        readAll(json).firstOrNull { it.first == examId }?.second ?: emptyList()

    private fun put(json: String, examId: String, notes: List<Note>): String {
        val all = readAll(json)
        val clean = notes.take(MAX_ITEMS)
        val next = if (all.any { it.first == examId }) all.map { if (it.first == examId) examId to clean else it }
        else all + (examId to clean)
        return writeAll(next.takeLast(MAX_EXAMS))
    }

    fun add(json: String, examId: String, title: String, body: String, kind: String, pinned: Boolean = false): String {
        val t = title.trim().take(MAX_TITLE)
        val b = body.trim().take(MAX_BODY)
        if (t.isEmpty() && b.isEmpty()) return json
        val list = notesOf(json, examId)
        if (list.size >= MAX_ITEMS) return json
        val safeKind = if (kind in KINDS) kind else KINDS[0]
        return put(json, examId, list + Note(t, b, safeKind, pinned))
    }

    fun togglePin(json: String, examId: String, index: Int): String {
        val list = notesOf(json, examId)
        if (index !in list.indices) return json
        return put(json, examId, list.mapIndexed { i, n -> if (i == index) n.copy(pinned = !n.pinned) else n })
    }

    fun remove(json: String, examId: String, index: Int): String {
        val list = notesOf(json, examId)
        if (index !in list.indices) return json
        return put(json, examId, list.filterIndexed { i, _ -> i != index })
    }

    // ---- With Settings ----

    private val s get() = App.settings
    fun notes(examId: String): List<Note> = notesOf(s.cheatSheets, examId)
    fun add(examId: String, title: String, body: String, kind: String) {
        s.cheatSheets = add(s.cheatSheets, examId, title, body, kind)
    }
    fun togglePin(examId: String, index: Int) {
        s.cheatSheets = togglePin(s.cheatSheets, examId, index)
    }
    fun remove(examId: String, index: Int) {
        s.cheatSheets = remove(s.cheatSheets, examId, index)
    }

    // ---- PDF export ----

    private const val W = 595
    private const val H = 842
    private const val M = 40f
    private const val GAP = 16f

    fun makePdf(ctx: Context, e: Exams.Exam, notes: List<Note>): Uri {
        val bodyFont = ResourcesCompat.getFont(ctx, R.font.albert_sans) ?: Typeface.DEFAULT
        val displayFont = ResourcesCompat.getFont(ctx, R.font.alumni_sans) ?: Typeface.DEFAULT_BOLD
        val ink = 0xFF0F192B.toInt()
        val muted = 0xFF5B6577.toInt()
        val cardBg = 0xFFF4F6FA.toInt()
        val accent = 0xFF1F4E96.toInt()
        val gold = 0xFFE0A21B.toInt()

        fun paint(size: Float, color: Int, face: Typeface, bold: Boolean = false) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = if (!bold) face else if (android.os.Build.VERSION.SDK_INT >= 28) Typeface.create(face, 700, false) else Typeface.create(face, Typeface.BOLD)
        }

        val doc = PdfDocument()
        var pageNum = 0
        var page: PdfDocument.Page? = null
        var cv: Canvas? = null
        val colW = (W - 2 * M - GAP) / 2f
        val colY = FloatArray(2)

        fun finishPage() {
            page?.let { p ->
                cv?.drawText("${e.title} cheat sheet · Page $pageNum", M, H - 22f, paint(8.5f, muted, bodyFont))
                doc.finishPage(p)
            }
        }

        fun newPage() {
            finishPage()
            pageNum++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNum).create())
            cv = page!!.canvas
            if (pageNum == 1) {
                cv!!.drawText("${e.title} — Cheat sheet", M, M + 32f, paint(34f, ink, displayFont, bold = true))
                val day = e.day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy"))
                cv!!.drawText("Exam: $day · ${notes.size} ${if (notes.size == 1) "item" else "items"}", M, M + 52f, paint(10f, muted, bodyFont))
                colY[0] = M + 74f
                colY[1] = M + 74f
            } else {
                colY[0] = M
                colY[1] = M
            }
        }

        newPage()
        val tPaint = paint(10.5f, ink, bodyFont, bold = true)
        val bPaint = paint(9.5f, ink, bodyFont)
        val kPaint = paint(8f, accent, bodyFont, bold = true)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = cardBg }
        val pinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gold }

        for (n in ordered(notes)) {
            val innerW = (colW - 20f).toInt()
            val tl = if (n.title.isNotEmpty()) StaticLayout.Builder.obtain(n.title, 0, n.title.length, tPaint, innerW).setAlignment(Layout.Alignment.ALIGN_NORMAL).build() else null
            val bl = if (n.body.isNotEmpty()) StaticLayout.Builder.obtain(n.body, 0, n.body.length, bPaint, innerW).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(1.5f, 1f).build() else null
            val h = 24f + (tl?.height ?: 0) + (if (tl != null && bl != null) 4f else 0f) + (bl?.height ?: 0) + 12f
            var col = if (colY[0] <= colY[1]) 0 else 1
            if (colY[col] + h > H - 40f) {
                newPage()
                col = 0
            }
            val x = M + col * (colW + GAP)
            val y = colY[col]
            val c = cv!!
            c.drawRoundRect(RectF(x, y, x + colW, y + h), 8f, 8f, bgPaint)
            c.drawText(n.kind.uppercase(), x + 10f, y + 16f, kPaint)
            if (n.pinned) c.drawCircle(x + colW - 14f, y + 13f, 3.2f, pinPaint)
            var ty = y + 24f
            tl?.let { c.save(); c.translate(x + 10f, ty); it.draw(c); c.restore(); ty += it.height + 4f }
            bl?.let { c.save(); c.translate(x + 10f, ty); it.draw(c); c.restore() }
            colY[col] += h + 10f
        }
        finishPage()

        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, "cheatsheet-${e.title.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-').ifEmpty { "exam" }}.pdf")
        file.outputStream().use { doc.writeTo(it) }
        doc.close()
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
    }

    fun sharePdf(ctx: Context, e: Exams.Exam, notes: List<Note>) {
        val uri = makePdf(ctx, e, notes)
        val send = Intent(Intent.ACTION_SEND)
            .setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "${e.title} cheat sheet")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Share cheat sheet")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(ctx, com.lockedin.morning.ui.main.MainActivity::class.java)))
        ctx.startActivity(chooser)
    }
}
