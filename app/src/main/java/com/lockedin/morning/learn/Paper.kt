package com.lockedin.morning.learn

import com.lockedin.morning.App
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Past paper: a timed mock exam on paper. The phone is the clock and shows the pace in marks.
 * The total time includes the reading time. The writing time is what is left.
 * The history of all exams is one JSON text. The functions that change it take a text and give a new text.
 */
object Paper {
    const val MIN_MINUTES = 30
    const val MAX_MINUTES = 240
    const val MIN_MARKS = 1
    const val MAX_MARKS = 300
    const val MAX_READING = 20
    const val MAX_ATTEMPTS = 30

    data class Attempt(val date: String, val minutes: Int, val score: Int, val outOf: Int) {
        val percent: Int get() = percent(score, outOf)
    }

    /** A point on the way: you should have [marks] marks at [atSec] seconds from the start. */
    data class Checkpoint(val percent: Int, val marks: Int, val atSec: Int)

    // ---- Pure functions: pace ----

    /** True if the three numbers are in range and the reading time is less than the total time. */
    fun valid(totalMin: Int, marks: Int, readingMin: Int) =
        totalMin in MIN_MINUTES..MAX_MINUTES && marks in MIN_MARKS..MAX_MARKS && readingMin in 0..MAX_READING && readingMin < totalMin

    /** Minutes for each mark in the writing time. 0 if the numbers are not usable. */
    fun pace(totalMin: Int, marks: Int, readingMin: Int): Double {
        if (marks <= 0) return 0.0
        return (totalMin - readingMin).coerceAtLeast(0).toDouble() / marks
    }

    /** The mark that you should be at now. It is 0 in the reading time and [marks] at the end. */
    fun expected(elapsedSec: Int, totalMin: Int, marks: Int, readingMin: Int): Double {
        val writing = (totalMin - readingMin).coerceAtLeast(0) * 60.0
        if (marks <= 0 || writing <= 0.0) return 0.0
        val done = (elapsedSec - readingMin * 60).coerceAtLeast(0)
        return (done / writing).coerceAtMost(1.0) * marks
    }

    /** The times when you should be at 25%, 50%, 75% and 100% of the marks. */
    fun checkpoints(totalMin: Int, marks: Int, readingMin: Int, steps: List<Int> = listOf(25, 50, 75)): List<Checkpoint> {
        val writing = (totalMin - readingMin).coerceAtLeast(0) * 60
        return steps.map { p ->
            Checkpoint(p, (marks * p / 100.0).roundToInt(), readingMin * 60 + (writing * p / 100.0).roundToInt())
        }
    }

    fun percent(score: Int, outOf: Int): Int = if (outOf <= 0) 0 else (100.0 * score / outOf).roundToInt().coerceIn(0, 100)

    /** "1:05:09" or "5:09". */
    fun clock(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s % 3600 / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    // ---- Pure functions: history ----

    /** The attempts of one exam, newest last. Bad or missing JSON gives an empty list. */
    fun parse(json: String, examId: String): List<Attempt> = runCatching {
        val arr = JSONObject(json).optJSONArray(examId) ?: return@runCatching emptyList()
        (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val outOf = o.optInt("o", 0)
            if (outOf <= 0) return@mapNotNull null
            Attempt(o.optString("d", ""), o.optInt("m", 0), o.optInt("s", 0).coerceIn(0, outOf), outOf)
        }
    }.getOrDefault(emptyList())

    /** Adds an attempt at the end. Only the last [MAX_ATTEMPTS] stay. An attempt with no marks changes nothing. */
    fun add(json: String, examId: String, a: Attempt): String {
        if (a.outOf <= 0) return json
        val all = runCatching { JSONObject(json) }.getOrDefault(JSONObject())
        val list = (parse(json, examId) + a.copy(score = a.score.coerceIn(0, a.outOf))).takeLast(MAX_ATTEMPTS)
        all.put(examId, JSONArray().also { arr ->
            list.forEach { arr.put(JSONObject().put("d", it.date).put("m", it.minutes).put("s", it.score).put("o", it.outOf)) }
        })
        return all.toString()
    }

    // ---- With the settings ----

    private val s get() = App.settings
    fun history(examId: String): List<Attempt> = parse(s.papers, examId)
    fun save(examId: String, a: Attempt) { s.papers = add(s.papers, examId, a) }
}
