package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Your exam marks next to the hours that you studied for each exam. */
object Results {
    data class Point(val exam: Exams.Exam, val minutes: Int, val mark: Int)

    /** Exams with a mark, and the study minutes from the day you added the exam to the exam day. */
    suspend fun points(): List<Point> = withContext(Dispatchers.IO) {
        Exams.past().filter { it.mark in 0..100 }.map { e ->
            val from = Time.parse(e.created)?.let { if (it.isAfter(e.day)) e.day else it } ?: e.day.minusDays(30)
            val sessions = App.db.study().between(Time.format(from), Time.format(e.day))
            Point(e, sessions.filter { Exams.forSubject(it.subject)?.id == e.id }.sumOf { it.sec } / 60, e.mark)
        }.sortedBy { it.exam.date }
    }

    data class Fit(val slope: Double, val intercept: Double)

    /** A straight line through (hours, mark). Null with fewer than 3 exams, or when all have the same hours. */
    fun fit(p: List<Pair<Double, Double>>): Fit? {
        if (p.size < 3) return null
        val mx = p.sumOf { it.first } / p.size
        val my = p.sumOf { it.second } / p.size
        val sxx = p.sumOf { (it.first - mx) * (it.first - mx) }
        if (sxx < 1e-9) return null
        val slope = p.sumOf { (it.first - mx) * (it.second - my) } / sxx
        return Fit(slope, my - slope * mx)
    }

    /** One sentence about the line, in plain words. */
    fun say(points: List<Point>): String {
        if (points.isEmpty()) return "After an exam, add your mark. Then this page shows if more study gave you better marks."
        val f = fit(points.map { it.minutes / 60.0 to it.mark.toDouble() })
            ?: return "Add marks for ${3 - points.size.coerceAtMost(2)} more ${if (points.size == 2) "exam" else "exams"} to see a trend."
        val per = f.slope.roundToInt()
        return when {
            per >= 2 -> "For you, each extra hour of study went with about $per more marks."
            per <= -2 -> "Your marks did not go up with more hours. Try other ways to study: tests and cards, not only reading."
            else -> "No clear link yet between your hours and your marks."
        }
    }
}
