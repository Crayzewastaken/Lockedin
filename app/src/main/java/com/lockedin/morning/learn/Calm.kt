package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.ceil

/**
 * Calm: breathing patterns and a daily stress check-in for exam season.
 * The check-ins stay on the phone. Nothing here goes to the network.
 */
object Calm {
    enum class Phase { In, Hold, Out, HoldOut }

    /** [beats] = seconds for in, hold, out, hold. A beat of 0 is skipped. */
    data class Pattern(val name: String, val about: String, val beats: List<Int>) {
        val cycleSec get() = beats.sum()
    }

    val PATTERNS = listOf(
        Pattern("Box", "For focus. In for 4, hold 4, out for 4, hold 4.", listOf(4, 4, 4, 4)),
        Pattern("4-7-8", "For a slow end to the day. In for 4, hold 7, out for 8.", listOf(4, 7, 8, 0)),
        Pattern("Slow", "To settle down. In for 5, out for 5.", listOf(5, 0, 5, 0)),
    )
    val LENGTHS = listOf(1, 3, 5)

    /** [progress] is 0..1 in the phase. [left] = whole seconds left in the phase. */
    data class Tick(val phase: Phase, val progress: Float, val cycle: Int, val left: Int)

    fun phaseAt(pattern: Pattern, elapsedMs: Long): Tick {
        val cycleMs = pattern.cycleSec * 1000L
        if (cycleMs <= 0) return Tick(Phase.In, 0f, 0, 0)
        val e = elapsedMs.coerceAtLeast(0)
        val cycle = (e / cycleMs).toInt()
        var r = e % cycleMs
        val phases = Phase.values()
        for (i in 0..3) {
            val ms = pattern.beats[i] * 1000L
            if (ms == 0L) continue
            if (r < ms) return Tick(phases[i], r.toFloat() / ms, cycle, ceil((ms - r) / 1000.0).toInt())
            r -= ms
        }
        return Tick(Phase.In, 0f, cycle + 1, pattern.beats.first { it > 0 })
    }

    /** The size of the circle, 0.5 when empty and 1 when full. */
    fun sizeAt(t: Tick): Float = when (t.phase) {
        Phase.In -> 0.5f + 0.5f * t.progress
        Phase.Hold -> 1f
        Phase.Out -> 1f - 0.5f * t.progress
        Phase.HoldOut -> 0.5f
    }

    /** A session ends after whole breaths: the first full cycle at or after the chosen minutes. */
    fun sessionMs(pattern: Pattern, minutes: Int): Long {
        val cycleMs = pattern.cycleSec * 1000L
        if (cycleMs <= 0) return minutes * 60_000L
        val want = minutes * 60_000L
        return (want + cycleMs - 1) / cycleMs * cycleMs
    }

    // ------------------------------------------------------------------ stress check-in

    const val KEEP_DAYS = 60

    /** Day (yyyy-MM-dd) to level 1..5. Bad JSON gives an empty map. */
    fun parse(json: String): Map<String, Int> = try {
        val o = JSONObject(json)
        val m = sortedMapOf<String, Int>()
        for (k in o.keys()) { val v = o.optInt(k, 0); if (v in 1..5 && Time.parse(k) != null) m[k] = v }
        m
    } catch (_: Exception) { emptyMap() }

    /** One value for each day: a new value for the same day replaces the old one. Keeps the last 60 days. */
    fun put(json: String, day: String, level: Int): String {
        val m = parse(json).toSortedMap()
        if (level in 1..5 && Time.parse(day) != null) m[day] = level
        val o = JSONObject()
        m.entries.toList().takeLast(KEEP_DAYS).forEach { o.put(it.key, it.value) }
        return o.toString()
    }

    /** The levels of the last [n] days up to [today], oldest first. A day with no check-in is null. */
    fun last(json: String, today: LocalDate, n: Int = 14): List<Int?> {
        val m = parse(json)
        return (n - 1 downTo 0).map { m[Time.format(today.minusDays(it.toLong()))] }
    }

    /** True when an exam is 14 days away or less (or today), and there is no check-in today. */
    fun due(today: LocalDate, exams: List<Exams.Exam>, doneToday: Boolean): Boolean =
        !doneToday && exams.any { it.daysLeft(today) in 0..14 }

    // ------------------------------------------------------------------ storage

    private val s get() = App.settings

    fun all(): Map<String, Int> = parse(s.stress)
    fun today(): Int? = all()[Time.today()]
    fun save(level: Int) { s.stress = put(s.stress, Time.today(), level) }
}
