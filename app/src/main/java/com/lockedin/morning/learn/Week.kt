package com.lockedin.morning.learn

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * The next 7 days of study. Each day takes the free time between your classes and gives it to your exams, the most
 * urgent first. The plan is pure: it only reads what you pass in. It can also be written as an iCalendar file.
 */
object Week {
    /** One block of study. [key] = the exam key, for the colour. Minutes of the day. */
    data class Slot(val start: Int, val end: Int, val title: String, val key: String)
    data class Day(val date: LocalDate, val classes: List<Timetable.Lesson>, val blocks: List<Slot>)

    /** The hours that the grid shows. */
    const val FROM = 7 * 60
    const val TO = 22 * 60

    private const val DAYS = 7

    /** Minutes that an exam asks for on one day, by how near it is and how many chapters are left. */
    fun want(daysLeft: Int, open: Int): Int {
        val base = if (open == 0) 20 else if (daysLeft <= 3) 60 else if (daysLeft <= 7) 45 else 30
        return base + if (open >= 6 && daysLeft <= 14) 15 else 0
    }

    /**
     * 7 days from [today]. [from] and [to]: the study hours. [most]: the most minutes of study in one day. [nowMin]: the
     * minute of today, so that today has no block in the past. An exam gets no block on its own day or later.
     */
    fun days(today: LocalDate, classes: List<Timetable.Lesson>, exams: List<Exams.Exam>, from: Int = 16 * 60, to: Int = 21 * 60, most: Int = 120, nowMin: Int = 0): List<Day> {
        val live = exams.filter { it.daysLeft(today) in 1..60 }
        // The chapters that are left for each exam, handed out one day after the other.
        val taken = live.associate { it.id to 0 }.toMutableMap()
        return (0 until DAYS).map { i ->
            val date = today.plusDays(i.toLong())
            val dow = date.dayOfWeek.value - 1
            val mine = classes.filter { it.on(dow) }.sortedBy { it.start }
            val needs = mutableListOf<Timetable.Need>()
            val order = live.filter { it.daysLeft(date) >= 1 }
                .sortedWith(compareBy({ it.daysLeft(date) }, { -it.open.size }, { it.id }))
            for (e in order) {
                val n = e.daysLeft(date)
                val open = e.open
                val used = taken.getValue(e.id)
                val left = open.size - used
                val count = if (left <= 0) 0 else if (i == 0) e.todo(date).size.coerceAtMost(left) else (left + e.learnDays(date) - 1) / e.learnDays(date)
                val chosen = open.drop(used).take(count)
                taken[e.id] = used + count
                val what = when {
                    chosen.isEmpty() -> "review"
                    chosen.size == 1 -> chosen[0].name
                    else -> "${chosen[0].name}, ${chosen[1].name}" + if (chosen.size > 2) " +${chosen.size - 2}" else ""
                }
                needs.add(Timetable.Need(e.key, "${e.title}: $what", up5(want(n, left.coerceAtLeast(0))), "Exam in $n days"))
            }
            val start = if (i == 0) maxOf(from, up5(nowMin)) else from
            val plan = Timetable.fit(needs, start, to, mine.map { it.start to it.end }, most)
            Day(date, mine, plan.blocks.sortedBy { it.start }.map { Slot(it.start, it.end, it.need.name, it.need.key) })
        }
    }

    private fun up5(n: Int) = (n + 4) / 5 * 5

    // ------------------------------------------------------------------ the calendar file

    private val STAMP = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

    /** Text in a calendar file: a backslash, a comma, a semicolon and a new line need a backslash. */
    fun escape(t: String) = t.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\r\n", "\\n").replace("\n", "\\n").replace("\r", "\\n")

    /** Lines are at most 75 bytes. A longer line goes on after CRLF and a space. */
    private fun fold(line: String): String {
        val out = StringBuilder()
        var bytes = 0
        var i = 0
        while (i < line.length) {
            val cp = line.codePointAt(i)
            val n = String(Character.toChars(cp)).toByteArray(Charsets.UTF_8).size
            if (bytes + n > 75) { out.append("\r\n "); bytes = 1 }
            out.appendCodePoint(cp); bytes += n
            i += Character.charCount(cp)
        }
        return out.toString()
    }

    fun ics(days: List<Day>, zone: ZoneId, now: Instant): String {
        val lines = mutableListOf("BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Locked In//Week plan//EN", "CALSCALE:GREGORIAN", "METHOD:PUBLISH")
        val stamp = STAMP.format(now.atOffset(ZoneOffset.UTC))
        fun utc(d: LocalDate, min: Int) = STAMP.format(d.atStartOfDay(zone).plusMinutes(min.toLong()).toInstant().atOffset(ZoneOffset.UTC))
        for (d in days) for (b in d.blocks) {
            lines += listOf("BEGIN:VEVENT", "UID:${d.date}-${b.start}-${b.key.replace(Regex("[^A-Za-z0-9]"), "")}@lockedin.week",
                "DTSTAMP:$stamp", "DTSTART:${utc(d.date, b.start)}", "DTEND:${utc(d.date, b.end)}", "SUMMARY:${escape("Study: ${b.title}")}", "END:VEVENT")
        }
        lines += "END:VCALENDAR"
        return lines.joinToString("") { fold(it) + "\r\n" }
    }

    /** Writes the file and returns a link that other apps can open. */
    fun write(ctx: Context, days: List<Day>, zone: ZoneId = ZoneId.systemDefault(), now: Instant = Instant.now()): Uri {
        val file = File(File(ctx.cacheDir, "share").apply { mkdirs() }, "week.ics")
        file.writeText(ics(days, zone, now), Charsets.UTF_8)
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
    }

    /** Shares the plan as a calendar file. */
    fun share(ctx: Context, days: List<Day>) {
        val send = Intent(Intent.ACTION_SEND).setType("text/calendar").putExtra(Intent.EXTRA_STREAM, write(ctx, days))
            .putExtra(Intent.EXTRA_SUBJECT, "Week plan").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Add to your calendar").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            // Not back into this app.
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(ctx, com.lockedin.morning.ui.main.MainActivity::class.java)))
        ctx.startActivity(chooser)
    }
}
