package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import org.json.JSONArray
import org.json.JSONObject

/**
 * Reading plans for study mode: a part of the Bible in chapters, or any book in pages. Each session has its next part.
 * A plan has a place and no fixed dates, so a missed day moves it and breaks nothing.
 */
object Plans {
    private const val KEY = "plan:"
    const val BIBLE = "bible"
    const val PAGES = "pages"

    /**
     * [from], [to]: the first and last unit. A unit is a page of the book, or a chapter counted from Genesis 1 (= 1).
     * [per] = units in each session. [pos] = units that are done.
     */
    data class Plan(val id: String, val title: String, val kind: String, val from: Int, val to: Int, val per: Int, val pos: Int = 0, val created: String = "") {
        val total get() = to - from + 1
        val done get() = pos >= total
        val left get() = (total - pos).coerceAtLeast(0)
        val sessions get() = (left + per - 1) / per
        val fraction get() = pos / total.toFloat()
        val key get() = KEY + id
        val emoji get() = if (kind == BIBLE) "📖" else "📘"

        /** Units [a] (from 0) up to but not including [b], in words: "John 3–4" or "pages 41–50". */
        fun part(a: Int, b: Int): String = if (kind == BIBLE) chapters(from + a, from + b - 1)
            else if (b - a <= 1) "page ${from + a}" else "pages ${from + a}–${from + b - 1}"
        fun end(at: Int = pos) = (at + per).coerceAtMost(total)
        /** The next part, for example "John 3" or "Biology, pages 41–50". */
        fun next(): String = part(pos, end()).let { if (kind == BIBLE) it else "$title, $it" }
        /** The last unit that is done, or null at the start. */
        fun place(at: Int = pos): String? = if (at <= 0) null else part(at - 1, at)
    }

    private val s get() = App.settings

    fun all(): List<Plan> = read(s.studyPlans)
    fun byId(id: String): Plan? = all().firstOrNull { it.id == id }
    fun byKey(key: String): Plan? = if (key.startsWith(KEY)) byId(key.removePrefix(KEY)) else null

    fun read(json: String): List<Plan> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Plan(o.getString("id"), o.getString("title"), o.getString("kind"), o.getInt("from"), o.getInt("to"), o.getInt("per"), o.getInt("pos"), o.optString("created"))
        }.filter { it.total > 0 && it.per > 0 }
    } catch (_: Exception) { emptyList() }

    fun write(l: List<Plan>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("title", it.title).put("kind", it.kind).put("from", it.from).put("to", it.to)
            .put("per", it.per).put("pos", it.pos).put("created", it.created)) }
    }.toString()

    @Synchronized fun add(title: String, kind: String, from: Int, to: Int, per: Int): Plan {
        val p = Plan(java.lang.Long.toString(Time.now(), 36), title.trim(), kind, from, to, per, created = Time.today())
        s.studyPlans = write(all() + p)
        Progress.log("study", "Reading plan started: ${p.title}")
        return p
    }

    @Synchronized private fun edit(id: String, f: (Plan) -> Plan) {
        val old = all()
        val new = old.map { if (it.id == id) f(it) else it }
        if (new != old) s.studyPlans = write(new)
    }
    fun setPlace(id: String, pos: Int) = edit(id) { it.copy(pos = pos.coerceIn(0, it.total)) }
    fun setPer(id: String, per: Int) = edit(id) { it.copy(per = per.coerceAtLeast(1)) }
    @Synchronized fun remove(id: String) { s.studyPlans = write(all().filter { it.id != id }) }

    // ------------------------------------------------------------------ the Bible

    data class Book(val name: String, val chapters: Int)
    /** The 66 books, in order. */
    val BOOKS: List<Book> = ("Genesis 50,Exodus 40,Leviticus 27,Numbers 36,Deuteronomy 34,Joshua 24,Judges 21,Ruth 4,1 Samuel 31,2 Samuel 24,1 Kings 22,2 Kings 25," +
        "1 Chronicles 29,2 Chronicles 36,Ezra 10,Nehemiah 13,Esther 10,Job 42,Psalms 150,Proverbs 31,Ecclesiastes 12,Song of Songs 8,Isaiah 66,Jeremiah 52," +
        "Lamentations 5,Ezekiel 48,Daniel 12,Hosea 14,Joel 3,Amos 9,Obadiah 1,Jonah 4,Micah 7,Nahum 3,Habakkuk 3,Zephaniah 3,Haggai 2,Zechariah 14,Malachi 4," +
        "Matthew 28,Mark 16,Luke 24,John 21,Acts 28,Romans 16,1 Corinthians 16,2 Corinthians 13,Galatians 6,Ephesians 6,Philippians 4,Colossians 4," +
        "1 Thessalonians 5,2 Thessalonians 3,1 Timothy 6,2 Timothy 4,Titus 3,Philemon 1,Hebrews 13,James 5,1 Peter 5,2 Peter 3,1 John 5,2 John 1,3 John 1,Jude 1,Revelation 22")
        .split(",").map { Book(it.substringBeforeLast(' '), it.substringAfterLast(' ').toInt()) }
    const val OLD_BOOKS = 39

    /** The first and last chapter number of the books [a]..[b] (both included). */
    fun range(a: Int, b: Int = a): IntRange {
        val first = BOOKS.take(a).sumOf { it.chapters } + 1
        return first until first + BOOKS.subList(a, b + 1).sumOf { it.chapters }
    }

    private fun find(n: Int): Pair<Book, Int> {
        var left = n
        for (b in BOOKS) { if (left <= b.chapters) return b to left; left -= b.chapters }
        return BOOKS.last().let { it to it.chapters }
    }

    /** "John 3", "John 3–4", "Psalm 23", "Jude", "Malachi 4 – Matthew 1". */
    fun chapters(a: Int, b: Int): String {
        fun one(x: Pair<Book, Int>) = if (x.first.chapters == 1) x.first.name else "${if (x.first.name == "Psalms") "Psalm" else x.first.name} ${x.second}"
        val x = find(a); val y = find(b)
        return if (a == b) one(x) else if (x.first == y.first) "${x.first.name} ${x.second}–${y.second}" else "${one(x)} – ${one(y)}"
    }
}
