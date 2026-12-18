package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import com.lockedin.morning.data.Video
import com.lockedin.morning.data.VideoStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Cards that you write yourself: a question and an answer, or gap cards from a sentence.
 * They are saved in a set like a study note (its id starts with "study-"), one set for each exam and one for the rest.
 */
object Mine {
    const val PREFIX = Recall.PREFIX + "mine-"
    const val GAP = "_____"
    const val MAX = 300

    fun id(exam: Exams.Exam?) = PREFIX + (exam?.id ?: "all")

    data class QA(val front: String, val back: String)

    private val EDGE = Regex("^[^\\p{L}\\p{N}]+|[^\\p{L}\\p{N}]+$")

    /** The words of a sentence, as you see them. */
    fun words(sentence: String): List<String> = sentence.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    /** Can this word be a gap? Not only punctuation. */
    fun canHide(word: String) = word.any { it.isLetterOrDigit() }

    /**
     * Gap cards: one card for each hidden word. On each card only that word is a gap.
     * The punctuation around a word stays: "cell." becomes "_____."
     */
    fun gaps(sentence: String, hidden: Set<Int>): List<QA> {
        val w = words(sentence)
        return hidden.filter { it in w.indices && canHide(w[it]) }.sorted().map { i ->
            val core = w[i].replace(EDGE, "")
            QA(w.withIndex().joinToString(" ") { (k, x) -> if (k == i) x.replace(core, GAP) else x }, core)
        }
    }

    /** Saves the cards as new cards. Returns how many. */
    suspend fun add(exam: Exams.Exam?, cards: List<QA>): Int = withContext(Dispatchers.IO) {
        val ok = cards.map { QA(it.front.trim().take(MAX), it.back.trim().take(MAX)) }.filter { it.front.isNotEmpty() && it.back.isNotEmpty() }
        if (ok.isEmpty()) return@withContext 0
        val id = id(exam)
        val now = Time.now()
        if (App.db.videos().get(id) == null)
            App.db.videos().upsert(Video(id, if (exam == null) "My cards" else "My cards: ${exam.title}", "Study", status = VideoStatus.DONE, addedAt = now, completedAt = now))
        App.db.cards().insertAll(ok.mapIndexed { i, q -> Card(videoId = id, kind = CardKind.FLASH, front = q.front, back = q.back, createdAt = now + i, due = now) })
        if (exam != null && id !in exam.notes) Exams.addNote(exam.id, id)
        Progress.log("review", if (ok.size == 1) "Wrote a card" else "Wrote ${ok.size} cards", ok.first().front.take(60))
        ok.size
    }

    /** Changes the text but keeps what you remember: a typo fix must not start the card again. */
    suspend fun edit(c: Card, front: String, back: String) = withContext(Dispatchers.IO) {
        val f = front.trim().take(MAX); val b = back.trim().take(MAX)
        val next = if (c.kind == CardKind.MCQ && b != Hard.answer(c)) c.copy(front = f, back = b, kind = CardKind.FLASH, options = "", answer = 0)
            else if (c.kind == CardKind.MCQ) c.copy(front = f) else c.copy(front = f, back = b)
        App.db.cards().update(next)
    }

    suspend fun delete(c: Card) = withContext(Dispatchers.IO) { App.db.cards().delete(c.id) }

    /** How sure you are to know the card now, 0 to 1. Null: a new card. */
    fun strength(c: Card, now: Long = Time.now()): Double? {
        if (c.state == Fsrs.NEW || c.stability <= 0.0) return null
        val days = ((now - c.lastReview).coerceAtLeast(0L)) / 86_400_000.0
        return Fsrs.retrievability(days, c.stability).coerceIn(0.0, 1.0)
    }
}
