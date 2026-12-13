package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.data.Event
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToInt

/**
 * The game layer, kept simple:
 *  - XP for watching, quizzes, reviews, backing out of distracting apps and focus time.
 *  - Levels, a streak with freezes, 3 daily quests, a personal weekly league, badges.
 *  - The screen-time bank: minutes you earn by learning and spend in distracting apps.
 */
object Progress {
    const val MAX_FREEZES = 2
    private val mutex = Mutex()
    private val sp get() = App.settings.sp

    // ------------------------------------------------------------------ day stats

    /** Change today's totals. Safe to call from anywhere (runs in the background). */
    fun bump(f: (DayStat) -> DayStat) {
        App.scope.launch { bumpNow(f) }
    }

    suspend fun bumpNow(f: (DayStat) -> DayStat) {
        mutex.withLock {
            val dao = App.db.days()
            val day = Time.today()
            val cur = dao.get(day) ?: DayStat(day)
            val next = f(cur)
            dao.upsert(next)
            checkQuests(next)
        }
        com.lockedin.morning.ui.widget.Widget.refreshSoon()
        com.lockedin.morning.core.Social.syncSoon()
    }

    fun award(xp: Int) {
        if (xp > 0) bump { it.copy(xp = it.xp + xp) }
    }

    fun log(kind: String, text: String, detail: String = "") {
        App.scope.launch { App.db.events().insert(Event(kind = kind, text = text, detail = detail)) }
    }

    // ------------------------------------------------------------------ XP + levels

    data class Level(val level: Int, val xpInLevel: Int, val xpForLevel: Int) {
        val fraction get() = if (xpForLevel == 0) 0f else xpInLevel.toFloat() / xpForLevel
    }

    /** Each level needs 100 XP more than the one before: 100, 300, 600, 1000, … */
    fun level(xp: Int): Level {
        var n = 1
        while (need(n + 1) <= xp) n++
        return Level(n, xp - need(n), need(n + 1) - need(n))
    }

    private fun need(level: Int) = 50 * level * (level - 1)

    fun quizXp(correct: Int, total: Int): Int = 10 + correct * 2 + if (correct == total && total > 0) 5 else 0

    // ------------------------------------------------------------------ streak

    /** A day counts when you finish a lesson or review at least 10 cards. */
    fun isGood(d: DayStat?) = d != null && (d.lessons > 0 || d.reviews >= 10)

    data class Streak(val days: Int, val freezes: Int, val doneToday: Boolean, val atRisk: Boolean)

    /** Walk the finished days: a missed day uses a freeze; every 7th streak day earns one. */
    suspend fun streak(): Streak = mutex.withLock {
        val dao = App.db.days()
        val today = Time.todayDate()
        val start = today.minusDays(400)
        val all = dao.sinceNow(Time.format(start)).associateBy { it.day }.toMutableMap()
        var freezes = sp.getInt("freezes", 0)
        val settled = Time.parse(sp.getString("settledThrough", "") ?: "")
            ?: (all.values.filter { isGood(it) }.minOfOrNull { it.day }?.let { Time.parse(it)?.minusDays(1) } ?: today.minusDays(1))
        var d = settled.plusDays(1)
        var run = countBack(settled, all)
        while (d.isBefore(today)) {
            val key = Time.format(d)
            val stat = all[key]
            when {
                isGood(stat) -> { run++; if (run % 7 == 0 && freezes < MAX_FREEZES) freezes++ }
                stat?.frozen == true -> {}
                run > 0 && freezes > 0 -> {
                    freezes--
                    val frozen = (stat ?: DayStat(key)).copy(frozen = true)
                    dao.upsert(frozen); all[key] = frozen
                }
                else -> run = 0
            }
            d = d.plusDays(1)
        }
        sp.edit().putInt("freezes", freezes).putString("settledThrough", Time.format(today.minusDays(1))).apply()
        val doneToday = isGood(all[Time.format(today)])
        val days = countBack(if (doneToday) today else today.minusDays(1), all)
        Streak(days, freezes, doneToday, atRisk = !doneToday && days > 0)
    }

    private fun countBack(from: java.time.LocalDate, all: Map<String, DayStat>): Int {
        var n = 0
        var d = from
        while (true) {
            val s = all[Time.format(d)]
            when {
                isGood(s) -> n++
                s?.frozen == true -> {}
                else -> return n
            }
            d = d.minusDays(1)
        }
    }

    // ------------------------------------------------------------------ daily quests

    data class Quest(val id: String, val title: String, val progress: Int, val target: Int, val xp: Int = 10) {
        val done get() = progress >= target
    }

    /** Three quests a day. The first is always today's lesson; the other two rotate by date. */
    fun quests(d: DayStat?): List<Quest> {
        val s = d ?: DayStat(Time.today())
        val goal = App.settings.dailyXpGoal
        val pool = listOf(
            Quest("review15", "Review 15 cards", s.reviews, 15),
            Quest("right10", "Get 10 reviews right", s.reviewsRight, 10),
            Quest("backout3", "Back out of a distracting app 3 times", s.backOuts, 3),
            Quest("focus25", "Focus for 25 minutes", s.focusMin, 25),
            Quest("xpgoal", "Hit your daily goal ($goal XP)", s.xp, goal),
            Quest("review25", "Review 25 cards", s.reviews, 25),
        )
        val seed = (Time.parse(s.day)?.toEpochDay() ?: 0L).toInt()
        val a = Math.floorMod(seed, pool.size)
        var b = Math.floorMod(seed * 7 + 3, pool.size)
        if (b == a) b = (a + 1) % pool.size
        return listOf(Quest("lesson", "Finish today's lesson", s.lessons, 1, 15), pool[a], pool[b])
    }

