package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Spaced re-reading for exam chapters.
 * After a chapter is finished once, it comes back after 1, 3, 7, 14 and 30 days.
 * When the exam is nearer than the next gap, one last re-read moves to the day before the exam.
 * All exams share one JSON text: [{"id": examId, "c": {"Chapter 1": ["2026-12-10", ...]}}].
 */
object Reread {
    /** Days after the last read (or re-read) until the next one. */
    val GAPS = listOf(1, 3, 7, 14, 30)
    const val MAX_EXAMS = 30
    const val MAX_PASSES = 12

    enum class State { Unread, Due, Soon, Ready }

    data class Item(
        val chapter: Exams.Chapter,
        val state: State,
        /** Dates when you re-read this chapter (after the first read). */
        val passes: List<LocalDate>,
        /** Next date to re-read, or null when unread or ready for the exam. */
        val next: LocalDate?,
        /** Days until [next]: 0 = today, negative = late. */
        val daysUntil: Int,
        /** Days between the last read and [next], for display. */
        val gapDays: Int,
    )

    // ---- Pure schedule logic ----

    /**
     * Returns (nextDueDate, gapDays) for a chapter first finished on [firstDone] with [passes] re-reads already done.
     * If [examDay] is given, a re-read due on or after the exam moves to the day before the exam,
     * and once the chapter has been read on or after the day before the exam, it is ready (null).
     */
    fun nextDue(firstDone: LocalDate, passes: List<LocalDate>, examDay: LocalDate?): Pair<LocalDate?, Int> {
        val sorted = passes.distinct().sorted()
        val last = sorted.lastOrNull() ?: firstDone
        val gap = GAPS.getOrElse(sorted.size) { GAPS.last() }
        if (examDay == null) return last.plusDays(gap.toLong()) to gap
        val eve = examDay.minusDays(1)
        if (!last.isBefore(eve)) return null to 0
        val scheduled = last.plusDays(gap.toLong())
        return if (!scheduled.isBefore(examDay)) {
            eve to ChronoUnit.DAYS.between(last, eve).toInt().coerceAtLeast(1)
        } else {
            scheduled to gap
        }
    }

    /** Builds the full re-read plan for an exam on [today]. */
    fun items(e: Exams.Exam, json: String, today: LocalDate): List<Item> {
        val map = passesOf(json, e.id)
        return e.chapters.map { ch ->
            val first = Time.parse(ch.done)
            if (first == null) {
                Item(ch, State.Unread, emptyList(), null, 0, 0)
            } else {
                // Only count re-reads on or after the day the chapter was first finished.
                val passes = map[ch.name].orEmpty().filter { !it.isBefore(first) }.distinct().sorted()
                val (next, gap) = nextDue(first, passes, e.day)
                when {
                    next == null -> Item(ch, State.Ready, passes, null, 0, 0)
                    !next.isAfter(today) -> Item(ch, State.Due, passes, next, ChronoUnit.DAYS.between(today, next).toInt(), gap)
                    else -> Item(ch, State.Soon, passes, next, ChronoUnit.DAYS.between(today, next).toInt(), gap)
                }
            }
        }
    }

    /** How many chapters are due to re-read today (or late). */
    fun dueCount(e: Exams.Exam, json: String, today: LocalDate): Int =
        items(e, json, today).count { it.state == State.Due }

    /**
     * A simple curve of memory strength (0..1) over [days] days:
     * it dips quickly after the first read, and falls more slowly after each re-read at [GAPS].
     * Used only for the illustration at the top of the screen.
     */
    fun curve(day: Float): Float {
        val stops = listOf(0f, 1f, 4f, 11f, 25f)
        val rates = listOf(0.55f, 0.24f, 0.12f, 0.06f, 0.03f)
        val t = day.coerceAtLeast(0f)
        val i = stops.indexOfLast { it <= t }.coerceAtLeast(0)
        return kotlin.math.exp((-rates[i] * (t - stops[i])).toDouble()).toFloat().coerceIn(0.12f, 1f)
    }

    // ---- Pure JSON helpers ----

    private fun readAll(json: String): List<Pair<String, Map<String, List<LocalDate>>>> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val c = o.optJSONObject("c") ?: JSONObject()
            val chapters = buildMap {
                val keys = c.keys()
                while (keys.hasNext()) {
                    val name = keys.next()
                    val arr = c.optJSONArray(name) ?: continue
                    val dates = (0 until arr.length()).mapNotNull { k -> Time.parse(arr.optString(k, "")) }.distinct().sorted()
                    if (dates.isNotEmpty()) put(name, dates.takeLast(MAX_PASSES))
                }
            }
            id to chapters
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())

    private fun writeAll(list: List<Pair<String, Map<String, List<LocalDate>>>>): String = JSONArray().also { a ->
        list.forEach { (id, chapters) ->
            val c = JSONObject()
            chapters.forEach { (name, dates) ->
                if (dates.isNotEmpty()) c.put(name, JSONArray(dates.map { Time.format(it) }))
            }
            a.put(JSONObject().put("id", id).put("c", c))
        }
    }.toString()

    fun passesOf(json: String, examId: String): Map<String, List<LocalDate>> =
        readAll(json).firstOrNull { it.first == examId }?.second ?: emptyMap()

    /** Records that [chapter] was re-read on [day]. Adding the same day twice changes nothing. */
    fun mark(json: String, examId: String, chapter: String, day: LocalDate): String {
        val all = readAll(json)
        val cur = all.firstOrNull { it.first == examId }?.second?.toMutableMap() ?: mutableMapOf()
        val updated = (cur[chapter].orEmpty() + day).distinct().sorted().takeLast(MAX_PASSES)
        cur[chapter] = updated
        val next = if (all.any { it.first == examId }) all.map { if (it.first == examId) examId to cur else it }
        else all + (examId to cur)
        return writeAll(next.takeLast(MAX_EXAMS))
    }

    /** Removes [day] from [chapter]'s re-reads (used for Undo). */
    fun unmark(json: String, examId: String, chapter: String, day: LocalDate): String {
        val all = readAll(json)
        val existing = all.firstOrNull { it.first == examId }?.second ?: return json
        val cur = existing.toMutableMap()
        val left = cur[chapter].orEmpty().filter { it != day }
        if (left.isEmpty()) cur.remove(chapter) else cur[chapter] = left
        val next = all.mapNotNull { (id, m) ->
            if (id != examId) id to m
            else if (cur.isEmpty()) null else id to cur
        }
        return writeAll(next)
    }

    // ---- With Settings ----

    private val s get() = App.settings

    fun items(e: Exams.Exam, today: LocalDate = Time.todayDate()): List<Item> = items(e, s.rereads, today)

    fun dueCount(e: Exams.Exam, today: LocalDate = Time.todayDate()): Int = dueCount(e, s.rereads, today)

    fun mark(examId: String, chapter: String, day: LocalDate = Time.todayDate()) {
        val prev = s.rereads
        val next = mark(prev, examId, chapter, day)
        if (next != prev) {
            s.rereads = next
            Exams.byId(examId)?.let { Progress.log("study", "Re-read: $chapter", it.title) }
        }
    }

    fun unmark(examId: String, chapter: String, day: LocalDate = Time.todayDate()) {
        s.rereads = unmark(s.rereads, examId, chapter, day)
    }
}
