package com.lockedin.morning

import android.content.Context
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * The game layer, kept simple (Duolingo-style):
 *  - XP: 1 per minute watched, plus points for quizzes and check-ins.
 *  - Levels: each level needs 100 XP more than the one before (100, 300, 600, 1000, …).
 *  - Streak: days in a row with a finished session (passed quiz or written summary).
 *  - Streak freezes: you earn one every 7 streak days (max 2). A missed day uses one
 *    automatically, so one bad day (or an emergency exit) doesn't wipe out your streak.
 */
object Progress {
    const val MAX_FREEZES = 2
    private const val DAY_MS = 86_400_000L
    private val fmt get() = SimpleDateFormat("yyyy-MM-dd", Locale.US)

    data class Level(val level: Int, val xpInLevel: Int, val xpForLevel: Int)

    // ------------------------------------------------------------------ XP

    fun xp(p: Prefs): Int = p.sp.getInt("xp", 0)

    @Synchronized
    fun award(ctx: Context, amount: Int) {
        if (amount <= 0) return
        val p = Prefs(ctx)
        val days = try { JSONObject(p.sp.getString("xpDays", "{}") ?: "{}") } catch (_: Exception) { JSONObject() }
        val today = Session.today()
        days.put(today, days.optInt(today) + amount)
        // Keep the last 60 days only.
        val cutoff = dayNum(today) - 60
        days.keys().asSequence().toList().forEach { if (dayNum(it) < cutoff) days.remove(it) }
        p.sp.edit().putInt("xp", xp(p) + amount).putString("xpDays", days.toString()).apply()
    }

    fun xpToday(p: Prefs): Int =
        try { JSONObject(p.sp.getString("xpDays", "{}") ?: "{}").optInt(Session.today()) } catch (_: Exception) { 0 }

    /** XP for a finished morning quiz. */
    fun quizXp(correct: Int, total: Int): Int = 10 + correct * 2 + (if (correct == total && total > 0) 5 else 0)

    fun level(xp: Int): Level {
        var n = 1
        while (need(n + 1) <= xp) n++
        return Level(n, xp - need(n), need(n + 1) - need(n))
    }

    private fun need(level: Int) = 50 * level * (level - 1)

    // ------------------------------------------------------------------ streak

    fun freezes(p: Prefs): Int = p.sp.getInt("freezes", 0)

    private fun frozenDays(p: Prefs): MutableSet<String> =
        (p.sp.getString("frozenDays", "") ?: "").split(",").filter { it.isNotBlank() }.toMutableSet()

    private fun goodDays(p: Prefs): Set<Long> = Session.history(p)
        .filter { val r = it.optString("result"); r.startsWith("Passed") || r.startsWith("Wrote") }
        .map { dayNum(it.optString("day")) }.filter { it > 0 }.toSet()

    /**
     * Go through the days since we last looked: a missed day uses a freeze (if you have one),
     * and every 7th streak day earns one. Safe to call often.
     */
    @Synchronized
    fun settle(ctx: Context) {
        val p = Prefs(ctx)
        val today = dayNum(Session.today())
        val good = goodDays(p)
        val frozen = frozenDays(p)
        var freezes = freezes(p)
        var last = p.sp.getLong("settledThrough", 0L)
        if (last == 0L) last = (good.minOrNull() ?: today) - 1 // first run: start from your first good day
        var run = streakEndingAt(last, good, frozen)
        var d = last + 1
        while (d < today) { // only finished days (today can still be done)
            val name = dayName(d)
            when {
                d in good -> {
                    run++
                    if (run % 7 == 0 && freezes < MAX_FREEZES) freezes++
                }
                name in frozen -> {}
                run > 0 && freezes > 0 -> { freezes--; frozen.add(name) }
                else -> run = 0
            }
            d++
        }
        p.sp.edit()
            .putLong("settledThrough", today - 1)
            .putInt("freezes", freezes)
            .putString("frozenDays", frozen.takeLastSorted(120))
            .apply()
    }

    /** Current streak: counts good days back from today (or yesterday), stepping over frozen days. */
    fun streak(ctx: Context): Int {
        settle(ctx)
        val p = Prefs(ctx)
        val good = goodDays(p)
        val today = dayNum(Session.today())
        val start = if (today in good) today else today - 1
        return streakEndingAt(start, good, frozenDays(p))
    }

    fun doneToday(p: Prefs): Boolean = dayNum(Session.today()) in goodDays(p)

    private fun streakEndingAt(day: Long, good: Set<Long>, frozen: Set<String>): Int {
        var d = day
        var n = 0
        while (true) {
            when {
                d in good -> n++
                dayName(d) in frozen -> {}
                else -> return n
            }
            d--
        }
    }

    // ------------------------------------------------------------------ helpers

    private fun dayNum(day: String): Long = try {
        val c = Calendar.getInstance()
        c.time = fmt.parse(day)!!
        // Local midnight → whole days, ignoring daylight saving shifts.
        (c.timeInMillis + c.get(Calendar.ZONE_OFFSET) + c.get(Calendar.DST_OFFSET)) / DAY_MS
    } catch (_: Exception) { 0L }

    private fun dayName(n: Long): String {
        val f = fmt
        f.timeZone = java.util.TimeZone.getTimeZone("UTC")
        return f.format(java.util.Date(n * DAY_MS))
    }

    private fun Set<String>.takeLastSorted(n: Int) = sorted().takeLast(n).joinToString(",")
}
