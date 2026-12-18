package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Homework with the day on which you hand it in. The study plan divides the work over the days before that day. */
object Homework {
    private const val KEY = "task:"
    const val EMOJI = "📝"
    private const val XP = 10
    /** Finished tasks stay in the list for some days. */
    private const val KEEP_DAYS = 14L

    /** [min] = how long you think that it takes. [did] = minutes of study for it. [done] = the day on which you finished it, or empty. */
    data class Task(val id: String, val title: String, val subject: String, val due: String, val min: Int, val did: Int = 0, val done: String = "", val paid: Boolean = false) {
        val key get() = KEY + id
        val day: LocalDate get() = Time.parse(due) ?: Time.todayDate()
        val open get() = done.isEmpty()
        val left get() = (min - did).coerceAtLeast(0)
        fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, day).toInt()
        fun late(today: LocalDate) = open && daysLeft(today) < 0

        /** Minutes for today. The day of the deadline is for work only when nothing else is left. [didToday] = minutes of today. */
        fun today(today: LocalDate, didToday: Int = 0): Int {
            if (!open) return 0
            val days = daysLeft(today).coerceAtLeast(1)
            val all = left + didToday
            val share = (all + days - 1) / days
            // Not less than 15 minutes: five minutes a day is not work.
            return (share.coerceAtLeast(minOf(15, all)) - didToday).coerceIn(0, left)
        }

        fun label() = "$EMOJI ${subject.ifEmpty { "Homework" }}: $title"
        fun dueIn(today: LocalDate): String = when (val n = daysLeft(today)) {
            0 -> "due today"; 1 -> "due tomorrow"; -1 -> "due yesterday"
            in Int.MIN_VALUE..-2 -> "${-n} days late"
            in 2..6 -> "due " + day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())
            else -> "due in $n days"
        }
    }

    private val s get() = App.settings
    fun all(): List<Task> = read(s.homework)
    fun open(): List<Task> = all().filter { it.open }.sortedBy { it.due }
    fun byId(id: String) = all().firstOrNull { it.id == id }
    fun byKey(key: String) = if (key.startsWith(KEY)) byId(key.removePrefix(KEY)) else null

    fun read(json: String): List<Task> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it) }.map {
            Task(it.getString("id"), it.getString("t"), it.optString("s"), it.getString("due"), it.optInt("min", 30), it.optInt("did"), it.optString("done"), it.optBoolean("paid"))
        }
    } catch (_: Exception) { emptyList() }
    fun write(l: List<Task>): String = JSONArray().apply {
        l.forEach { put(JSONObject().put("id", it.id).put("t", it.title).put("s", it.subject).put("due", it.due).put("min", it.min).put("did", it.did).put("done", it.done).put("paid", it.paid)) }
    }.toString()

    @Synchronized fun save(t: Task) {
        val n = if (t.id.isEmpty()) t.copy(id = java.lang.Long.toString(Time.now(), 36)) else t
        val old = Time.format(Time.todayDate().minusDays(KEEP_DAYS))
        s.homework = write(all().filter { it.id != n.id && (it.open || it.done >= old) } + n)
    }
    @Synchronized fun remove(id: String) { s.homework = write(all().filter { it.id != id }) }

    /** The XP comes once for each task. */
    @Synchronized fun setDone(id: String, on: Boolean) {
        val t = byId(id) ?: return
        if (t.open != on) return
        save(t.copy(done = if (on) Time.today() else "", paid = t.paid || on))
        if (on && !t.paid) { Progress.award(XP); Progress.log("study", "Homework done: ${t.title} (+$XP XP)", t.subject) }
    }
    @Synchronized fun add(id: String, min: Int) { byId(id)?.let { save(it.copy(did = it.did + min)) } }

    /** Open tasks to warn about: due tomorrow, today or late. The title and the text. */
    fun notice(today: LocalDate, l: List<Task>): Pair<String, String>? {
        val near = l.filter { it.open && it.daysLeft(today) <= 1 }.sortedBy { it.due }
        val t = near.firstOrNull() ?: return null
        val more = if (near.size > 1) " And ${near.size - 1} more." else ""
        return "$EMOJI ${t.title}: ${t.dueIn(today)}" to (if (t.left > 0) "About ${t.left} min of work are left.$more" else "Is it finished? Tick it off.$more")
    }
}
