package com.lockedin.morning.learn

import com.lockedin.morning.App
import org.json.JSONArray
import org.json.JSONObject

/**
 * The exam morning: a plan for the morning of an exam, worked out backwards from the time that the exam starts.
 * The plans of all exams are one JSON text: a list of {"id": examId, ...fields}. The oldest plans go first.
 * The functions that change the text take a text and give a new text.
 */
object Morning {
    const val MAX_PLANS = 30

    /** All values are minutes. [start] = the exam start, in minutes after midnight. */
    data class Plan(
        val start: Int = 9 * 60, val travel: Int = 20, val early: Int = 15,
        val review: Int = 20, val breakfast: Int = 20, val ready: Int = 30,
    )

    enum class Kind { Wake, Ready, Eat, Review, Leave, Arrive, Exam }

    /** [minute] can be below 0 (before midnight). Use [clock] to show it. */
    data class Step(val minute: Int, val kind: Kind, val title: String, val sub: String)

    // The limits and the size of one tap, for each value of the plan.
    val START = 0..1439
    val TRAVEL = 0..120
    val EARLY = 0..60
    val REVIEW = 0..60
    val BREAKFAST = 0..60
    val READY = 10..90
    const val START_STEP = 5
    const val TRAVEL_STEP = 5
    const val EARLY_STEP = 5
    const val REVIEW_STEP = 10
    const val BREAKFAST_STEP = 10
    const val READY_STEP = 5

    /** The plan with all values inside their limits. */
    fun clamp(p: Plan) = Plan(
        p.start.coerceIn(START), p.travel.coerceIn(TRAVEL), p.early.coerceIn(EARLY),
        p.review.coerceIn(REVIEW), p.breakfast.coerceIn(BREAKFAST), p.ready.coerceIn(READY),
    )

    /** [v] plus [by], kept in [range]. */
    fun bump(v: Int, by: Int, range: IntRange) = (v + by).coerceIn(range)

    // ---- Pure functions: the plan to the steps ----

    private fun arrive(p: Plan) = p.start - p.early
    private fun leave(p: Plan) = arrive(p) - p.travel
    private fun reviewAt(p: Plan) = leave(p) - p.review
    private fun eatAt(p: Plan) = reviewAt(p) - p.breakfast
    private fun readyAt(p: Plan) = eatAt(p) - p.ready

    /** The minute of the wake-up. It is below 0 when you must get up before midnight. */
    fun wake(p: Plan): Int = readyAt(p)

    /** The steps of the morning, from the wake-up to the exam. A review or breakfast of 0 minutes has no step. */
    fun steps(p: Plan, title: String): List<Step> = buildList {
        add(Step(wake(p), Kind.Wake, "Wake up", "Drink water, then get ready for ${p.ready} min"))
        add(Step(readyAt(p), Kind.Ready, "Get ready", "${p.ready} min"))
        if (p.breakfast > 0) add(Step(eatAt(p), Kind.Eat, "Eat breakfast", "${p.breakfast} min"))
        if (p.review > 0) add(Step(reviewAt(p), Kind.Review, "Light review", "${p.review} min with your hardest cards"))
        add(Step(leave(p), Kind.Leave, "Leave home", "Pens, ID and water are in your bag"))
        add(Step(arrive(p), Kind.Arrive, "Arrive early", "Sit down and breathe out"))
        add(Step(p.start, Kind.Exam, "$title starts", "Good luck"))
    }

    /** "HH:mm". A minute below 0 or above 1439 goes round the clock. */
    fun clock(m: Int): String {
        val d = ((m % 1440) + 1440) % 1440
        return "%02d:%02d".format(d / 60, d % 60)
    }

    /** The hour (0 to 23) and the minute (0 to 59) of [m], on the clock. */
    fun hourOf(m: Int) = (((m % 1440) + 1440) % 1440) / 60
    fun minuteOf(m: Int) = (((m % 1440) + 1440) % 1440) % 60

    /** How high the sun is in the picture, 0 to 1. A wake-up before 04:00 is the lowest. From 10:00 the sun is the highest. */
    fun sunHeight(wake: Int): Float {
        val c = ((wake % 1440) + 1440) % 1440
        return when {
            c < 4 * 60 || c > 20 * 60 -> 0f
            c >= 10 * 60 -> 1f
            else -> (c - 4 * 60) / (6 * 60f)
        }
    }

    // ---- Pure functions: text in, text out ----

    private fun list(json: String): List<Pair<String, Plan>> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val d = Plan()
            id to clamp(Plan(o.optInt("s", d.start), o.optInt("t", d.travel), o.optInt("e", d.early),
                o.optInt("r", d.review), o.optInt("b", d.breakfast), o.optInt("y", d.ready)))
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())

    private fun text(list: List<Pair<String, Plan>>): String = JSONArray().also { a ->
        list.forEach { (id, p) ->
            a.put(JSONObject().put("id", id).put("s", p.start).put("t", p.travel).put("e", p.early)
                .put("r", p.review).put("b", p.breakfast).put("y", p.ready))
        }
    }.toString()

    /** The saved plan of one exam, or the default plan. Bad or missing JSON gives the default plan. */
    fun planOf(json: String, examId: String): Plan = list(json).firstOrNull { it.first == examId }?.second ?: Plan()

    fun has(json: String, examId: String): Boolean = list(json).any { it.first == examId }

    /** Saves the plan. A new exam goes last. If there are more than [MAX_PLANS], the oldest go. If the old JSON is bad, the old plans are lost. */
    fun put(json: String, examId: String, plan: Plan): String {
        val p = clamp(plan)
        val old = list(json)
        val next = if (old.any { it.first == examId }) old.map { if (it.first == examId) examId to p else it } else old + (examId to p)
        return text(next.takeLast(MAX_PLANS))
    }

    // ---- With the settings ----

    private val s get() = App.settings
    fun plan(examId: String): Plan = planOf(s.mornings, examId)
    fun has(examId: String): Boolean = has(s.mornings, examId)
    fun save(examId: String, plan: Plan) { s.mornings = put(s.mornings, examId, plan) }
}
