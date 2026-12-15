package com.lockedin.morning.guard

import kotlin.math.abs

/**
 * Counts steps from the motion sensor. It needs no permission. A step is a bump in the force on the phone, and it
 * counts only in a walking rhythm: at least [RUN] bumps in a row, 0.3 to 1.2 seconds apart and evenly spaced.
 */
class Steps {
    var count = 0
        private set
    private var mean = 9.81
    private var smooth = 0.0
    private var up = false
    private var last = 0L
    private var lastGap = 0L
    private var run = 0
    private var raw = 0L
    private var fast = 0

    /** [force] = length of the acceleration vector in m/s², with gravity. [t] in ms. Returns the total. */
    fun feed(force: Double, t: Long): Int {
        mean += (force - mean) * 0.02
        smooth += (force - mean - smooth) * 0.35
        if (!up && smooth > HIGH) {
            up = true
            // Shaking: many bumps in a row that are too fast for steps. One fast bump is only the foot that rolls.
            fast = if (t - raw < MIN_GAP) fast + 1 else 0
            raw = t
            if (fast >= 2) { run = 0; last = 0L; lastGap = 0L; return count }
            val gap = t - last
            if (last != 0L && gap < MIN_GAP) return count
            val even = lastGap == 0L || abs(gap - lastGap) < lastGap * 0.5
            if (last != 0L && gap <= MAX_GAP && even) {
                lastGap = gap
                run++
                if (run == RUN) count += RUN else if (run > RUN) count++
            } else { run = 1; lastGap = 0L }
            last = t
        } else if (up && smooth < LOW) up = false
        return count
    }

    companion object {
        private const val HIGH = 0.9
        private const val LOW = 0.2
        private const val MIN_GAP = 300L
        private const val MAX_GAP = 1200L
        const val RUN = 5
        const val GOAL = 30
    }
}
