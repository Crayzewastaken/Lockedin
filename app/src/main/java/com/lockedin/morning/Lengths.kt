package com.lockedin.morning

/**
 * Video length. You pick a preset or set your own range (minMinutes..maxMinutes in [Prefs]).
 * Short videos are fine: set "Videos per session" to watch more than one back to back.
 */
object Lengths {
    data class Len(val label: String, val min: Int, val max: Int)

    /** Shortest and longest the app will ever look for (shorter than this is mostly Shorts / clips). */
    const val FLOOR = 3
    const val CEILING = 240

    val PRESETS = listOf(
        Len("Quick · 5–15 min", 5, 15),
        Len("Short · 15–30 min", 15, 30),
        Len("Medium · 30–60 min", 30, 60),
        Len("Classic · 30–90 min", 30, 90),
        Len("Long · 1–1.5 hours", 60, 90),
        Len("Deep dive · 1.5 hours +", 90, CEILING),
        Len("Any length · 10 min +", 10, CEILING),
    )

    fun options(@Suppress("UNUSED_PARAMETER") p: Prefs): List<Len> = PRESETS

    fun current(p: Prefs): Len {
        migrate(p)
        val min = p.minMinutes.coerceIn(FLOOR, CEILING)
        val max = p.maxMinutes.coerceIn(min, CEILING)
        return PRESETS.firstOrNull { it.min == min && it.max == max } ?: Len("Custom · ${label(min)}–${label(max)}", min, max)
    }

    fun isPreset(p: Prefs) = PRESETS.any { it.min == p.minMinutes && it.max == p.maxMinutes }

    fun set(p: Prefs, l: Len) = setRange(p, l.min, l.max)

    fun setRange(p: Prefs, min: Int, max: Int) {
        val lo = min.coerceIn(FLOOR, CEILING)
        val hi = max.coerceIn(lo, CEILING)
        // Crossing the 20-minute line changes which YouTube searches we run, so rebuild the list.
        if ((p.minMinutes < 20) != (lo < 20) || (p.maxMinutes > 20) != (hi > 20)) p.poolFetchedAt = 0L
        p.minMinutes = lo
        p.maxMinutes = hi
        p.pickMinSec = lo * 60
        p.pickMaxSec = hi * 60
    }

    /** Older versions kept the morning choice in pickMinSec/pickMaxSec. Adopt it once. */
    private fun migrate(p: Prefs) {
        if (p.sp.getBoolean("lenMigrated", false)) return
        if (p.pickMinSec > 0 && p.pickMaxSec > p.pickMinSec) {
            p.minMinutes = p.pickMinSec / 60
            p.maxMinutes = p.pickMaxSec / 60
        }
        p.sp.edit().putBoolean("lenMigrated", true).apply()
    }

    fun label(min: Int): String = when {
        min >= CEILING -> "4h"
        min < 60 -> "${min}m"
        min % 60 == 0 -> "${min / 60}h"
        else -> "${min / 60}h${min % 60}"
    }

    /** Fewer quiz questions for short videos (about one per 4 minutes, at least 3). */
    fun quizQuestionsFor(p: Prefs, videoSec: Int): Int {
        val byLength = (videoSec / 240).coerceAtLeast(3)
        return minOf(p.quizQuestions.coerceIn(3, 20), byLength)
    }
}
