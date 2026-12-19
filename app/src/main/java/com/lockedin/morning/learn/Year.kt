package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.data.StudySession
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Your year in the app, for a picture that you can share. All of it comes from this phone. */
object Year {
    data class Fact(val value: String, val label: String)
    /** [days]: how active each day of the year was, 0..1. */
    data class Sum(val year: Int, val days: List<Float>, val active: Int, val streak: Int, val facts: List<Fact>, val subject: Pair<String, Int>?, val month: String?)

    /** In these weeks, Today shows it. In January it is about the year that just ended. */
    fun season(d: LocalDate): Int? = when { d.monthValue == 12 && d.dayOfMonth >= 10 -> d.year; d.monthValue == 1 && d.dayOfMonth <= 15 -> d.year - 1; else -> null }

    fun sum(year: Int, stats: List<DayStat>, study: List<StudySession>): Sum {
        val first = LocalDate.of(year, 1, 1)
        val len = first.lengthOfYear()
        val by = stats.filter { it.day.startsWith("$year-") }.associateBy { it.day }
        val xp = (0 until len).map { by[Time.format(first.plusDays(it.toLong()))]?.xp ?: 0 }
        // One very busy day must not make all other days look empty.
        val top = xp.filter { it > 0 }.sorted().let { if (it.isEmpty()) 1 else it[((it.size - 1) * 9 / 10).coerceIn(0, it.lastIndex)] }.coerceAtLeast(1)
        var best = 0; var run = 0
        for (i in 0 until len) {
            val s = by[Time.format(first.plusDays(i.toLong()))]
            if (Progress.isGood(s)) { run++; best = maxOf(best, run) } else if (s?.frozen != true) run = 0
        }
        val l = by.values
        val mins = l.sumOf { it.focusMin } + l.sumOf { it.watchSec } / 60
        fun n(v: Int) = "%,d".format(java.util.Locale.getDefault(), v)
        val facts = listOf(
            mins to Fact(if (mins < 120) "$mins min" else "${n(mins / 60)} h", "of learning and focus"),
            l.sumOf { it.reviews }.let { it to Fact(n(it), "cards reviewed") },
            l.sumOf { it.lessons }.let { it to Fact(n(it), if (it == 1) "lesson" else "lessons") },
            l.sumOf { it.backOuts }.let { it to Fact(n(it), if (it == 1) "time I closed a distraction" else "times I closed a distraction") },
            l.sumOf { it.xp }.let { it to Fact(n(it), "XP") },
        ).filter { it.first > 0 }.map { it.second }.take(4)
        val subject = study.filter { it.day.startsWith("$year-") }.groupBy { Subjects.of(it.subject) }.mapValues { (_, v) -> v.sumOf { it.sec } / 60 }.maxByOrNull { it.value }?.takeIf { it.value >= 10 }?.toPair()
        val month = l.groupBy { it.day.substring(5, 7).toInt() }.mapValues { (_, v) -> v.sumOf { it.xp } }.filter { it.value > 0 }
            .takeIf { it.size > 1 }?.maxByOrNull { it.value }?.key?.let { java.time.Month.of(it).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE, java.util.Locale.getDefault()) }
        return Sum(year, xp.map { (it / top.toFloat()).coerceIn(0f, 1f) }, xp.count { it > 0 }, best, facts, subject, month)
    }

    suspend fun load(year: Int): Sum = withContext(Dispatchers.IO) { sum(year, App.db.days().sinceNow("$year-01-01"), App.db.study().inYear("$year-%")) }
    /** Years with data, newest first. */
    suspend fun years(): List<Int> = withContext(Dispatchers.IO) { App.db.days().sinceNow("2000").filter { it.xp > 0 }.mapNotNull { it.day.take(4).toIntOrNull() }.distinct().sortedDescending() }
}
