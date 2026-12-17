package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Pickups
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Checkin
import com.lockedin.morning.data.DayStat
import com.lockedin.morning.data.Habit
import com.lockedin.morning.data.HabitMark
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The "improve your life" layer: habits, one goal with a small step a day, 7-day experiments,
 * a daily check-in, and a coach.
 *
 * Everything works without AI. With an AI key (or Pro), the goal plan and the coach use it.
 * Check-in notes are never sent to an AI.
 */
object Grow {
    private val s get() = App.settings
    private val dao get() = App.db.grow()
    private val lock = Mutex()

    // ------------------------------------------------------------------ habits

    const val HABIT_XP = 5
    /** Only the first few habits a day give XP, so a long list is no shortcut. */
    const val MAX_XP_HABITS = 5

    data class Idea(val emoji: String, val name: String, val cue: String)

    val HABIT_IDEAS = listOf(
        Idea("💧", "Drink a glass of water", "I wake up"),
        Idea("🚶", "Walk for 10 minutes", "I eat lunch"),
        Idea("📖", "Read 5 pages", "I get into bed"),
        Idea("🤸", "Stretch for 5 minutes", "I turn off my alarm"),
        Idea("🛏️", "Make my bed", "I get up"),
        Idea("💬", "Message someone I care about", "I finish dinner"),
        Idea("📝", "Plan my top 3 tasks", "I make coffee"),
        Idea("🔌", "Charge my phone outside the bedroom", "I brush my teeth"),
    )

    fun dueOn(h: Habit, d: LocalDate) = h.days and (1 shl (d.dayOfWeek.value - 1)) != 0

    suspend fun setHabit(h: Habit, done: Boolean) = lock.withLock {
        val day = Time.today()
        val marks = dao.marksOn(day)
        val first = marks.none { it.habitId == h.id }
        dao.mark(HabitMark(day, h.id, done))
        if (done && first && marks.size < MAX_XP_HABITS) Progress.award(HABIT_XP)
    }

    /** Scheduled days done in a row. Today only counts when it is done. */
    fun habitStreak(days: Int, created: LocalDate, done: Set<LocalDate>, today: LocalDate): Int {
        var n = 0
        var d = today
        while (!d.isBefore(created)) {
            if (days and (1 shl (d.dayOfWeek.value - 1)) != 0) {
                if (d in done) n++ else if (d != today) return n
            }
            d = d.minusDays(1)
        }
        return n
    }

    // ------------------------------------------------------------------ check-in

    suspend fun checkIn(c: Checkin) {
        val first = dao.checkin(c.day) == null
        dao.checkin(c)
        if (first) Progress.award(5)
    }

    // ------------------------------------------------------------------ goal

    const val DONE = "done"
    const val HARD = "hard"
    const val SKIP = "skip"

    /** [minutes] is the step size before the answer, so that undo can restore it. */
    data class Try(val day: String, val step: String, val result: String, val minutes: Int)

    data class Goal(
        val title: String, val why: String, val minutes: Int, val perWeek: Int,
        val week: Int, val weekStart: String, val steps: List<String>, val next: Int,
        val log: List<Try>,
        /** One sentence on what changed in this week's plan, and why. */
        val learned: String = "",
        /** Your answers to the AI's questions. */
        val about: String = "",
        val ai: Boolean = false,
    ) {
        fun thisWeek() = log.filter { it.day >= weekStart }
        fun today() = log.lastOrNull { it.day == Time.today() }
        /** A week has passed, or every step is done: time to plan again (never on the day of the last step). */
        fun reviewDue(): Boolean {
            val start = Time.parse(weekStart) ?: return true
            return today() == null && (next >= steps.size || !Time.todayDate().isBefore(start.plusDays(7)))
        }
        fun totalDone() = log.count { it.result == DONE }
    }

