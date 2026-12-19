package com.lockedin.morning.learn

import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Event
import java.time.Instant
import java.time.ZoneId

/**
 * Trigger clock: groups mindful-gate opens by hour of the day to reveal when distracting urges peak.
 * Pure computation over existing gate_open events; requires no database change.
 */
object Triggers {
    const val MIN_EVENTS = 3

    data class Summary(
        /** 24 entries: count of gate opens at each local hour (0 = 12am .. 23 = 11pm). */
        val hours: List<Int>,
        val total: Int,
        val peakHour: Int?,
        val morning: Int,   // 05:00..11:59
        val afternoon: Int, // 12:00..16:59
        val evening: Int,   // 17:00..21:59
        val night: Int,     // 22:00..04:59
    ) {
        val hasEnough get() = total >= MIN_EVENTS && peakHour != null
    }

    fun of(events: List<Event>, zone: ZoneId): Summary {
        val counts = IntArray(24)
        for (e in events) {
            val h = Instant.ofEpochMilli(e.t).atZone(zone).hour
            counts[h]++
        }
        val list = counts.toList()
        val total = events.size
        val peak = if (total < MIN_EVENTS) null else counts.indices.maxByOrNull { counts[it] }
        val morning = (5..11).sumOf { counts[it] }
        val afternoon = (12..16).sumOf { counts[it] }
        val evening = (17..21).sumOf { counts[it] }
        val night = (22..23).sumOf { counts[it] } + (0..4).sumOf { counts[it] }
        return Summary(list, total, peak, morning, afternoon, evening, night)
    }

    /** Short, practical advice matched to the peak hour of day. */
    fun tip(peakHour: Int?): String = when (peakHour) {
        null -> ""
        in 22..23, in 0..4 -> "Late-night scrolling. Try Night lock or charge your phone out of reach."
        in 5..8 -> "Early urges. Try starting the Morning lock before you pick up the phone."
        in 9..16 -> "Midday drift. A short Focus block or a 2-minute walk helps break the loop."
        else -> "Evening temptation. Try a recurring schedule or 5 quick review cards instead."
    }

    /** One-line label for the peak hour: "Most tempting around 10pm". */
    fun headline(s: Summary): String =
        s.peakHour?.let { "Most tempting around ${Time.hhmm(it * 60)}" } ?: "Not enough opens yet"
}
