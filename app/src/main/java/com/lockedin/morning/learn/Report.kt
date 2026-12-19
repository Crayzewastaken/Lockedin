package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.guard.Guard
import java.time.LocalDate
import kotlin.math.roundToInt

/** The weekly report: the last 7 days compared with the 7 days before. */
object Report {
    /** About how long one review card takes, to count review time as learning. */
    private const val SEC_PER_REVIEW = 10

    data class Totals(
        val learnSec: Int, val watchSec: Int, val reviews: Int, val lessons: Int, val focusMin: Int,
        val distractSec: Int, val backOuts: Int, val gateOpens: Int, val xp: Int, val activeDays: Int,
    )

    data class Day(val date: LocalDate, val learnSec: Int, val distractSec: Int, val xp: Int)
    data class AppUse(val name: String, val sec: Int, val opens: Int)

    data class Week(
        val now: Totals,
        val before: Totals,
        val days: List<Day>,
        val apps: List<AppUse>,
        val reasons: List<Pair<String, Int>>,
        val best: Day?,
        val triggers: Triggers.Summary = Triggers.of(emptyList(), java.time.ZoneOffset.UTC),
    )

    private fun totals(list: List<DayStat>) = Totals(
        learnSec = list.sumOf { it.watchSec + it.reviews * SEC_PER_REVIEW },
        watchSec = list.sumOf { it.watchSec }, reviews = list.sumOf { it.reviews }, lessons = list.sumOf { it.lessons },
        focusMin = list.sumOf { it.focusMin }, distractSec = list.sumOf { it.distractSec }, backOuts = list.sumOf { it.backOuts },
        gateOpens = list.sumOf { it.gateOpens }, xp = list.sumOf { it.xp }, activeDays = list.count { Progress.isGood(it) },
    )

    suspend fun build(): Week {
        val today = Time.todayDate()
        val from = Time.format(today.minusDays(13))
        val split = Time.format(today.minusDays(6))
        val all = App.db.days().sinceNow(from)
        val now = all.filter { it.day >= split }
        val before = all.filter { it.day < split }
        val byDay = now.associateBy { it.day }
        val days = (6 downTo 0).map { n ->
            val d = today.minusDays(n.toLong())
            val s = byDay[Time.format(d)]
            Day(d, (s?.watchSec ?: 0) + (s?.reviews ?: 0) * SEC_PER_REVIEW, s?.distractSec ?: 0, s?.xp ?: 0)
        }
        val apps = App.db.appTime().sinceNow(split).groupBy { it.pkg }
            .map { (pkg, l) -> AppUse(Guard.appName(App.ctx, pkg), l.sumOf { it.sec }, l.sumOf { it.opens }) }
            .filter { it.sec > 0 || it.opens > 0 }.sortedByDescending { it.sec }.take(6)
        val since = today.minusDays(6).atStartOfDay(Time.zone()).toInstant().toEpochMilli()
        val gateEvents = App.db.events().since("gate_open", since)
        val reasons = gateEvents.map { it.text.ifBlank { "No reason" } }
            .groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key to it.value }
        return Week(totals(now), totals(before), days, apps, reasons, days.filter { it.xp > 0 }.maxByOrNull { it.xp }, Triggers.of(gateEvents, Time.zone()))
    }

    /** Percent change, or null when there is nothing to compare with. */
    fun change(now: Int, before: Int): Int? = if (before <= 0) null else ((now - before) * 100.0 / before).roundToInt()

    /** One-line summary for the Sunday notification. */
    /** A short text to share with friends. No app names. */
    fun shareText(w: Week): String = buildString {
        append("My week in Locked In\n")
        append("📚 ${Time.hm(w.now.learnSec.toLong())} learning · ${w.now.lessons} lessons\n")
        append("📱 ${Time.hm(w.now.distractSec.toLong())} distracting")
        change(w.now.distractSec, w.before.distractSec)?.let { if (it <= -5) append(" (${-it}% less)") }
        append("\n🙅 ${w.now.backOuts} back-outs · ⚡ ${w.now.xp} XP · ${w.now.activeDays}/7 good days")
    }

    fun headline(w: Week): String {
        val learn = Time.hm(w.now.learnSec.toLong())
        val scroll = Time.hm(w.now.distractSec.toLong())
        val c = change(w.now.distractSec, w.before.distractSec)
        val trend = when {
            c == null -> ""
            c <= -5 -> " That's ${-c}% less screen time than last week."
            c >= 5 -> " That's $c% more screen time than last week."
            else -> " About the same screen time as last week."
        }
        return "You learned for $learn and spent $scroll in distracting apps.$trend"
    }
}