    fun goal(): Goal? = try {
        s.goalJson.takeIf { it.isNotBlank() }?.let { raw ->
            val j = JSONObject(raw)
            val st = j.getJSONArray("steps"); val lg = j.getJSONArray("log")
            Goal(j.getString("title"), j.optString("why"), j.getInt("minutes"), j.getInt("perWeek"), j.getInt("week"), j.getString("weekStart"),
                (0 until st.length()).map { st.getString(it) }, j.getInt("next"),
                (0 until lg.length()).map { i -> lg.getJSONObject(i).let { Try(it.getString("day"), it.getString("step"), it.getString("result"), it.optInt("minutes", 10)) } },
                j.optString("learned"), j.optString("about"), j.optBoolean("ai"))
        }
    } catch (_: Exception) { null }

    fun save(g: Goal?) {
        s.goalJson = if (g == null) "" else JSONObject().put("title", g.title).put("why", g.why).put("minutes", g.minutes).put("perWeek", g.perWeek)
            .put("week", g.week).put("weekStart", g.weekStart).put("steps", JSONArray(g.steps)).put("next", g.next)
            .put("log", JSONArray().apply { g.log.takeLast(400).forEach { put(JSONObject().put("day", it.day).put("step", it.step).put("result", it.result).put("minutes", it.minutes)) } })
            .put("learned", g.learned).put("about", g.about).put("ai", g.ai).toString()
    }

    /** Record today's try. "Done" moves on. After "too hard" the same step comes back, half as long. */
    fun record(result: String) {
        val g = goal() ?: return
        val step = g.steps.getOrNull(g.next) ?: return
        if (g.today() != null) return
        save(g.copy(
            log = g.log + Try(Time.today(), step, result, g.minutes),
            next = if (result == DONE) g.next + 1 else g.next,
            minutes = if (result == HARD) (g.minutes / 2).coerceAtLeast(MIN_MINUTES) else g.minutes,
        ))
        if (result == DONE) { Progress.award(15); Progress.log("goal", "Goal step done", step) }
    }

    /** Take back today's answer (a wrong tap). The XP stays away too. */
    fun undoToday() {
        val g = goal() ?: return
        val t = g.today() ?: return
        save(g.copy(log = g.log - t, next = if (t.result == DONE) (g.next - 1).coerceAtLeast(0) else g.next, minutes = t.minutes))
        if (t.result == DONE) Progress.bump { it.copy(xp = (it.xp - 15).coerceAtLeast(0)) }
    }

    const val MIN_MINUTES = 2
    const val MAX_MINUTES = 60

    /** How long next week's steps are, from how this week went. */
    fun nextMinutes(cur: Int, done: Int, hard: Int, perWeek: Int): Int {
        val rate = done.toDouble() / perWeek.coerceAtLeast(1)
        return when {
            // "Too hard" already made the steps shorter during the week.
            hard > 0 -> cur
            rate >= 0.8 -> maxOf(cur + 1, (cur * 1.25).roundToInt())
            rate < 0.5 -> cur / 2
            else -> cur
        }.coerceIn(MIN_MINUTES, MAX_MINUTES)
    }

    fun lesson(old: Int, new: Int, done: Int, hard: Int, perWeek: Int): String = when {
        hard > 0 -> "A step was too hard last week, so steps stay at $new minutes."
        new > old -> "You did $done of $perWeek steps. Steps go from $old to $new minutes."
        new < old -> "You did $done of $perWeek steps. Smaller steps are easier to start: $new minutes, not $old."
        else -> "You did $done of $perWeek steps. The size is right, so it stays at $new minutes."
    }

    /** A plan with no AI. */
    fun builtInSteps(week: Int, n: Int): List<String> {
        val first = listOf(
            "Write one line: how will you know you reached it?",
            "Put out, or open, the one thing you need to start.",
            "Do the smallest real version of it.",
            "Do it again, at the same time of day.",
            "Do it, then write down what got in the way.",
            "Remove that one obstacle. Then do it.",
            "Do it, then tell one person.",
        )
        val later = listOf(
            "Start with the part you avoid.",
            "Do it at your usual time.",
            "Fix one weak point from last week.",
            "Do it with your phone in another room.",
            "Try one new way to do it.",
            "Do it, then write down what worked.",
            "Do it, then look back at how far you are.",
        )
        val pool = if (week <= 1) first else List(later.size) { later[(it + week) % later.size] }
        return pool.take(n.coerceIn(1, 7))
    }

