package com.lockedin.morning.learn

import com.lockedin.morning.App
import org.json.JSONArray
import org.json.JSONObject

/**
 * The exam-day kit: a packing list for each exam. An exam with no saved list has the default items, with nothing ticked.
 * The list of all exams is one JSON text. The functions that change it take a text and give a new text.
 */
object Kit {
    const val MAX_ITEMS = 40
    const val MAX_LENGTH = 60

    val DEFAULTS = listOf(
        "Pens (2 or more)", "Pencil and eraser", "Calculator", "Student ID", "Water bottle",
        "Watch (not a smart watch)", "Exam room and time checked",
    )

    data class Entry(val item: String, val ticked: Boolean)

    private const val ITEMS = "items"
    private const val DONE = "done"

    // ---- Pure functions: text in, text out ----

    /** The items of one exam. Bad or missing JSON gives the default items. */
    fun parse(json: String, examId: String): List<Entry> {
        val saved = runCatching {
            val o = JSONObject(json).optJSONObject(examId) ?: return@runCatching null
            val items = o.optJSONArray(ITEMS) ?: return@runCatching null
            val done = o.optJSONArray(DONE)?.strings()?.toSet() ?: emptySet()
            items.strings().distinct().map { Entry(it, it in done) }
        }.getOrNull()
        return saved ?: DEFAULTS.map { Entry(it, false) }
    }

    fun toggle(json: String, examId: String, item: String): String =
        write(json, examId, parse(json, examId).map { if (it.item == item) it.copy(ticked = !it.ticked) else it })

    /** Adds [text], trimmed. A blank text, a copy of an item (any case) or a full list changes nothing. */
    fun add(json: String, examId: String, text: String): String {
        val t = text.trim().replace(Regex("\\s+"), " ").take(MAX_LENGTH)
        val list = parse(json, examId)
        if (t.isEmpty() || list.size >= MAX_ITEMS || list.any { it.item.equals(t, ignoreCase = true) }) return json
        return write(json, examId, list + Entry(t, false))
    }

    fun remove(json: String, examId: String, item: String): String =
        write(json, examId, parse(json, examId).filter { it.item != item })

    fun reset(json: String, examId: String): String =
        write(json, examId, parse(json, examId).map { it.copy(ticked = false) })

    /** (ticked, total) */
    fun count(json: String, examId: String): Pair<Int, Int> =
        parse(json, examId).let { l -> l.count { it.ticked } to l.size }

    /** Puts the list of one exam in the JSON of all exams. If the old JSON is bad, the other exams are lost. */
    private fun write(json: String, examId: String, list: List<Entry>): String {
        val all = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
        val o = JSONObject()
        o.put(ITEMS, JSONArray(list.map { it.item }))
        o.put(DONE, JSONArray(list.filter { it.ticked }.map { it.item }))
        all.put(examId, o)
        return all.toString()
    }

    private fun JSONArray.strings(): List<String> = (0 until length()).mapNotNull { optString(it, "").takeIf { s -> s.isNotBlank() } }

    // ---- With the settings ----

    private val s get() = App.settings
    fun items(examId: String): List<Entry> = parse(s.kits, examId)
    fun toggle(examId: String, item: String) { s.kits = toggle(s.kits, examId, item) }
    fun add(examId: String, text: String) { s.kits = add(s.kits, examId, text) }
    fun remove(examId: String, item: String) { s.kits = remove(s.kits, examId, item) }
    fun reset(examId: String) { s.kits = reset(s.kits, examId) }
    fun packed(examId: String): Pair<Int, Int> = count(s.kits, examId)
}
