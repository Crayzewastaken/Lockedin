package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.random.Random

/**
 * A practice test from your own cards. A flashcard becomes a question with 4 answers: the wrong ones are the answers of
 * other cards. The score comes at the end, as in a real exam, and the cards that you missed go back to Review.
 */
object Practice {
    const val MIN_CARDS = 4
    const val SEC_EACH = 30
    private const val MAX_XP = 20

    /** [set] = the lesson or chapter that the card comes from. */
    data class Q(val card: Card, val options: List<String>, val answer: Int, val set: String)
    /** [key] = the id of the exam, or empty for all cards. */
    data class Score(val key: String, val t: Long, val right: Int, val total: Int) { val percent get() = if (total == 0) 0 else right * 100 / total }

    private fun norm(t: String) = t.trim().trimEnd('.').lowercase()

    /** Up to [n] questions. A card with no possible wrong answer is left out. */
    fun build(pool: List<Card>, titles: Map<String, String>, n: Int, rnd: Random = Random.Default): List<Q> {
        val backs = pool.filter { it.kind == CardKind.FLASH && it.back.isNotBlank() }
        return pool.shuffled(rnd).asSequence().mapNotNull { c ->
            val set = titles[c.videoId]?.ifBlank { null } ?: "Other cards"
            if (c.kind == CardKind.MCQ) {
                val o = c.optionList()
                // The order stays: an option can be "all of the above".
                return@mapNotNull if (o.size >= 2 && c.answer in o.indices) Q(c, o, c.answer, set) else null
            }
            if (c.back.isBlank()) return@mapNotNull null
            val right = norm(c.back)
            val number = c.back.any(Char::isDigit)
            // Answers of nearly the same kind and length are hard to tell apart without knowledge.
            val wrong = backs.filter { norm(it.back) != right && norm(it.front) != norm(c.front) }.distinctBy { norm(it.back) }
                .sortedBy { abs(it.back.length - c.back.length) + (if (it.videoId == c.videoId) 0 else 15) + (if (it.back.any(Char::isDigit) == number) 0 else 40) }
                .take(6).shuffled(rnd).take(3).map { it.back.trim() }
            if (wrong.isEmpty()) return@mapNotNull null
            val all = (wrong + c.back.trim()).shuffled(rnd)
            Q(c, all, all.indexOf(c.back.trim()), set)
        }.take(n).toList()
    }

    /** Right and total answers of each set, the weakest first. [picks]: -1 = no answer. */
    fun sets(q: List<Q>, picks: List<Int>): List<Triple<String, Int, Int>> = q.indices.groupBy { q[it].set }
        .map { (name, l) -> Triple(name, l.count { picks[it] == q[it].answer }, l.size) }.sortedBy { it.second / it.third.toFloat() }

    /** The cards for an exam, or all cards when [exam] is empty. Texts to learn by heart are not questions. */
    suspend fun pool(exam: String): List<Card> = withContext(Dispatchers.IO) {
        val notes = if (exam.isEmpty()) null else Exams.byId(exam)?.notes ?: emptySet()
        App.db.cards().all().filter { !it.suspended && !Texts.isText(it.videoId) && (notes == null || it.videoId in notes) }
    }
    suspend fun titles(pool: List<Card>): Map<String, String> = withContext(Dispatchers.IO) {
        pool.map { it.videoId }.distinct().associateWith { App.db.videos().get(it)?.title ?: "" }
    }

    fun read(json: String): List<Score> = try {
        val a = JSONArray(json)
        (0 until a.length()).map { a.getJSONObject(it) }.map { Score(it.getString("k"), it.getLong("t"), it.getInt("r"), it.getInt("n")) }
    } catch (_: Exception) { emptyList() }
    fun write(l: List<Score>): String = JSONArray().apply { l.forEach { put(JSONObject().put("k", it.key).put("t", it.t).put("r", it.right).put("n", it.total)) } }.toString()

    /** Oldest first. */
    fun scores(key: String) = read(App.settings.tests).filter { it.key == key }

    /** Saves the score and puts the missed cards back in Review. Returns the XP: only for the first test of a day. */
    suspend fun finish(key: String, q: List<Q>, picks: List<Int>): Int = withContext(Dispatchers.IO) {
        val now = Time.now()
        val right = q.indices.count { picks[it] == q[it].answer }
        val old = read(App.settings.tests)
        val xp = if (old.any { Time.dayOf(it.t) == Time.today() }) 0 else right.coerceAtMost(MAX_XP)
        App.settings.tests = write((old + Score(key, now, right, q.size)).takeLast(100))
        App.db.cards().missed(q.indices.filter { picks[it] != q[it].answer }.map { q[it].card.id }, now)
        if (xp > 0) Progress.award(xp)
        Progress.log("review", "Practice test: $right of ${q.size} right", Exams.byId(key)?.title ?: "All cards")
        xp
    }
}