    private const val CARE = "Keep every step safe, kind and realistic. Never suggest extreme diets, fasting, medicine changes or overtraining. " +
        "If the goal could harm the person, plan a safe version of it. Write in simple words, in the language of the goal."

    /** Up to 2 questions that would change the plan. Empty when the goal is clear or the AI does not answer. Blocking. */
    fun questions(title: String, why: String): List<String> = try {
        val j = parse(Ai.ask("A person wants to reach this goal: \"$title\". Why: \"${why.ifBlank { "not given" }}\".\n" +
            "You will plan small daily steps for them. If something important is unclear, ask at most 2 short questions whose answers would change the plan " +
            "(for example their level now, or a limit such as an injury). If the goal is clear, ask none. $CARE\n" +
            "Reply with ONLY this JSON: {\"questions\":[\"\"]}"))
        strings(j.optJSONArray("questions")).take(2)
    } catch (_: Exception) { emptyList() }

    private fun aiSteps(g: Goal, done: Int, hard: Int): Pair<List<String>, String> {
        val j = parse(Ai.ask(buildString {
            append("Plan one week of small daily steps for this person.\nGoal: ${g.title}\nWhy: ${g.why.ifBlank { "not given" }}\n")
            if (g.about.isNotBlank()) append("More about them:\n${g.about}\n")
            append("This is week ${g.week}. They have ${g.minutes} minutes a day, on ${g.perWeek} days.\n")
            if (g.log.isNotEmpty()) {
                append("What they tried so far (oldest first):\n")
                g.log.takeLast(21).forEach { append("- ${it.day}: ${it.step} → ${when (it.result) { DONE -> "done"; HARD -> "too hard"; else -> "skipped" }}\n") }
                append("Last week: $done of ${g.perWeek} steps done, $hard too hard. Learn from this: keep what worked, change what did not, ")
                append("and question whether the old plan was right at all. Do not repeat finished steps.\n")
            }
            append("Write exactly ${g.perWeek} steps. Each is one concrete action that fits in ${g.minutes} minutes, in order, each building on the last, under 18 words. ")
            append("\"learned\" = one short sentence to the person: what you changed this week and why (for week 1: the idea behind the plan). $CARE\n")
            append("Reply with ONLY this JSON: {\"steps\":[\"\"],\"learned\":\"\"}")
        }))
        val steps = strings(j.optJSONArray("steps")).take(g.perWeek)
        if (steps.isEmpty()) throw Exception("no steps")
        return steps to j.optString("learned")
    }

    /** Make the first plan. Blocking (uses the AI when there is one, else the built-in steps). */
    fun start(title: String, why: String, minutes: Int, perWeek: Int, about: String) {
        val g = Goal(title.trim(), why.trim(), minutes, perWeek, 1, Time.today(), emptyList(), 0, emptyList(), about = about)
        save(plan(g, 0, 0, "Start small. The plan changes each week to fit you."))
        Progress.log("goal", "New goal", title.trim())
    }

    /** Look at last week and plan the next one. Blocking. */
    fun replan() {
        val g = goal() ?: return
        val w = g.thisWeek()
        val done = w.count { it.result == DONE }; val hard = w.count { it.result == HARD }
        val min = nextMinutes(g.minutes, done, hard, g.perWeek)
        save(plan(g.copy(week = g.week + 1, weekStart = Time.today(), minutes = min, next = 0), done, hard, lesson(g.minutes, min, done, hard, g.perWeek)))
    }

    private fun plan(g: Goal, done: Int, hard: Int, fallback: String): Goal {
        if (Ai.configured()) try {
            val (steps, learned) = aiSteps(g, done, hard)
            return g.copy(steps = steps, learned = learned.ifBlank { fallback }, ai = true)
        } catch (_: Exception) {}
        return g.copy(steps = builtInSteps(g.week, g.perWeek), learned = fallback, ai = false)
    }

