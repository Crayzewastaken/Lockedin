package com.lockedin.morning.learn

import android.content.Context
import android.net.Uri
import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Video
import com.lockedin.morning.data.VideoStatus
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Lessons from your own material: text you paste, a web page or a PDF. The result is saved like a finished video
 * lesson (its id starts with "note-"), so the notes, the quiz and the flashcards work the same way.
 */
object Notes {
    const val PREFIX = "note-"
    /** Your own text, not a video: there is nothing on YouTube to open. */
    fun isNote(id: String) = id.startsWith(PREFIX) || Recall.isStudy(id)

    const val MIN_CHARS = 400
    const val MAX_CHARS = 120_000
    private const val MAX_PAGES = 80
    private const val MAX_BYTES = 25 * 1024 * 1024

    data class Draft(val title: String, val text: String, val from: String)

    /** Something shared from another app, waiting for the "From your notes" screen. */
    val shared = MutableStateFlow<Draft?>(null)
    val sharedError = MutableStateFlow<String?>(null)

    fun linkIn(t: String): String? {
        val s = t.trim()
        // Browsers often share "Title https://…". Longer text with a link in it is text.
        if (s.length > 600) return null
        return Regex("https?://\\S+").find(s)?.value?.trimEnd('.', ',', ')')
    }

    // ------------------------------------------------------------------ read

