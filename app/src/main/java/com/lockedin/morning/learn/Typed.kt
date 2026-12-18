package com.lockedin.morning.learn

import java.text.Normalizer

/**
 * "Type the answer" in review. Typing makes you produce the answer, not only see it.
 * The check forgives case, accents, punctuation, "the/a/an" and small typing errors.
 */
object Typed {
    /** Longer answers are not fun to type on a phone. Those cards flip as before. */
    const val MAX = 80
    const val WRONG = 0
    const val CLOSE = 1
    const val RIGHT = 2

    fun fits(back: String) = back.isNotBlank() && back.length <= MAX

    private val ARTICLES = setOf("the", "a", "an", "to")

    fun norm(s: String): String = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
        .trim().split(' ').filter { it.isNotEmpty() && it !in ARTICLES }.joinToString(" ")

    /** One answer can hold choices: "Paris / Lutetia", "H2O; water", "Rome or Roma". */
    private fun choices(answer: String) =
        (listOf(answer) + answer.split(Regex("\\s*(/|;|\\bor\\b)\\s*"))).map(::norm).filter { it.isNotEmpty() }.distinct()

    fun score(typed: String, answer: String): Int {
        val t = norm(typed)
        if (t.isEmpty()) return WRONG
        var best = WRONG
        for (a in choices(answer)) {
            if (a == t) return RIGHT
            val d = distance(a, t)
            // One wrong letter in a long word is a typing error, not a gap in your memory.
            if (a.length >= 6 && d == 1) return RIGHT
            if (d <= maxOf(1, a.length / 5)) best = CLOSE
            // Most key words are there, but in other words around them.
            val key = a.split(' ').filter { it.length >= 4 }
            val hit = key.count { k -> t.split(' ').any { distance(it, k) <= k.length / 6 } }
            if (key.size >= 2 && hit * 4 >= key.size * 3) best = CLOSE
        }
        return best
    }

    /** The rating we suggest for each result. You can still pick another. */
    fun rating(score: Int) = when (score) { RIGHT -> Fsrs.GOOD; CLOSE -> Fsrs.HARD; else -> Fsrs.AGAIN }

    fun distance(a: String, b: String): Int {
        if (a == b) return 0
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return prev[b.length]
    }
}