    const val CHEST_XP = 20

    private suspend fun checkQuests(d: DayStat) {
        val claimed = d.questsClaimed.split(",").filter { it.isNotBlank() }.toMutableSet()
        var xp = 0
        val qs = quests(d)
        for (q in qs) if (q.done && claimed.add(q.id)) { xp += q.xp; App.db.events().insert(Event(kind = "quest", text = "Quest done: ${q.title}")) }
        if (qs.all { it.done } && claimed.add("chest")) { xp += CHEST_XP; App.db.events().insert(Event(kind = "quest", text = "All 3 quests done: +$CHEST_XP XP bonus")) }
        if (xp > 0) App.db.days().upsert(d.copy(xp = d.xp + xp, questsClaimed = claimed.joinToString(",")))
    }

    // ------------------------------------------------------------------ personal league

    val TIERS = listOf("Bronze", "Silver", "Gold", "Platinum", "Diamond", "Master")
    val TIER_EMOJI = listOf("🥉", "🥈", "🥇", "💠", "💎", "👑")

    data class League(val tier: Int, val weekXp: Int, val target: Int, val lastWeeks: List<Int>)

    /**
     * You compete with your own recent weeks. Beat your 4-week average by 10% to move up a
     * tier on Monday; fall under 60% of it to move down.
     */
    suspend fun league(): League {
        val dao = App.db.days()
        val from = Time.weekStart(4)
        val stats = dao.sinceNow(Time.format(from))
        fun weekXp(w: Long): Int {
            val s = Time.weekStart(w); val e = s.plusDays(7)
            return stats.filter { val d = Time.parse(it.day); d != null && !d.isBefore(s) && d.isBefore(e) }.sumOf { it.xp }
        }
        val weeks = (4 downTo 1).map { weekXp(it.toLong()) }
        var tier = sp.getInt("leagueTier", 0)
        val thisMonday = Time.format(Time.weekStart(0))
        if (sp.getString("leagueSettled", "") != thisMonday) {
            val last = weeks.last()
            val before = weeks.dropLast(1).filter { it > 0 }
            val avg = if (before.isEmpty()) 0.0 else before.average()
            if (sp.getString("leagueSettled", "")?.isNotEmpty() == true) {
                if (last > 0 && last >= avg * 1.1) tier = (tier + 1).coerceAtMost(TIERS.lastIndex)
                else if (avg > 0 && last < avg * 0.6) tier = (tier - 1).coerceAtLeast(0)
            }
            sp.edit().putInt("leagueTier", tier).putString("leagueSettled", thisMonday).apply()
        }
        val recent = weeks.filter { it > 0 }
        val target = if (recent.isEmpty()) 150 else (recent.average() * 1.1).roundToInt().coerceAtLeast(50)
        return League(tier, weekXp(0), target, weeks)
    }

    // ------------------------------------------------------------------ screen-time bank

    /** Seconds you can spend in distracting apps today. */
    fun bankLeft(d: DayStat?): Int {
        val s = App.settings
        val earned = d?.earnedSec ?: 0
        val spent = d?.spentSec ?: 0
        return (s.bankFreeMin * 60 + earned - spent).coerceAtLeast(0)
    }

    fun earn(sec: Int) {
        if (sec > 0) bump { it.copy(earnedSec = it.earnedSec + sec) }
    }

    // ------------------------------------------------------------------ badges

    data class Badge(val emoji: String, val title: String, val about: String, val earned: Boolean)

    data class Totals(val lessons: Int, val reviews: Int, val watchSec: Long, val backOuts: Int, val focusMin: Int, val bestStreak: Int, val perfectQuizzes: Int)

    fun badges(t: Totals): List<Badge> = listOf(
        Badge("🎬", "First lesson", "Finish your first lesson", t.lessons >= 1),
        Badge("🔥", "On fire", "Reach a 7-day streak", t.bestStreak >= 7),
        Badge("🌋", "Unstoppable", "Reach a 30-day streak", t.bestStreak >= 30),
        Badge("🧠", "Memory palace", "Review 500 cards", t.reviews >= 500),
        Badge("📚", "Scholar", "Finish 25 lessons", t.lessons >= 25),
        Badge("⏳", "10 hours in", "Watch 10 hours of lessons", t.watchSec >= 36_000),
        Badge("🚪", "Walked away", "Back out of a distracting app 25 times", t.backOuts >= 25),
        Badge("🎯", "Deep worker", "Focus for 10 hours in total", t.focusMin >= 600),
        Badge("💯", "Perfect", "Get every quiz question right", t.perfectQuizzes >= 1),
    )

    fun bestStreak(): Int = sp.getInt("bestStreak", 0)
    fun noteStreak(n: Int) { if (n > bestStreak()) sp.edit().putInt("bestStreak", n).apply() }
    fun perfectQuizzes(): Int = sp.getInt("perfectQuizzes", 0)
    fun notePerfect() { sp.edit().putInt("perfectQuizzes", perfectQuizzes() + 1).apply() }
}