    /** Blocking. Reads a web page, or a PDF behind a link. */
    private fun fetch(url: String): Draft {
        val u = URL(url.replaceFirst("http://", "https://"))
        val c = u.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 30_000
            // Say what this is. Some sites (Wikipedia) refuse an app that pretends to be a browser.
            c.setRequestProperty("User-Agent", "AndroidTextReader/1.0")
            if (c.responseCode !in 200..299) throw Exception("The page did not open (HTTP ${c.responseCode}). Copy the text and paste it here.")
            val type = c.contentType?.lowercase() ?: ""
            val bytes = c.inputStream.use { limited(it) }
            val host = c.url.host.removePrefix("www.")
            if ("pdf" in type) return Draft(u.path.substringAfterLast('/').removeSuffix(".pdf").ifBlank { host }, pdfText(bytes.inputStream()), host)
            val charset = Regex("charset=\"?([\\w-]+)").find(type)?.groupValues?.get(1)
            val raw = String(bytes, try { charset(charset ?: "utf-8") } catch (_: Exception) { Charsets.UTF_8 })
            if ("html" !in type && "<html" !in raw.take(2000).lowercase()) return Draft(host, raw, host)
            return Draft(titleOf(raw).ifBlank { host }, htmlText(raw), host)
        } finally { c.disconnect() }
    }

    private fun limited(i: InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        while (true) {
            val n = i.read(buf)
            if (n < 0) return out.toByteArray()
            out.write(buf, 0, n)
            if (out.size() > MAX_BYTES) throw Exception("This file is too big (over 25 MB).")
        }
    }

    private fun pdfText(i: InputStream): String {
        PDFBoxResourceLoader.init(App.ctx)
        try {
            PDDocument.load(i, MemoryUsageSetting.setupTempFileOnly().setTempDir(App.ctx.cacheDir)).use { doc ->
                val t = PDFTextStripper().apply { sortByPosition = true; endPage = MAX_PAGES }.getText(doc)
                if (t.count { it.isLetter() } < MIN_CHARS / 2) throw Exception("This PDF has no text, only pictures. Use a PDF where you can select the text.")
                return t
            }
        } catch (_: InvalidPasswordException) { throw Exception("This PDF has a password.") }
        catch (_: OutOfMemoryError) { throw Exception("This PDF is too big for the phone.") }
    }

    suspend fun fromPdf(ctx: Context, uri: Uri): Draft = withContext(Dispatchers.IO) {
        val name = try {
            ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        } catch (_: Exception) { null }
        val bytes = try { ctx.contentResolver.openInputStream(uri)?.use { limited(it) } }
            catch (_: SecurityException) { null } catch (_: java.io.IOException) { null } ?: throw Exception("The file did not open. Use Pick a PDF.")
        Draft((name ?: "PDF").removeSuffix(".pdf").replace('_', ' ').take(120), tidy(pdfText(bytes.inputStream())), "PDF")
    }

    suspend fun fromLink(url: String): Draft = withContext(Dispatchers.IO) {
        val d = try { fetch(url) } catch (e: java.io.IOException) { throw Exception("The page did not open. Check your internet connection, or copy the text and paste it here.") }
        d.copy(title = d.title.take(120), text = withoutSources(tidy(d.text))).also {
            if (it.text.length < MIN_CHARS) throw Exception("This page has too little text. Copy the text and paste it here.")
        }
    }

    // ------------------------------------------------------------------ plain text

    private val DROP = listOf("script", "style", "noscript", "svg", "nav", "header", "footer", "aside", "form", "button", "iframe", "template", "figure")
    private fun rx(p: String) = Regex(p, setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))

    fun titleOf(html: String): String {
        val og = rx("<meta[^>]+property=[\"']og:title[\"'][^>]*content=\"([^\"]+)\"").find(html)?.groupValues?.get(1)
        val t = og ?: rx("<title[^>]*>(.*?)</title>").find(html)?.groupValues?.get(1) ?: ""
        return unescape(t).replace(Regex("\\s+"), " ").trim()
    }

    /** The readable text of a page: the article if there is one, without menus and scripts. */
    fun htmlText(html: String): String {
        var h = html.replace(rx("<!--.*?-->"), " ")
        h = rx("<body[^>]*>(.*)").find(h)?.groupValues?.get(1) ?: h
        for (t in DROP) h = h.replace(rx("<$t\\b[^>]*>.*?</$t\\s*>"), " ")
        fun plain(s: String) = tidy(unescape(s
            .replace(rx("\\s+"), " ")
            .replace(rx("<(br|/p|/div|/li|/h[1-6]|/tr|/section|/blockquote)\\b[^>]*>"), "\n")
            .replace(rx("<[^>]*>"), "")))
        val whole = plain(h)
        for (t in listOf("article", "main")) {
            val part = rx("<$t\\b[^>]*>(.*?)</$t\\s*>").findAll(h).map { plain(it.groupValues[1]) }.maxByOrNull { it.length } ?: continue
            if (part.length >= 1000 && part.length > whole.length / 4) return part
        }
        return whole
    }

    private val ENTITIES = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "ndash" to "–", "mdash" to "—",
        "lsquo" to "‘", "rsquo" to "’", "ldquo" to "“", "rdquo" to "”", "hellip" to "…", "bull" to "•", "eacute" to "é", "deg" to "°")

    fun unescape(s: String): String = Regex("&(#x?[0-9a-fA-F]+|[a-zA-Z]+);").replace(s) { m ->
        val e = m.groupValues[1]
        when {
            e.startsWith("#x", true) -> e.drop(2).toIntOrNull(16)?.let(::chars)
            e.startsWith("#") -> e.drop(1).toIntOrNull()?.let(::chars)
            else -> ENTITIES[e]
        } ?: m.value
    }
    private fun chars(c: Int) = if (c in 32..0x10FFFF && c !in 0xD800..0xDFFF) String(Character.toChars(c)) else " "

    /** Drops the list of sources at the end of a page, and marks like [12]. They make useless questions. */
    fun withoutSources(t: String): String {
        val lines = t.lines()
        val cut = lines.withIndex().firstOrNull { (i, l) -> i > lines.size / 4 && l.trim().lowercase().removeSuffix("[edit]").trim() in SOURCES }?.index ?: lines.size
        return lines.take(cut).joinToString("\n").replace(Regex("\\[(\\d{1,3}|edit)\\]"), "")
    }
    private val SOURCES = setOf("references", "sources", "see also", "external links", "further reading", "bibliography", "citations", "footnotes")

    /** Joins broken lines, drops empty ones, and cuts very long text. */
    fun tidy(t: String): String = t.replace("\r", "").replace(Regex("[\\t\\u00A0 ]+"), " ")
        .replace(Regex("(\\p{L})-\\n(\\p{Ll})"), "$1$2")
        .lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n").take(MAX_CHARS)

    /** About one question for each 120 words, at least 3. */
    fun questions(text: String): Int = (text.split(Regex("\\s+")).size / 120).coerceIn(3, App.settings.quizQuestions.coerceIn(3, 15))

    // ------------------------------------------------------------------ make the lesson

    /** Writes the notes, quiz and cards. Returns the lesson id. The same text opens the old lesson. */
    suspend fun make(d: Draft): String {
        val text = tidy(d.text)
        if (text.length < MIN_CHARS) throw Exception("Add more text. A lesson needs at least $MIN_CHARS characters.")
        val id = PREFIX + MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
        val dao = App.db.videos()
        if (dao.get(id)?.status == VideoStatus.DONE) return id
        val title = d.title.trim().ifBlank { text.lineSequence().first().take(60) }
        // Hidden until it is ready.
        dao.upsert(Video(id, title, d.from, genre = "", status = VideoStatus.SKIPPED))
        Lessons.saveTranscript(id, text)
        when (val r = Lessons.prepare(id)) {
            is Lessons.PackState.Ready -> {
                dao.get(id)?.let { dao.update(it.copy(status = VideoStatus.DONE, completedAt = Time.now())) }
                Progress.log("note", "Made a lesson: $title")
                return id
            }
            is Lessons.PackState.Failed -> { dao.delete(id); throw Exception(r.error) }
            else -> { dao.delete(id); throw Exception("Something went wrong. Try again.") }
        }
    }

    /** Quiz result on a lesson. XP only for the first pass. */
    suspend fun quizDone(id: String, right: Int, total: Int): Int = withContext(Dispatchers.IO) {
        val v = App.db.videos().get(id) ?: return@withContext 0
        val first = v.quizTotal == 0
        if (first || right * v.quizTotal > v.quizScore * total) App.db.videos().update(v.copy(quizScore = right, quizTotal = total))
        if (!first) return@withContext 0
        Progress.quizXp(right, total).also { Progress.award(it) }
    }
}
