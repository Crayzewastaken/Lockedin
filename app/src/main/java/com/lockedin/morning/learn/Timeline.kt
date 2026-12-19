package com.lockedin.morning.learn

import com.lockedin.morning.core.Time
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Data for a shareable study timeline (image or text) that you can send to a friend.
 * Everything is computed on the phone from the exams and week plan you pass in.
 */
object Timeline {
    private val DATE_FMT = DateTimeFormatter.ofPattern("d MMM")

    data class Bar(
        val id: String,
        val title: String,
        val dayLabel: String,
        val daysLeft: Int,
        val done: Int,
        val total: Int,
        val startAt: Float,
        val endAt: Float,
        val fraction: Float,
    )

    data class DayPlan(
        val shortDay: String,
        val dateNum: Int,
        val minutes: Int,
        val labels: List<String>,
    )

    data class Summary(
        val heading: String,
        val dateLabel: String,
        val bars: List<Bar>,
        val todayAt: Float,
        val week: List<DayPlan>,
        val chaptersDone: Int,
        val chaptersTotal: Int,
        val weekStudyMin: Int,
        val closeExamIds: Set<String>,
    )

    fun build(
        exams: List<Exams.Exam>,
        weekDays: List<Week.Day>,
        today: LocalDate,
        weekStudyMin: Int,
        name: String = "",
    ): Summary {
        val upcoming = exams.filter { !it.past(today) }.sortedBy { it.day }
        val cleanName = name.trim()
        val heading = if (cleanName.isEmpty()) "Study timeline" else "$cleanName’s study timeline"
        val dateLabel = today.format(DateTimeFormatter.ofPattern("d MMMM"))

        val week = weekDays.map { d ->
            val mins = d.blocks.sumOf { (it.end - it.start).coerceAtLeast(0) }
            val labels = d.blocks.map { it.title.substringBefore(':').trim() }.distinct()
            DayPlan(
                shortDay = d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(3),
                dateNum = d.date.dayOfMonth,
                minutes = mins,
                labels = labels,
            )
        }

        if (upcoming.isEmpty()) {
            return Summary(heading, dateLabel, emptyList(), 0.5f, week, 0, 0, weekStudyMin.coerceAtLeast(0), emptySet())
        }

        val first = minOf(today, upcoming.minOf { Time.parse(it.created)?.coerceAtMost(it.day) ?: today })
        val last = maxOf(today, upcoming.maxOf { it.day })
        val span = ChronoUnit.DAYS.between(first, last).coerceAtLeast(1).toFloat()
        fun at(d: LocalDate) = (ChronoUnit.DAYS.between(first, d) / span).coerceIn(0f, 1f)

        val close = upcoming.zipWithNext()
            .filter { (a, b) -> ChronoUnit.DAYS.between(a.day, b.day) <= 3 }
            .flatMap { listOf(it.first.id, it.second.id) }
            .toSet()

        val bars = upcoming.map { e ->
            val done = e.chapters.size - e.open.size
            val total = e.chapters.size
            val start = (Time.parse(e.created)?.coerceAtMost(e.day) ?: today)
            Bar(
                id = e.id,
                title = e.title,
                dayLabel = e.day.format(DATE_FMT),
                daysLeft = e.daysLeft(today),
                done = done,
                total = total,
                startAt = at(start),
                endAt = at(e.day),
                fraction = e.fraction,
            )
        }

        return Summary(
            heading = heading,
            dateLabel = dateLabel,
            bars = bars,
            todayAt = at(today),
            week = week,
            chaptersDone = bars.sumOf { it.done },
            chaptersTotal = bars.sumOf { it.total },
            weekStudyMin = weekStudyMin.coerceAtLeast(0),
            closeExamIds = close,
        )
    }

    /** Formats minutes compactly: "45m", "2h", "1h 30m". */
    fun shortDuration(min: Int): String = when {
        min <= 0 -> "0m"
        min < 60 -> "${min}m"
        min % 60 == 0 -> "${min / 60}h"
        else -> "${min / 60}h ${min % 60}m"
    }

    /** Clean plain-text version to paste into a group chat with friends. */
    fun plainText(s: Summary, showDetails: Boolean): String = buildString {
        append("${s.heading} (${s.dateLabel})\n")
        for (b in s.bars) {
            append("• ${b.title} — ${Exams.inDays(b.daysLeft)} (${b.dayLabel})")
            if (showDetails && b.total > 0) append(" · ${b.done}/${b.total} chapters")
            append('\n')
        }
        val activeDays = s.week.filter { it.minutes > 0 }
        if (activeDays.isNotEmpty()) {
            append("This week: ")
            append(activeDays.joinToString(", ") { "${it.shortDay} ${shortDuration(it.minutes)}" })
            append('\n')
        }
        if (showDetails) {
            val parts = buildList {
                if (s.chaptersTotal > 0) add("${s.chaptersDone} of ${s.chaptersTotal} chapters done")
                if (s.weekStudyMin > 0) add("${shortDuration(s.weekStudyMin)} studied in 7 days")
            }
            if (parts.isNotEmpty()) append(parts.joinToString(" · ")).append('\n')
        }
    }.trimEnd()
}
