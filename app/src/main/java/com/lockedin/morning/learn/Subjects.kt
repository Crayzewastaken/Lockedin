package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.StudySession
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Minutes a week for each subject, with a goal if you want one. A week starts on Monday. */
object Subjects {
    /** "🎓 Biology: Cells" and "🎓 Biology: Genes" are one subject. So are all parts of the Bible, and all pages of a book. */
    fun of(label: String): String = when {
        label.startsWith("📖") -> "📖 Bible"
        label.startsWith(Exams.EMOJI) -> label.substringBefore(':')
        // "📝 Maths: page 12" is maths. "📝 Homework: page 12" has no subject.
        label.startsWith("${Homework.EMOJI} ") && ':' in label -> label.substringBefore(':').let { if (it == "📝 Homework") it else "✏️ " + it.substringAfter(' ') }
        label.startsWith("📘") -> label.substringBeforeLast(", page")
        else -> label
    }

    fun monday(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Minutes in the week that starts on [monday]. */
    fun week(all: List<StudySession>, monday: LocalDate): Map<String, Int> {
        val days = (0L..6L).map { Time.format(monday.plusDays(it)) }.toSet()
        return all.filter { it.day in days }.groupBy { of(it.subject) }.mapValues { (_, l) -> l.sumOf { it.sec } / 60 }
    }

    data class Row(val name: String, val min: Int, val goal: Int) { val done get() = goal in 1..min }

    /** Subjects with a goal or with minutes in this week. Goals that are not done come first. */
    fun rows(week: Map<String, Int>, goals: Map<String, Int>): List<Row> = (goals.keys + week.keys).map { Row(it, week[it] ?: 0, goals[it] ?: 0) }
        .filter { it.goal > 0 || it.min > 0 }.sortedWith(compareBy({ it.goal == 0 }, { it.done }, { -it.min }))

    /** "About 20 min a day until Sunday." */
    fun say(r: Row, today: LocalDate): String? {
        if (r.goal == 0) return null
        if (r.done) return "Done for this week"
        val days = 8 - today.dayOfWeek.value
        val left = r.goal - r.min
        return if (days == 1) "$left min left, today is the last day" else "About ${(left + days - 1) / days} min a day until Sunday"
    }

    fun goals(): Map<String, Int> = read(App.settings.subjectGoals)
    fun read(json: String): Map<String, Int> = try { JSONObject(json).let { o -> o.keys().asSequence().associateWith { o.getInt(it) }.filterValues { it > 0 } } } catch (_: Exception) { emptyMap() }
    fun setGoal(name: String, min: Int) { App.settings.subjectGoals = JSONObject(goals() + (name to min)).toString() }
}