    private fun strings(a: JSONArray?) = if (a == null) emptyList() else (0 until a.length()).map { a.optString(it).trim() }.filter { it.isNotBlank() }

    private fun parse(raw: String): JSONObject {
        val a = raw.indexOf('{'); val b = raw.lastIndexOf('}')
        if (a < 0 || b <= a) throw Exception("no JSON")
        return JSONObject(raw.substring(a, b + 1))
    }

    // ------------------------------------------------------------------ experiments

    enum class Metric(val label: String, val lowerIsBetter: Boolean, val checkin: Boolean) {
        SCROLL("minutes in distracting apps", true, false),
        PICKUPS("phone pickups", true, false),
        MOOD("mood", false, true),
        ENERGY("energy", false, true),
        SLEEP("sleep", false, true),
    }

    data class Preset(val emoji: String, val title: String, val metric: Metric)

    val EXPERIMENTS = listOf(
        Preset("🌅", "No phone for 30 minutes after I wake up", Metric.SCROLL),
        Preset("🔌", "Phone sleeps outside the bedroom", Metric.SLEEP),
        Preset("🌙", "No screens in the hour before bed", Metric.SLEEP),
        Preset("🚶", "10-minute walk in daylight", Metric.ENERGY),
        Preset("☕", "No caffeine after 2 pm", Metric.SLEEP),
        Preset("🙏", "Write down 3 good things each night", Metric.MOOD),
        Preset("💬", "Call or message a friend each day", Metric.MOOD),
        Preset("🔕", "Phone in another room while I work", Metric.PICKUPS),
    )

    const val EXPERIMENT_DAYS = 7
    private const val MIN_DAYS = 3
    /** Fewer days than this, and the numbers say nothing about the change. */
    const val MIN_DID = 4

    data class Experiment(val title: String, val metric: Metric, val start: String, val did: Set<String>, val closed: Boolean, val result: String = "") {
        fun dayNumber() = (Time.todayDate().toEpochDay() - (Time.parse(start)?.toEpochDay() ?: 0)).toInt() + 1
        fun over() = dayNumber() > EXPERIMENT_DAYS
    }

