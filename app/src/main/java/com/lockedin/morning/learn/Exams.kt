package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Exam countdown: the chapters are divided over the days that are left. The last days are only for review, and then the
 * cards of the exam come back once more. The plan is made again each day, so a missed day only makes the next ones fuller.
 */
object Exams {
    private const val KEY = "exam:"
    const val EMOJI = "🎓"
    const val MAX_CHAPTERS = 100

    /** [done] = the day on which you finished it, or empty. */
    data class Chapter(val name: String, val done: String = "")

    /** [notes] = ids of the notes whose cards belong to this exam. */
    data class Exam(val id: String, val title: String, val date: String, val chapters: List<Chapter>, val created: String, val notes: Set<String> = emptySet(),
        /** After the exam: 1 hard, 2 so-so, 3 good, or 0 = not told yet. [lesson] = what to do differently next time. */
        val mood: Int = 0, val lesson: String = "",
        /** Your mark in percent, 0 to 100, or -1 = not told. */
        val mark: Int = -1) {
        val key get() = KEY + id
        val day: LocalDate get() = Time.parse(date) ?: Time.todayDate()
        val open get() = chapters.filter { it.done.isEmpty() }
        val fraction get() = if (chapters.isEmpty()) 0f else (chapters.size - open.size) / chapters.size.toFloat()
        fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, day).toInt()
        fun past(today: LocalDate) = daysLeft(today) < 0

        /** Full days before the exam that are only for review: 2, or fewer when there is little time. */
        private val reviewDays: Int get() {
            val span = ChronoUnit.DAYS.between(Time.parse(created) ?: day, day)
            return if (span >= 10) 2 else if (span >= 4) 1 else 0
        }
        /** Days that are left for new chapters, with today. */
        fun learnDays(today: LocalDate) = (daysLeft(today) - reviewDays).coerceAtLeast(1)
        /** From this day, each card comes back once more. */
        val reviewFrom: LocalDate get() = day.minusDays(reviewDays.coerceAtLeast(1).toLong())

        /** The chapters that are left for today. */
        fun todo(today: LocalDate): List<Chapter> {
            if (past(today)) return emptyList()
            val t = Time.format(today)
            val doneToday = chapters.count { it.done == t }
            val n = learnDays(today)
            val target = (open.size + doneToday + n - 1) / n
            return open.take((target - doneToday).coerceAtLeast(0))
        }

        /** What to do now, in one line. */
        fun say(today: LocalDate): String {
            val t = todo(today)
            return when {
                past(today) -> "${chapters.size - open.size} of ${chapters.size} chapters done"
                open.isEmpty() -> "All chapters are done. Review your cards"
                t.isEmpty() -> "Done for today. Next: ${open.first().name}"
                t.size <= 3 -> "Today: " + t.joinToString(", ") { it.name }
                else -> "Today: ${t[0].name}, ${t[1].name} and ${t.size - 2} more"
            }
        }

