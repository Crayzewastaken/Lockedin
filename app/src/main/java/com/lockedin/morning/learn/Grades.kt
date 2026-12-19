package com.lockedin.morning.learn

import com.lockedin.morning.App
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Grade target calculator for an exam: enter coursework marks and weights, pick your target course grade,
 * and see the exact mark you need on the final exam.
 * Stored as JSON in Settings: [{"id": examId, "t": target, "i": [{"n": name, "w": weight, "m": mark}]}].
 */
object Grades {
    const val DEFAULT_TARGET = 80
    const val MAX_EXAMS = 30
    const val MAX_ITEMS = 20
    val TARGET_PRESETS = listOf(50, 65, 75, 80, 90)

    data class Item(val name: String, val weight: Int, val mark: Int)
    data class Plan(val target: Int = DEFAULT_TARGET, val items: List<Item> = emptyList())

    data class Calc(
        val target: Int,
        val weightDone: Int,
        val weightLeft: Int,
        val currentAverage: Int?,
        val neededOnFinal: Int?,
        val maxPossible: Int,
        val overWeight: Boolean,
    ) {
        val lockedIn get() = neededOnFinal != null && neededOnFinal <= 0
        val impossible get() = neededOnFinal != null && neededOnFinal > 100
        val complete get() = weightLeft == 0 && weightDone > 0
    }

    // ---- Pure calculations ----

    fun calc(p: Plan): Calc {
        val target = p.target.coerceIn(0, 100)
        val weightDone = p.items.sumOf { it.weight.coerceIn(0, 100) }
        val overWeight = weightDone > 100
        val weightLeft = (100 - weightDone).coerceAtLeast(0)
        val earned = p.items.sumOf { it.mark.coerceIn(0, 100) * it.weight.coerceIn(0, 100) } / 100.0
        val avg = if (weightDone <= 0) null else (earned * 100.0 / weightDone).roundToInt().coerceIn(0, 100)
        val maxPossible = (earned + weightLeft).roundToInt().coerceIn(0, 100)
        val needed = if (weightLeft <= 0) null else ceil((target - earned) * 100.0 / weightLeft - 1e-9).toInt()
        return Calc(target, weightDone, weightLeft, avg, needed, maxPossible, overWeight)
    }

    /** Predicted course mark if you score [finalMark] (0..100) on the remaining weight. */
    fun finalWith(p: Plan, finalMark: Int): Int {
        val weightDone = p.items.sumOf { it.weight.coerceIn(0, 100) }
        val weightLeft = (100 - weightDone).coerceAtLeast(0)
        val earned = p.items.sumOf { it.mark.coerceIn(0, 100) * it.weight.coerceIn(0, 100) } / 100.0
        return (earned + finalMark.coerceIn(0, 100) * weightLeft / 100.0).roundToInt().coerceIn(0, 100)
    }

    /** Short one-line summary for the Exam page row. */
    fun summary(p: Plan): String? {
        if (p.items.isEmpty()) return null
        val c = calc(p)
        return when {
            c.overWeight -> "Weights add up to ${c.weightDone}% (over 100%)"
            c.complete -> "Final mark: ${c.currentAverage}% (target ${c.target}%)"
            c.lockedIn -> "Already at ${c.target}%! You are locked in"
            c.impossible -> "Max possible is ${c.maxPossible}% (target ${c.target}%)"
            else -> "Need ${c.neededOnFinal}% on the final for ${c.target}%"
        }
    }

    // ---- Pure JSON helpers ----

    private fun readAll(json: String): List<Pair<String, Plan>> = runCatching {
        val a = JSONArray(json)
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id", "").takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val target = o.optInt("t", DEFAULT_TARGET).coerceIn(0, 100)
            val arr = o.optJSONArray("i") ?: JSONArray()
            val items = (0 until arr.length()).mapNotNull { k ->
                val x = arr.optJSONObject(k) ?: return@mapNotNull null
                val name = x.optString("n", "").trim().take(40)
                val w = x.optInt("w", 0)
                val m = x.optInt("m", 0)
                if (name.isEmpty() || w !in 1..100 || m !in 0..100) null else Item(name, w, m)
            }.take(MAX_ITEMS)
            id to Plan(target, items)
        }.distinctBy { it.first }
    }.getOrDefault(emptyList())

    private fun writeAll(list: List<Pair<String, Plan>>): String = JSONArray().also { a ->
        list.forEach { (id, p) ->
            val arr = JSONArray().also { items ->
                p.items.forEach { items.put(JSONObject().put("n", it.name).put("w", it.weight).put("m", it.mark)) }
            }
            a.put(JSONObject().put("id", id).put("t", p.target.coerceIn(0, 100)).put("i", arr))
        }
    }.toString()

    fun planOf(json: String, examId: String): Plan = readAll(json).firstOrNull { it.first == examId }?.second ?: Plan()

    fun put(json: String, examId: String, plan: Plan): String {
        val clean = Plan(plan.target.coerceIn(0, 100), plan.items.take(MAX_ITEMS))
        val all = readAll(json)
        val next = if (all.any { it.first == examId }) all.map { if (it.first == examId) examId to clean else it } else all + (examId to clean)
        return writeAll(next.takeLast(MAX_EXAMS))
    }

    fun addItem(json: String, examId: String, name: String, weight: Int, mark: Int): String {
        val cleanName = name.trim().replace(Regex("\\s+"), " ").take(40)
        if (cleanName.isEmpty() || weight !in 1..100 || mark !in 0..100) return json
        val p = planOf(json, examId)
        if (p.items.size >= MAX_ITEMS) return json
        return put(json, examId, p.copy(items = p.items + Item(cleanName, weight, mark)))
    }

    fun removeItem(json: String, examId: String, index: Int): String {
        val p = planOf(json, examId)
        if (index !in p.items.indices) return json
        return put(json, examId, p.copy(items = p.items.filterIndexed { i, _ -> i != index }))
    }

    // ---- With Settings ----

    private val s get() = App.settings
    fun plan(examId: String): Plan = planOf(s.grades, examId)
    fun setTarget(examId: String, target: Int) { s.grades = put(s.grades, examId, plan(examId).copy(target = target.coerceIn(0, 100))) }
    fun addItem(examId: String, name: String, weight: Int, mark: Int) { s.grades = addItem(s.grades, examId, name, weight, mark) }
    fun removeItem(examId: String, index: Int) { s.grades = removeItem(s.grades, examId, index) }
}
