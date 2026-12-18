package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import kotlin.math.abs

/**
 * Blurting: you write all that you remember about an exam, without help.
 * Then the app looks for the answer of each card in your text. What is not there is what you must study.
 */
object Blurt {
    /** The time to write, in seconds. You can stop early or go on after it. */
    const val SECONDS = 300

    data class Check(val hit: List<Card>, val miss: List<Card>) {
        val total get() = hit.size + miss.size
        val share get() = if (total == 0) 0f else hit.size.toFloat() / total
        val percent get() = (share * 100).toInt()
    }

    /** The answer that we look for: the right option of a multiple-choice card, else the back. */
    fun answer(c: Card): String = if (c.kind == CardKind.MCQ) c.optionList().getOrNull(c.answer) ?: c.back else c.back

    /**
     * True if [text] holds [answer]. Short answers need all their key words, long answers 3 of 5.
     * A word with a small spelling error still counts.
     */
    fun covered(text: String, answer: String): Boolean {
        val words = Typed.norm(text).split(' ').filter { it.isNotEmpty() }.toSet()
        if (words.isEmpty()) return false
        for (a in Typed.choices(answer)) {
            val all = a.split(' ').filter { it.isNotEmpty() }
            val key = all.filter { it.length >= 4 }.ifEmpty { all }
            if (key.isEmpty()) continue
            fun has(k: String) = k in words ||
                (k.length >= 5 && words.any { abs(it.length - k.length) <= k.length / 6 && Typed.distance(it, k) <= k.length / 6 })
            val hit = key.count(::has)
            if (if (key.size <= 2) hit == key.size else hit * 5 >= key.size * 3) return true
        }
        return false
    }

    fun check(text: String, cards: List<Card>): Check =
        cards.partition { covered(text, answer(it)) }.let { Check(it.first, it.second) }

    /** The cards of an exam that a blurt checks. */
    suspend fun cards(e: Exams.Exam): List<Card> =
        if (e.notes.isEmpty()) emptyList() else App.db.cards().ofVideos(e.notes.toList()).filter { !it.suspended && answer(it).isNotBlank() }

    /** The last result of each exam: lines of "id=percent". */
    fun last(id: String): Int? = App.settings.blurts.lines().firstOrNull { it.substringBefore('=') == id }?.substringAfter('=')?.toIntOrNull()

    fun save(id: String, percent: Int) {
        App.settings.blurts = (App.settings.blurts.lines().filter { it.isNotBlank() && it.substringBefore('=') != id } + "$id=$percent").joinToString("\n")
    }
}