    fun experiments(): List<Experiment> = try {
        val a = JSONArray(s.experimentsJson)
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            Experiment(o.getString("title"), Metric.valueOf(o.getString("metric")), o.getString("start"), strings(o.optJSONArray("did")).toSet(),
                o.optBoolean("closed"), o.optString("result"))
        }
    } catch (_: Exception) { emptyList() }

    fun experiment(): Experiment? = experiments().lastOrNull { !it.closed }

    private fun saveAll(l: List<Experiment>) {
        s.experimentsJson = JSONArray().apply {
            l.takeLast(60).forEach {
                put(JSONObject().put("title", it.title).put("metric", it.metric.name).put("start", it.start).put("did", JSONArray(it.did.toList()))
                    .put("closed", it.closed).put("result", it.result))
            }
        }.toString()
    }

    fun startExperiment(title: String, metric: Metric) {
        if (experiment() != null) return
        saveAll(experiments() + Experiment(title.trim(), metric, Time.today(), emptySet(), false))
        Progress.log("experiment", "Experiment started", title.trim())
    }

    fun markExperiment(did: Boolean) = edit { it.copy(did = if (did) it.did + Time.today() else it.did - Time.today()) }

    /** [result] blank = stopped early: drop it from the list. */
    fun closeExperiment(result: String) {
        val did = experiment()?.did?.size ?: 0
        if (result.isBlank()) saveAll(experiments().filter { it.closed }) else {
            edit { it.copy(closed = true, result = result) }
            if (did >= MIN_DID) Progress.award(25)
            Progress.log("experiment", "Experiment finished", result)
        }
    }

    private fun edit(f: (Experiment) -> Experiment) {
        val all = experiments()
        val cur = all.lastOrNull { !it.closed } ?: return
        saveAll(all.map { if (it === cur) f(it) else it })
    }

    /** Values of [m] per day, only for days that have data. */
    suspend fun values(m: Metric, from: LocalDate, days: Int): List<Double> {
        val keys = (0 until days).map { Time.format(from.plusDays(it.toLong())) }
        if (m == Metric.PICKUPS) return keys.map { Pickups.on(it) }.filter { it > 0 }.map { it.toDouble() }
        if (m == Metric.SCROLL) {
            val by = App.db.days().sinceNow(keys.first()).associateBy { it.day }
            return keys.mapNotNull { by[it] }.map { it.distractSec / 60.0 }
        }
        val by = dao.checkinsNow(keys.first()).associateBy { it.day }
        return keys.mapNotNull { by[it] }.map { score(it, m) }.filter { it > 0 }.map { it.toDouble() }
    }

    private fun score(c: Checkin, m: Metric) = when (m) { Metric.MOOD -> c.mood; Metric.ENERGY -> c.energy; else -> c.sleep }

    /** Days of data from the week before the start: without 3 there is nothing to compare with. */
    suspend fun baselineDays(m: Metric, start: LocalDate = Time.todayDate()) = values(m, start.minusDays(7), 7).size

    enum class Verdict { HELPED, NO_CHANGE, WORSE, UNKNOWN, NOT_DONE }
    data class Outcome(val verdict: Verdict, val before: Double, val after: Double)

    fun judge(m: Metric, before: List<Double>, after: List<Double>): Outcome {
        if (before.size < MIN_DAYS || after.size < MIN_DAYS) return Outcome(Verdict.UNKNOWN, 0.0, 0.0)
        val b = before.average(); val a = after.average()
        val gain = if (m.lowerIsBetter) b - a else a - b
        // A small change is most likely just a different week.
        val enough = if (m.checkin) 0.3 else maxOf(b * 0.1, 2.0)
        return Outcome(if (gain >= enough) Verdict.HELPED else if (gain <= -enough) Verdict.WORSE else Verdict.NO_CHANGE, b, a)
    }

    suspend fun outcome(e: Experiment): Outcome {
        val start = Time.parse(e.start) ?: return Outcome(Verdict.UNKNOWN, 0.0, 0.0)
        // Today is not over yet, so a running experiment does not count it.
        val days = minOf(EXPERIMENT_DAYS, (Time.todayDate().toEpochDay() - start.toEpochDay()).toInt())
        if (days < 1) return Outcome(Verdict.UNKNOWN, 0.0, 0.0)
        val o = judge(e.metric, values(e.metric, start.minusDays(7), 7), values(e.metric, start, days))
        return if (e.over() && e.did.size < MIN_DID) o.copy(verdict = Verdict.NOT_DONE) else o
    }

    fun num(m: Metric, v: Double) = if (m.checkin) "%.1f".format(v) else "${v.roundToInt()}"

    fun resultText(m: Metric, o: Outcome): String = when (o.verdict) {
        Verdict.UNKNOWN -> "Not enough data to compare."
        Verdict.NOT_DONE -> "You did this on fewer than $MIN_DID days, so the numbers cannot show if it helps. Try it again, or make it smaller."
        else -> "${m.label.replaceFirstChar { it.uppercase() }}: ${num(m, o.before)} → ${num(m, o.after)} a day. " + when (o.verdict) {
            Verdict.HELPED -> "It looks like this helps you."
            Verdict.WORSE -> "It went the wrong way this week."
            else -> "No clear change."
        }
    }

    // ------------------------------------------------------------------ what helps you

    data class Link(val what: String, val diff: Double, val days: Int)

    /** Mean mood on days with it, minus days without it. Null with fewer than 4 days on either side. */
    fun moodGap(days: List<Pair<Boolean, Int>>): Double? {
        val (yes, no) = days.partition { it.first }
        if (yes.size < 4 || no.size < 4) return null
        return yes.map { it.second }.average() - no.map { it.second }.average()
    }

    /** What goes with a better (or worse) mood, over the last 60 days. Strongest first. */
    suspend fun links(): List<Link> {
        val from = Time.daysAgo(60)
        val mood = dao.checkinsNow(from).filter { it.mood > 0 }
        if (mood.size < 8) return emptyList()
        val stats = App.db.days().sinceNow(from).associateBy { it.day }
        val marks = dao.marksNow(from).filter { it.done }.groupBy { it.habitId }.mapValues { (_, l) -> l.map { it.day }.toSet() }
        val scroll = mood.map { stats[it.day]?.distractSec ?: 0 }.sorted()[mood.size / 2]
        fun test(what: String, days: List<Checkin> = mood, f: (DayStat?, Checkin) -> Boolean) =
            moodGap(days.map { f(stats[it.day], it) to it.mood })?.takeIf { abs(it) >= 0.4 }?.let { Link(what, it, days.size) }
        return (listOf(
            test("you did a lesson") { d, _ -> (d?.lessons ?: 0) > 0 },
            test("you did a focus session") { d, _ -> (d?.focusMin ?: 0) >= 15 },
            test("you slept well (4–5)", mood.filter { it.sleep > 0 }) { _, c -> c.sleep >= 4 },
            if (scroll >= 300) test("you used distracting apps less than ${Time.hm(scroll.toLong())}") { d, _ -> (d?.distractSec ?: 0) < scroll } else null,
        ) + dao.habitsNow().map { h ->
            test("you did \"${h.name}\"", mood.filter { c -> c.day >= h.createdDay && Time.parse(c.day)?.let { dueOn(h, it) } == true }) { _, c -> c.day in marks[h.id].orEmpty() }
        }).filterNotNull().sortedByDescending { abs(it.diff) }.take(4)
    }

    // ------------------------------------------------------------------ one idea a day

    data class UseIdea(val text: String, val from: String, val videoId: String)

    /** One takeaway from your last lessons, to use in real life today. */
    suspend fun ideaOfTheDay(): UseIdea? {
        val all = App.db.videos().doneNow().filter { it.takeaways.isNotBlank() }.take(6).flatMap { v ->
            v.takeaways.split("\n").map { it.trim().trimStart('•', '-', ' ') }.filter { it.length > 8 }.map { UseIdea(it, v.title, v.id) }
        }
        return if (all.isEmpty()) null else all[Math.floorMod(Time.todayDate().toEpochDay() * 7, all.size.toLong()).toInt()]
    }

    fun ideaDone(text: String) {
        if (s.ideaDay == Time.today()) return
        s.ideaDay = Time.today()
        Progress.award(10)
        Progress.log("idea", "Used an idea from a lesson", text)
    }

    fun calmDone() {
        if (s.calmDay == Time.today()) return
        s.calmDay = Time.today()
        Progress.award(5)
        Progress.log("calm", "Breathing session")
    }

    // ------------------------------------------------------------------ coach

    data class Msg(val me: Boolean, val text: String)

    /** Facts the coach may use. Numbers, habit names, the goal and experiments: no notes. */
    private suspend fun facts(): String = buildString {
        val w = Report.build()
        append("Last 7 days (and the 7 before): learning ${w.now.learnSec / 60} min (${w.before.learnSec / 60}), ")
        append("distracting apps ${w.now.distractSec / 60} min (${w.before.distractSec / 60}), focus ${w.now.focusMin} min (${w.before.focusMin}), ")
        append("lessons ${w.now.lessons} (${w.before.lessons}), back-outs ${w.now.backOuts}, pickups a day ${Pickups.total(7) / 7}.\n")
        append("Streak: ${Progress.streak().days} days. Local time: ${Time.hhmm(Time.minuteOfDay())}, ${Time.todayDate().dayOfWeek}.\n")
        w.apps.take(3).forEach { append("App: ${it.name} ${it.sec / 60} min.\n") }
        val marks = dao.marksNow(Time.daysAgo(6)).filter { it.done }.groupBy { it.habitId }
        dao.habitsNow().take(12).forEach { append("Habit: ${it.name}, done ${marks[it.id]?.size ?: 0} of ${Integer.bitCount(it.days)} days this week${if (it.createdDay > Time.daysAgo(6)) " (added ${it.createdDay})" else ""}.\n") }
        goal()?.let { g ->
            append("Goal: ${g.title} (why: ${g.why.ifBlank { "not given" }}). Week ${g.week}, ${g.minutes} min a day, ${g.totalDone()} steps done in total.\n")
            g.steps.getOrNull(g.next)?.let { append("Next step: $it\n") }
        }
        val c = dao.checkinsNow(Time.daysAgo(6))
        if (c.isNotEmpty()) append("Check-ins (1–5, 0 = no answer): " + c.joinToString { "mood ${it.mood} energy ${it.energy} sleep ${it.sleep}" } + "\n")
        experiments().takeLast(4).forEach { append("Experiment: ${it.title}. ${it.result.ifBlank { "Running now." }}\n") }
        links().forEach { append("Pattern: mood is ${"%+.1f".format(it.diff)} on days when ${it.what}.\n") }
    }

    /** Throws when no AI answers. Call off the main thread. */
    suspend fun coach(history: List<Msg>): String {
        val p = buildString {
            append("You are the coach in Locked In, an app that helps people learn, scroll less and build better days. ")
            append("Be warm, honest and practical. Use the facts below when they matter, and say which number you used. Never invent facts about the person.\n")
            append("Find out what they really mean. If the request is unclear, ask ONE short question. Otherwise give one clear next step that takes under 10 minutes, and why. ")
            append("Under 110 words. Plain text: no markdown, no lists longer than 3. Answer in the person's language.\n")
            append("You are not a doctor or a therapist. For health, medicine, money or legal problems, say that a professional should help. ")
            append("If they may harm themselves or are in danger, say kindly that they matter, and ask them to call their local emergency number or a crisis line now, or to go to someone they trust.\n\n")
            append("Facts from the app:\n").append(facts()).append("\nConversation:\n")
            history.takeLast(10).forEach { append(if (it.me) "Person: " else "Coach: ").append(it.text.take(1500)).append("\n") }
            append("Coach:")
        }
        return Ai.ask(p).trim().removePrefix("Coach:").trim().replace("**", "").ifBlank { throw Exception("empty reply") }
    }

    /** What your numbers say, with no AI. At most 3. */
    suspend fun tips(): List<Pair<String, String>> = buildList {
        val w = Report.build()
        val g = goal()
        if (g == null) add("🎯" to "You have no goal yet. Pick one thing to get better at. The app gives you one small step a day.")
        else if (g.reviewDue()) add("🔁" to "Your week is over. Plan the next one in Grow.")
        val worst = w.days.filter { it.distractSec > 0 }.maxByOrNull { it.distractSec }
        Report.change(w.now.distractSec, w.before.distractSec)?.let { c ->
            if (c >= 10) add("📱" to "Distracting apps are up $c% this week. ${w.apps.firstOrNull()?.let { "${it.name} took the most: ${Time.hm(it.sec.toLong())}. Set a daily limit for it." } ?: ""}".trim())
            else if (c <= -10) add("🎉" to "Distracting apps are down ${-c}% this week. That is ${Time.hm((w.before.distractSec - w.now.distractSec).toLong())} back for you.")
        }
        if (size < 3 && worst != null && worst.distractSec >= 3600)
            add("📅" to "${worst.date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.getDefault())} was your heaviest day: ${Time.hm(worst.distractSec.toLong())}. Add a focus schedule on that day.")
        val sleep = dao.checkinsNow(Time.daysAgo(6)).map { it.sleep }.filter { it > 0 }
        if (sleep.size >= 3 && sleep.average() < 3) add("😴" to "You rated your sleep ${"%.1f".format(sleep.average())} of 5 this week. Try the experiment \"No screens in the hour before bed\".")
        links().firstOrNull()?.let { add((if (it.diff > 0) "💡" else "⚠️") to "Your mood is ${"%.1f".format(abs(it.diff))} ${if (it.diff > 0) "higher" else "lower"} on days when ${it.what}.") }
        if (isEmpty()) add("👍" to "Nothing stands out this week. Keep going, and check in each evening so the app can find what helps you.")
    }.take(3)
}
