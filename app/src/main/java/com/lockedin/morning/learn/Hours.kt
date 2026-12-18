package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.ReviewMark
import com.lockedin.morning.data.StudySession
import com.lockedin.morning.guard.Study
import java.time.Instant
import java.time.ZoneId

/** At which hours of the day do you study well? From your study sessions and your card reviews. */
object Hours {
    const val DAYS = 60L
    private const val MIN_MINUTES = 30
    private const val MIN_REVIEWS = 15

    /** [min] = study minutes. [stops] = how often voices stopped the timer in [quiet] minutes of silent study. */
    data class Hour(val hour: Int, val min: Int, val quiet: Int, val stops: Float, val reviews: Int, val right: Int) {
        /** 0 to 1, or null when there is not enough to say. */
        val score: Float? get() {
            val recall = if (reviews >= MIN_REVIEWS) right / reviews.toFloat() else null
            // One stop in 30 minutes = 0.67, two = 0.5.
            val calm = if (quiet >= MIN_MINUTES) 1f / (1f + stops * 30f / quiet / 2f) else null
            return if (recall != null && calm != null) (recall * 2 + calm) / 3 else recall ?: calm
        }
    }

    fun of(sessions: List<StudySession>, reviews: List<ReviewMark>, zone: ZoneId): List<Hour> {
        val min = FloatArray(24); val quiet = FloatArray(24); val stops = FloatArray(24)
        val n = IntArray(24); val right = IntArray(24)
        for (x in sessions) {
            if (x.sec < 60) continue
            // [t] is the end. A session over a full hour counts in both hours.
            var at = x.t - x.sec * 1000L
            while (at < x.t) {
                val z = Instant.ofEpochMilli(at).atZone(zone)
                val end = minOf(x.t, z.withMinute(0).withSecond(0).withNano(0).plusHours(1).toInstant().toEpochMilli())
                val part = (end - at) / 60_000f
                min[z.hour] += part
                if (x.kind == Study.SILENT) { quiet[z.hour] += part; stops[z.hour] += x.stops * part / (x.sec / 60f) }
                at = end
            }
        }
        for (r in reviews) { val h = Instant.ofEpochMilli(r.t).atZone(zone).hour; n[h]++; if (r.rating > Fsrs.AGAIN) right[h]++ }
        return (0..23).map { Hour(it, Math.round(min[it]), Math.round(quiet[it]), stops[it], n[it], right[it]) }
    }

    /** The start of your best hour. Null until three different hours can be compared. */
    fun best(l: List<Hour>): Int? {
        val known = l.filter { it.score != null }
        if (known.size < 3) return null
        val top = known.maxBy { it.score!! }
        val low = known.minBy { it.score!! }
        // All the same: no hour is the best.
        return top.hour.takeIf { top.score!! - low.score!! >= 0.05f }
    }

    /** "You remember 91% at 9am, and 74% at 10pm." */
    fun say(l: List<Hour>, clock: (Int) -> String): String? {
        val b = l.getOrNull(best(l) ?: return null) ?: return null
        val w = l.filter { it.score != null }.minBy { it.score!! }
        fun pc(h: Hour) = h.right * 100 / h.reviews
        return if (b.reviews >= MIN_REVIEWS && w.reviews >= MIN_REVIEWS && pc(b) > pc(w)) "You remember ${pc(b)}% of your cards at ${clock(b.hour * 60)}, and ${pc(w)}% at ${clock(w.hour * 60)}."
        else "At ${clock(b.hour * 60)}, voices stop your study the least."
    }

    suspend fun load(): List<Hour> {
        val from = Time.todayDate().minusDays(DAYS).atStartOfDay(Time.zone()).toInstant().toEpochMilli()
        return of(App.db.study().recent().filter { it.t >= from }, App.db.reviews().marks(from), Time.zone())
    }

    /** The best hour for the study plan, made again once a day. */
    suspend fun refresh() {
        val b = best(load())
        App.settings.bestHour = b ?: -1
    }
}
