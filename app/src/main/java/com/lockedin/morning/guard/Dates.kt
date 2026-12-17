package com.lockedin.morning.guard

import android.content.Context
import com.lockedin.morning.App
import com.lockedin.morning.core.ReminderWorker
import com.lockedin.morning.core.Social
import com.lockedin.morning.core.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * A fixed time each week to study with a friend. The phone keeps a copy, so the notice also comes with no internet.
 * The time is in the zone of the person who asked. A friend in another country gets the same moment.
 */
object Dates {
    const val ID = 28
    /** The notice and the card stay for this long after the time. */
    private const val LATE_MIN = 60

    private val l get() = App.lock
    val list by lazy { MutableStateFlow(Social.unpackDates(l.studyDates)) }

    private fun zone(d: Social.StudyDate): ZoneId = try { ZoneId.of(d.tz) } catch (_: Exception) { Time.zone() }

    /** The day of the plan on which it is time now, or null. A time just before midnight can still be due after it. */
    fun due(d: Social.StudyDate, now: Instant): LocalDate? {
        if (!d.accepted) return null
        val z = zone(d)
        val today = now.atZone(z).toLocalDate()
        return listOf(today, today.minusDays(1)).firstOrNull { day ->
            val min = java.time.Duration.between(day.atStartOfDay().plusMinutes(d.atMin.toLong()).atZone(z).toInstant(), now).seconds
            min in 0 until LATE_MIN * 60L && (d.days and (1 shl (day.dayOfWeek.value - 1))) != 0 && d.meLast.orEmpty() < Time.format(day)
        }
    }
    fun dueNow() = Instant.ofEpochMilli(Time.now()).let { n -> list.value.filter { due(it, n) != null } }

    /** The days and the time on this phone's clock. */
    fun local(d: Social.StudyDate, now: Instant, here: ZoneId): Pair<Int, Int> {
        val z = zone(d)
        val day = now.atZone(z).toLocalDate()
        val t = day.atStartOfDay().plusMinutes(d.atMin.toLong()).atZone(z).withZoneSameInstant(here)
        val shift = java.time.temporal.ChronoUnit.DAYS.between(day, t.toLocalDate()).toInt()
        val days = (0..6).filter { (d.days and (1 shl it)) != 0 }.fold(0) { m, i -> m or (1 shl ((i + shift + 7) % 7)) }
        return days to t.hour * 60 + t.minute
    }
    fun label(d: Social.StudyDate): String = local(d, Instant.ofEpochMilli(Time.now()), Time.zone()).let { (days, min) -> "${Schedules.daysLabel(days)} at ${Time.hhmm(min)}" }

    fun set(all: List<Social.StudyDate>) {
        // A day that the server does not have yet still counts here.
        val mine = marks().groupBy({ it.first }, { it.second }).mapValues { it.value.max() }
        val new = all.map { d -> mine[d.id]?.let { if (it > d.meLast.orEmpty()) d.copy(meLast = it) else d } ?: d }
        if (new == list.value) return
        list.value = new
        l.studyDates = Social.packDates(new)
    }

    // ------------------------------------------------------------------ days that I did

    private fun marks() = l.dateMarks.split(",").filter { ":" in it }.map { it.substringBefore(':').toLong() to it.substringAfter(':') }

    /** A study session is finished: it counts for each plan of today that is not longer than what I studied today. Any time of the day is good. */
    fun studied(daySec: Int) {
        val now = Instant.ofEpochMilli(Time.now())
        val new = list.value.filter { it.accepted && daySec >= it.sec }.mapNotNull { d ->
            val day = due(d, now) ?: now.atZone(zone(d)).toLocalDate().takeIf { (d.days and (1 shl (it.dayOfWeek.value - 1))) != 0 }
            day?.let { d.id to Time.format(it) }
        }
        if (new.isEmpty()) return
        l.dateMarks = (marks() + new).distinct().takeLast(30).joinToString(",") { "${it.first}:${it.second}" }
        set(list.value)
        App.scope.launch(Dispatchers.IO) { try { send() } catch (_: Exception) {} }
    }

    /** Sends the days that the server does not have. Days that are too old are dropped by the server. */
    fun send() {
        for (m in marks()) {
            Social.dateDone(m.first, m.second)
            synchronized(this) { l.dateMarks = marks().filter { it != m }.joinToString(",") { "${it.first}:${it.second}" } }
        }
    }

    // ------------------------------------------------------------------ the notice

    private var last = 0L
    /** The guard service calls this every second. */
    fun tick(ctx: Context) {
        val t = android.os.SystemClock.elapsedRealtime()
        if (t - last < 10_000 || list.value.isEmpty()) return
        last = t
        if (!Social.on || Study.on() || App.settings.isPaused() || Guard.lessonHolding() || Morning.holding() || Night.holding()) return
        val now = Instant.ofEpochMilli(Time.now())
        for (d in list.value) {
            val day = due(d, now) ?: continue
            if (!Together.fresh("t${d.id}:$day")) continue
            ReminderWorker.notify(ctx, "📖 Time to study with ${d.emoji} ${d.name}", "${d.sec / 60} min. Tap to start.", open = "study", id = ID, loud = true)
        }
    }
}