        /** "Biology: Chapter 3", for a study session. */
        fun label() = "$EMOJI $title: ${open.firstOrNull()?.name ?: "review"}"
    }

    private val s get() = App.settings
    fun all(): List<Exam> = read(s.exams).sortedBy { it.date }
    fun coming(): List<Exam> = Time.todayDate().let { t -> all().filter { !it.past(t) } }
    fun byId(id: String) = all().firstOrNull { it.id == id }
    fun byKey(key: String) = if (key.startsWith(KEY)) byId(key.removePrefix(KEY)) else null

    /** The exam of a study session, from the words of its subject. */
    fun forSubject(label: String): Exam? = all().filter { label.startsWith("$EMOJI ${it.title}:") }.maxByOrNull { it.title.length }

    fun read(json: String): List<Exam> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val c = o.getJSONArray("chapters")
            val n = o.optJSONArray("notes") ?: JSONArray()
            Exam(o.getString("id"), o.getString("title"), o.getString("date"),
                (0 until c.length()).map { k -> c.getJSONObject(k).let { Chapter(it.getString("name"), it.optString("done")) } },
                o.optString("created"), (0 until n.length()).map { n.getString(it) }.toSet(), o.optInt("mood", 0), o.optString("lesson"), o.optInt("mark", -1))
        }
    } catch (_: Exception) { emptyList() }

    fun write(l: List<Exam>): String = JSONArray().apply {
        l.forEach { e ->
            put(JSONObject().put("id", e.id).put("title", e.title).put("date", e.date).put("created", e.created)
                .put("chapters", JSONArray().apply { e.chapters.forEach { put(JSONObject().put("name", it.name).put("done", it.done)) } })
                .put("notes", JSONArray(e.notes.toList())).put("mood", e.mood).put("lesson", e.lesson).put("mark", e.mark))
        }
    }.toString()

    /** One chapter on each line, or only a number: "12" gives Chapter 1 to Chapter 12. */
    fun chapters(text: String): List<String> {
        val t = text.trim()
        val n = t.toIntOrNull()
        if (n != null) return if (n in 1..MAX_CHAPTERS) (1..n).map { "Chapter $it" } else emptyList()
        return t.lines().map { it.trim().trimStart('-', '•', '*').trim().take(60) }.filter { it.isNotEmpty() }.distinct().take(MAX_CHAPTERS)
    }

    @Synchronized fun add(title: String, date: LocalDate, chapters: List<String>): Exam {
        val e = Exam(java.lang.Long.toString(Time.now(), 36), title.trim().replace(":", ""), Time.format(date), chapters.map { Chapter(it) }, Time.today())
        s.exams = write(all() + e)
        Progress.log("study", "Exam plan started: ${e.title}", "${chapters.size} chapters, exam on ${e.date}")
        return e
    }

    @Synchronized private fun edit(id: String, f: (Exam) -> Exam) {
        val old = all(); val new = old.map { if (it.id == id) f(it) else it }
        if (new != old) { s.exams = write(new); com.lockedin.morning.ui.widget.Widget.refreshSoon() }
    }
    fun setDone(id: String, chapter: String, done: Boolean) = edit(id) { e ->
        e.copy(chapters = e.chapters.map { if (it.name != chapter) it else if (!done) it.copy(done = "") else if (it.done.isEmpty()) it.copy(done = Time.today()) else it })
    }
    fun setDate(id: String, date: LocalDate) { edit(id) { it.copy(date = Time.format(date)) }; refreshSoon() }
    fun addNote(id: String, note: String) { edit(id) { it.copy(notes = it.notes + note) }; refreshSoon() }
    @Synchronized fun remove(id: String) { s.exams = write(all().filter { it.id != id }) }

    fun refreshSoon() { App.scope.launch(Dispatchers.IO) { try { refresh() } catch (_: Exception) {} } }

    /** In the last days, no card of the exam may wait until after the exam. Cards that you reviewed in these days stay as they are. */
    suspend fun refresh() {
        for (e in coming()) {
            if (e.notes.isEmpty()) continue
            val from = e.reviewFrom.atStartOfDay(Time.zone()).toInstant().toEpochMilli()
            App.db.cards().bring(e.notes.toList(), from)
        }
    }

    private fun ch(n: Int) = if (n == 1) "1 chapter" else "$n chapters"

    /** "About 2 chapters a day, until 20 Dec. After that, you review." */
    fun summary(e: Exam, today: LocalDate): String {
        val left = e.open.size
        if (left == 0) return "Use Review each day. The cards of this exam come back before the day."
        val todo = e.todo(today).size
        val per = (left + e.learnDays(today) - 1) / e.learnDays(today)
        val days = (left + per - 1) / per
        if (days <= 1) return "${ch(left)} ${if (left == 1) "is" else "are"} left, and there is time for ${if (e.daysLeft(today) == 0) "a quick look only" else "one day of learning"}."
        val end = today.plusDays(days - if (todo == 0) 0L else 1L)
        return "About ${ch(per)} a day, until ${end.format(java.time.format.DateTimeFormatter.ofPattern("d MMM"))}." + if (end < e.day.minusDays(1)) " After that, you review." else ""
    }

    /** Notices 7, 3 and 1 days before, and on the day: the title and the text. */
    fun notice(today: LocalDate, l: List<Exam>): Pair<String, String>? {
        val e = l.filter { it.daysLeft(today) in setOf(0, 1, 3, 7) }.minByOrNull { it.daysLeft(today) } ?: return null
        val n = e.daysLeft(today)
        val text = when {
            n == 0 -> "Read your cards once more. Good luck!"
            e.open.isEmpty() -> "All chapters are done. Review your cards today."
            else -> "${ch(e.open.size)} left. ${e.say(today)}."
        }
        return "$EMOJI ${e.title} is ${inDays(n)}" to text
    }

    /** "tomorrow", "in 12 days". */
    /** The exams of today that have cards, and that you did not warm up for yet. */
    fun today(): List<Exam> {
        val t = Time.todayDate()
        val done = s.warmedUp.split("\n").let { if (it.first() == Time.format(t)) it.drop(1).toSet() else emptySet() }
        return all().filter { it.daysLeft(t) == 0 && it.notes.isNotEmpty() && it.id !in done }
    }

    fun warmedUp(id: String) {
        val day = Time.today()
        val had = s.warmedUp.split("\n").let { if (it.first() == day) it.drop(1) else emptyList() }
        s.warmedUp = (listOf(day) + had + id).distinct().joinToString("\n")
    }

    /** Exams of the last 3 days that you did not tell about yet. */
    fun toTell(): List<Exam> = Time.todayDate().let { t -> all().filter { it.daysLeft(t) in -3..-1 && it.mood == 0 } }

    fun tell(id: String, mood: Int, lesson: String, mark: Int = -1) =
        edit(id) { it.copy(mood = mood.coerceIn(1, 3), lesson = lesson.trim().take(300), mark = if (mark in 0..100) mark else it.mark) }
    fun setMark(id: String, mark: Int) = edit(id) { it.copy(mark = if (mark in 0..100) mark else -1) }
    fun past(): List<Exam> = Time.todayDate().let { t -> all().filter { it.past(t) }.sortedByDescending { it.date } }

    /** What you wrote after your last exams, newest first. */
    fun lessons(): List<Exam> = all().filter { it.lesson.isNotBlank() }.sortedByDescending { it.date }

    /** Up to 10 cards of [e] for a short warm-up, the hardest first, due or not. */
    suspend fun warmup(e: Exam): List<com.lockedin.morning.data.Card> =
        if (e.notes.isEmpty()) emptyList() else App.db.cards().hardestOf(e.notes.toList(), 10).shuffled()

    /** Up to [CRAM] cards of [e] for a cram the day before, the weakest first. */
    suspend fun cram(e: Exam): List<com.lockedin.morning.data.Card> =
        if (e.notes.isEmpty()) emptyList() else App.db.cards().cramOf(e.notes.toList(), CRAM)
    const val CRAM = 40

    /** Exams tomorrow that have cards and that you did not cram for today. */
    fun tomorrow(): List<Exam> {
        val t = Time.todayDate()
        val done = s.crammed.split("\n").let { if (it.first() == Time.format(t)) it.drop(1).toSet() else emptySet() }
        return all().filter { it.daysLeft(t) == 1 && it.notes.isNotEmpty() && it.id !in done }
    }

    fun crammed(id: String) {
        val day = Time.format(Time.todayDate())
        val had = s.crammed.split("\n").let { if (it.first() == day) it.drop(1) else emptyList() }
        s.crammed = (listOf(day) + had + id).distinct().joinToString("\n")
    }

    fun inDays(n: Int) = when { n == 0 -> "today"; n == 1 -> "tomorrow"; n < 0 -> "over"; else -> "in $n days" }
}
