package com.lockedin.morning.learn

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * FSRS-6 spaced repetition (Free Spaced Repetition Scheduler, the algorithm modern Anki uses).
 * Formulas follow the open-spaced-repetition reference (MIT). Default parameters are the
 * published FSRS-6 defaults. Each card keeps a stability S (days until recall drops to 90%)
 * and a difficulty D (1–10).
 */
object Fsrs {
    const val AGAIN = 1
    const val HARD = 2
    const val GOOD = 3
    const val EASY = 4

    const val NEW = 0
    const val LEARNING = 1
    const val REVIEW = 2
    const val RELEARNING = 3

    private const val DAY_MS = 86_400_000.0
    private const val MIN_S = 0.001
    private const val MAX_INTERVAL_DAYS = 3650

    val W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )

    data class Memory(val stability: Double, val difficulty: Double, val state: Int, val reps: Int, val lapses: Int, val lastReview: Long)
    data class Result(val memory: Memory, val due: Long, val intervalDays: Double, val elapsedDays: Double)

    private val decay get() = -W[20]
    private val factor get() = 0.9.pow(1.0 / decay) - 1.0

    /** Chance (0–1) you still remember it [days] days after the last review. */
    fun retrievability(days: Double, s: Double): Double =
        if (s <= 0) 0.0 else (1.0 + factor * max(0.0, days) / s).pow(decay)

    fun intervalDays(s: Double, retention: Double): Double =
        (s / factor * (retention.pow(1.0 / decay) - 1.0)).coerceIn(1.0, MAX_INTERVAL_DAYS.toDouble())

    private fun initS(g: Int) = max(W[g - 1], 0.1)
    private fun initD(g: Int) = (W[4] - exp(W[5] * (g - 1)) + 1).coerceIn(1.0, 10.0)

    private fun nextD(d: Double, g: Int): Double {
        val delta = -W[6] * (g - 3)
        val damped = d + delta * (10 - d) / 9
        val reverted = W[7] * initD(EASY) + (1 - W[7]) * damped
        return reverted.coerceIn(1.0, 10.0)
    }

    private fun recallS(d: Double, s: Double, r: Double, g: Int): Double {
        val hard = if (g == HARD) W[15] else 1.0
        val easy = if (g == EASY) W[16] else 1.0
        return s * (1 + exp(W[8]) * (11 - d) * s.pow(-W[9]) * (exp((1 - r) * W[10]) - 1) * hard * easy)
    }

    private fun forgetS(d: Double, s: Double, r: Double): Double {
        val f = W[11] * d.pow(-W[12]) * ((s + 1).pow(W[13]) - 1) * exp((1 - r) * W[14])
        return min(f, s / exp(W[17] * W[18]))
    }

    /** Same-day review (learning steps). */
    private fun shortTermS(s: Double, g: Int): Double {
        val inc = exp(W[17] * (g - 3 + W[18])) * s.pow(-W[19])
        return s * if (g >= GOOD) max(inc, 1.0) else inc
    }

    /**
     * Apply one answer. [retention] is the target recall chance (0.9 = 90%).
     * Again on a new or failed card comes back in 10 minutes; Hard in 30 minutes while learning.
     */
    fun review(m: Memory, g: Int, now: Long, retention: Double = 0.9): Result {
        val elapsed = if (m.lastReview > 0) max(0.0, (now - m.lastReview) / DAY_MS) else 0.0
        val s: Double
        val d: Double
        var state: Int
        var lapses = m.lapses
        if (m.state == NEW || m.stability <= 0) {
            s = initS(g)
            d = initD(g)
            state = if (g <= HARD) LEARNING else REVIEW
        } else if (elapsed < 1.0) {
            s = max(MIN_S, shortTermS(m.stability, g))
            d = nextD(m.difficulty, g)
            state = if (g == AGAIN) (if (m.state == REVIEW) RELEARNING else m.state) else if (g >= GOOD) REVIEW else m.state
            if (g == AGAIN && m.state == REVIEW) lapses++
        } else {
            val r = retrievability(elapsed, m.stability)
            d = nextD(m.difficulty, g)
            s = max(MIN_S, if (g == AGAIN) forgetS(m.difficulty, m.stability, r) else recallS(m.difficulty, m.stability, r, g))
            state = if (g == AGAIN) RELEARNING else REVIEW
            if (g == AGAIN) lapses++
        }
        val dueMs: Long
        val ivl: Double
        when {
            g == AGAIN -> { ivl = 10.0 / 1440; dueMs = now + 10 * 60_000L }
            g == HARD && state != REVIEW -> { ivl = 30.0 / 1440; dueMs = now + 30 * 60_000L }
            else -> {
                ivl = intervalDays(s, retention).roundToInt().toDouble().coerceAtLeast(1.0)
                dueMs = now + (ivl * DAY_MS).toLong()
                state = REVIEW
            }
        }
        return Result(Memory(s, d, state, m.reps + 1, lapses, now), dueMs, ivl, elapsed)
    }

    /** Short label for the button: "10m", "3d", "2mo". */
    fun label(days: Double): String = when {
        days < 1.0 / 24 -> "${(days * 1440).roundToInt()}m"
        days < 1.0 -> "${(days * 24).roundToInt()}h"
        days < 30 -> "${days.roundToInt()}d"
        days < 365 -> "${(days / 30).roundToInt()}mo"
        else -> "%.1fy".format(days / 365)
    }
}
