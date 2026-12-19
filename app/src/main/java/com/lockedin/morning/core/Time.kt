package com.lockedin.morning.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters

/** Dates are stored as "yyyy-MM-dd" in the phone's time zone. */
object Time {
    private val ISO = DateTimeFormatter.ISO_LOCAL_DATE

    fun now(): Long = System.currentTimeMillis()
    fun zone(): ZoneId = ZoneId.systemDefault()
    fun todayDate(): LocalDate = LocalDate.now(zone())
    fun today(): String = todayDate().format(ISO)
    fun dayOf(ms: Long): String = Instant.ofEpochMilli(ms).atZone(zone()).toLocalDate().format(ISO)
    fun parse(day: String): LocalDate? = try { LocalDate.parse(day, ISO) } catch (_: Exception) { null }
    fun format(d: LocalDate): String = d.format(ISO)
    fun daysAgo(n: Long): String = format(todayDate().minusDays(n))

    /** Monday of the week [weeksAgo] weeks back. */
    fun weekStart(weeksAgo: Long = 0): LocalDate =
        todayDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(weeksAgo)

    fun minuteOfDay(): Int {
        val t = java.time.LocalTime.now(zone())
        return t.hour * 60 + t.minute
    }

    fun hour(): Int = java.time.LocalTime.now(zone()).hour

    fun isWeekend(): Boolean = todayDate().dayOfWeek.let { it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY }

    /** "1:05:09" or "5:09". */
    fun clock(sec: Int): String {
        val s = sec.coerceAtLeast(0)
        val h = s / 3600
        val m = (s % 3600) / 60
        val r = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, r) else "%d:%02d".format(m, r)
    }

    /** "45m", "1h 20m". */
    fun hm(sec: Long): String {
        val m = (sec / 60).toInt()
        return when {
            m < 60 -> "${m}m"
            m % 60 == 0 -> "${m / 60}h"
            else -> "${m / 60}h ${m % 60}m"
        }
    }

    /** "6:30am" from minutes after midnight (wraps cleanly past midnight or below 0). */
    fun hhmm(min: Int): String {
        val d = ((min % 1440) + 1440) % 1440
        val h = d / 60
        val m = d % 60
        val ampm = if (h < 12) "am" else "pm"
        val h12 = if (h % 12 == 0) 12 else h % 12
        return if (m == 0) "$h12$ampm" else "%d:%02d%s".format(h12, m, ampm)
    }
}
