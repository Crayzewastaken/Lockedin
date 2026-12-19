package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.Video
import com.lockedin.morning.data.VideoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Per-exam mistake notebook: log the questions you got wrong, and why.
 * Stored as JSON in Settings: [{"id": examId, "e": [{"i": id, "t": topic, "n": note, "w": why, "d": day, "f": fixed}]}].
 */
object Mistakes {
    const val MAX_EXAMS = 30
    const val MAX_ENTRIES = 200
    const val MAX_TOPIC = 60
    const val MAX_NOTE = 300

    enum class Why(val label: String, val hint: String) {
        Careless("Careless", "You knew it"),
        Gap("Did not know", "A gap in the topic"),
        Misread("Misread", "You read the question wrong"),
        Time("Ran out of time", "Too slow"),
        Method("Wrong method", "You picked the wrong steps"),
    }

    data class Entry(val id: Long, val topic: String, val note: String, val why: Why, val day: String, val fixed: Boolean)

    // ---- Pure helpers ----

    private fun whyOf(name: String): Why = Why.values().firstOrNull { it.name == name } ?: Why.Gap

    private fun readAll(json: String): List<Pair<String, List<Entry>>> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val arr = o.optJSONArray("e") ?: JSONArray()
            val list = (0 until arr.length()).mapNotNull { k ->
                val x = arr.optJSONObject(k) ?: return@mapNotNull null
                val t = x.optString("t", "").trim().take(MAX_TOPIC)
                if (t.isEmpty()) return@mapNotNull null
                Entry(x.optLong("i", 0L), t, x.optString("n", "").trim().take(MAX_NOTE), whyOf(x.optString("w", "")), x.optString("d", ""), x.optBoolean("f", false))
            }.takeLast(MAX_ENTRIES)
            id to list
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())

    private fun writeAll(list: List<Pair<String, List<Entry>>>): String = JSONArray().also { a ->
        list.forEach { (id, entries) ->
            val arr = JSONArray().also { items ->
                entries.forEach {
                    items.put(JSONObject().put("i", it.id).put("t", it.topic).put("n", it.note).put("w", it.why.name).put("d", it.day).put("f", it.fixed))
                }
            }
            a.put(JSONObject().put("id", id).put("e", arr))
        }
    }.toString()

    private fun put(json: String, examId: String, entries: List<Entry>): String {
        val all = readAll(json)
        val clean = entries.takeLast(MAX_ENTRIES)
        val next = if (all.any { it.first == examId }) all.map { if (it.first == examId) examId to clean else it }
        else all + (examId to clean)
        return writeAll(next.takeLast(MAX_EXAMS))
    }

    /** Oldest first, as stored. */
    fun list(json: String, examId: String): List<Entry> =
        readAll(json).firstOrNull { it.first == examId }?.second ?: emptyList()

    /** Open mistakes first, then fixed ones. Newest first inside each group. */
    fun ordered(entries: List<Entry>): List<Entry> =
        entries.filterNot { it.fixed }.reversed() + entries.filter { it.fixed }.reversed()

    fun add(json: String, examId: String, topic: String, note: String, why: Why, day: String): String {
        val t = topic.trim().take(MAX_TOPIC)
        if (t.isEmpty()) return json
        val list = list(json, examId)
        val id = (list.maxOfOrNull { it.id } ?: 0L) + 1L
        return put(json, examId, list + Entry(id, t, note.trim().take(MAX_NOTE), why, day, false))
    }

    fun toggleFixed(json: String, examId: String, id: Long): String {
        val list = list(json, examId)
        if (list.none { it.id == id }) return json
        return put(json, examId, list.map { if (it.id == id) it.copy(fixed = !it.fixed) else it })
    }

    fun remove(json: String, examId: String, id: Long): String {
        val list = list(json, examId)
        if (list.none { it.id == id }) return json
        return put(json, examId, list.filterNot { it.id == id })
    }

    /** Open mistakes only, one count for every reason (zero included). */
    fun counts(json: String, examId: String): Map<Why, Int> {
        val open = list(json, examId).filterNot { it.fixed }
        return Why.values().associateWith { w -> open.count { it.why == w } }
    }

    /** The most common reason among open mistakes, or null if there are none. */
    fun top(json: String, examId: String): Why? =
        counts(json, examId).entries.filter { it.value > 0 }.maxByOrNull { it.value }?.key

    fun openCount(json: String, examId: String): Int = list(json, examId).count { !it.fixed }

    /** Share of mistakes that are fixed, from 0 to 1. Zero if there are none. */
    fun fixedShare(json: String, examId: String): Float {
        val l = list(json, examId)
        return if (l.isEmpty()) 0f else l.count { it.fixed } / l.size.toFloat()
    }

    fun advice(why: Why?): String = when (why) {
        null -> ""
        Why.Careless -> "Slow down and check your work"
        Why.Gap -> "Study that topic again"
        Why.Misread -> "Underline the question words"
        Why.Time -> "Practise with Past paper"
        Why.Method -> "Write the steps in your Cheat sheet"
    }

    fun cardFront(topic: String): String = topic.trim().let { if (it.endsWith("?")) it else "$it?" }
    fun cardBack(note: String): String = note.trim().ifEmpty { "Review this topic" }

    // ---- With Settings ----

    private val s get() = App.settings
    fun list(examId: String): List<Entry> = list(s.mistakes, examId)
    fun add(examId: String, topic: String, note: String, why: Why, day: String = Time.today()) {
        s.mistakes = add(s.mistakes, examId, topic, note, why, day)
    }
    fun toggleFixed(examId: String, id: Long) { s.mistakes = toggleFixed(s.mistakes, examId, id) }
    fun remove(examId: String, id: Long) { s.mistakes = remove(s.mistakes, examId, id) }
    fun counts(examId: String): Map<Why, Int> = counts(s.mistakes, examId)
    fun top(examId: String): Why? = top(s.mistakes, examId)
    fun openCount(examId: String): Int = openCount(s.mistakes, examId)
    fun fixedShare(examId: String): Float = fixedShare(s.mistakes, examId)

    /** Makes a flashcard from a mistake. The card joins the exam through a note, like cards from a book page. */
    suspend fun makeCard(examId: String, e: Entry) = withContext(Dispatchers.IO) {
        val noteId = "mistakes-$examId"
        val now = Time.now()
        if (App.db.videos().get(noteId) == null) {
            val title = Exams.byId(examId)?.title ?: "Exam"
            App.db.videos().upsert(Video(noteId, "$title mistakes", "Study", durationSec = 0, status = VideoStatus.DONE, addedAt = now, completedAt = now, notes = ""))
        }
        App.db.cards().insertAll(listOf(Card(videoId = noteId, kind = CardKind.FLASH, front = cardFront(e.topic), back = cardBack(e.note), createdAt = now)))
        Exams.addNote(examId, noteId)
    }
}
