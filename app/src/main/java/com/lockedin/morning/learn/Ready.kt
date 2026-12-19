package com.lockedin.morning.learn

import com.lockedin.morning.App
import com.lockedin.morning.core.Time
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Exam readiness: combines chapters, spaced re-reads, flashcard memory strength, recall checks
 * (practice test, past paper, blurt or teach it back) and exam-day prep (kit and wake-up plan)
 * into one 0..100 score with direct actions for the weakest parts.
 */
object Ready {
    private const val DAY_MS = 86_400_000.0

    data class Signals(
        val chaptersDone: Int,
        val chaptersTotal: Int,
        val rereadDue: Int,
        val cardCount: Int,
        val cardMemoryPercent: Int?,
        val bestCheckPercent: Int?,
        val checkSource: String = "",
        val kitPacked: Int,
        val kitTotal: Int,
        val morningPlanned: Boolean,
        val daysLeft: Int,
    )

    data class Part(
        val id: String,
        val title: String,
        val detail: String,
        val percent: Int,
        val weight: Int,
        val route: String,
    ) {
        val done get() = percent >= 100
    }

    data class Report(
        val score: Int,
        val label: String,
        val parts: List<Part>,
        val next: Part?,
    )

    // ---- Pure scoring ----

    fun evaluate(examId: String, s: Signals): Report {
        val chPct = if (s.chaptersTotal <= 0) 0 else (s.chaptersDone * 100 / s.chaptersTotal).coerceIn(0, 100)
        val chPart = Part(
            id = "chapters",
            title = "Chapters",
            detail = if (s.chaptersTotal == 0) "No chapters added" else "${s.chaptersDone} of ${s.chaptersTotal} done",
            percent = chPct,
            weight = 35,
            route = "exam/$examId",
        )

        val rereadPct = when {
            s.chaptersDone == 0 -> 0
            s.rereadDue <= 0 -> 100
            else -> (100 - s.rereadDue * 25).coerceIn(10, 90)
        }
        val rereadDetail = when {
            s.chaptersDone == 0 -> "Finish one chapter first"
            s.rereadDue == 0 -> "All caught up"
            s.rereadDue == 1 -> "1 chapter due today"
            else -> "${s.rereadDue} chapters due today"
        }
        val rereadPart = Part("reread", "Re-read plan", rereadDetail, rereadPct, 15, "reread/$examId")

        val memPct = if (s.cardCount <= 0) 0 else (s.cardMemoryPercent ?: 0).coerceIn(0, 100)
        val memDetail = if (s.cardCount <= 0) "Make cards from a book page" else "${s.cardCount} ${if (s.cardCount == 1) "card" else "cards"}, $memPct% sure"
        val memPart = Part("memory", "Card memory", memDetail, memPct, 20, if (s.cardCount <= 0) "photo/$examId" else "cram/$examId")

        val checkPct = (s.bestCheckPercent ?: 0).coerceIn(0, 100)
        val checkDetail = when {
            s.bestCheckPercent == null -> if (s.cardCount > 0) "Try a blurt or practice test" else "Try a timed past paper"
            s.checkSource.isNotEmpty() -> "Best (${s.checkSource}): $checkPct%"
            else -> "Best check: $checkPct%"
        }
        val checkRoute = if (s.cardCount > 0) "blurt/$examId" else "paper/$examId"
        val checkPart = Part("recall", "Recall check", checkDetail, checkPct, 20, checkRoute)

        val kitFrac = if (s.kitTotal <= 0) 0 else (s.kitPacked * 100 / s.kitTotal).coerceIn(0, 100)
        val prepPct = (kitFrac * 0.5 + if (s.morningPlanned) 50.0 else 0.0).roundToInt().coerceIn(0, 100)
        val prepRoute = if (!s.morningPlanned) "morning/$examId" else "kit/$examId"
        val prepDetail = buildString {
            append("${s.kitPacked}/${s.kitTotal} packed")
            append(if (s.morningPlanned) " · morning planned" else " · no alarm plan yet")
        }
        val prepPart = Part("prep", "Exam-day prep", prepDetail, prepPct, 10, prepRoute)

        val parts = listOf(chPart, rereadPart, memPart, checkPart, prepPart)
        val totalWeight = parts.sumOf { it.weight }.coerceAtLeast(1)
        val score = (parts.sumOf { it.percent * it.weight } / totalWeight.toDouble()).roundToInt().coerceIn(0, 100)
        val label = when {
            score >= 85 -> "Ready to go"
            score >= 65 -> "Good shape"
            score >= 40 -> "Getting there"
            else -> "Just getting started"
        }

        // Next best action: prefer incomplete study items before logistics, unless exam is tomorrow or today.
        val open = parts.filter { !it.done }
        val next = if (s.daysLeft <= 1) {
            open.firstOrNull { it.id == "prep" } ?: open.minByOrNull { it.percent }
        } else {
            open.filter { it.id != "prep" }.minByOrNull { it.percent } ?: open.firstOrNull()
        }

        return Report(score, label, parts, next)
    }

    /** Picks the highest recall check percentage and its label. */
    fun bestCheck(checks: List<Pair<String, Int?>>): Pair<String, Int>? =
        checks.mapNotNull { (label, v) -> v?.let { label to it.coerceIn(0, 100) } }.maxByOrNull { it.second }

    // ---- Load from App state ----

    suspend fun load(e: Exams.Exam, today: LocalDate = Time.todayDate()): Report = withContext(Dispatchers.IO) {
        val now = Time.now()
        val cards = if (e.notes.isEmpty()) emptyList() else App.db.cards().ofVideos(e.notes.toList()).filter { !it.suspended }
        val avgMem = if (cards.isEmpty()) null else {
            val sum = cards.sumOf { c ->
                if (c.lastReview <= 0L || c.stability <= 0.0) 0.0
                else Fsrs.retrievability((now - c.lastReview) / DAY_MS, c.stability)
            }
            (sum / cards.size * 100.0).roundToInt().coerceIn(0, 100)
        }
        val best = bestCheck(
            listOf(
                "practice test" to Practice.scores(e.id).lastOrNull()?.percent,
                "past paper" to Paper.history(e.id).lastOrNull()?.percent,
                "blurt" to Blurt.last(e.id),
                "teach it back" to Teach.best(e.key),
            ),
        )
        val (packed, totalKit) = Kit.packed(e.id)
        val signals = Signals(
            chaptersDone = e.chapters.size - e.open.size,
            chaptersTotal = e.chapters.size,
            rereadDue = Reread.dueCount(e, today),
            cardCount = cards.size,
            cardMemoryPercent = avgMem,
            bestCheckPercent = best?.second,
            checkSource = best?.first ?: "",
            kitPacked = packed,
            kitTotal = totalKit,
            morningPlanned = Morning.has(e.id),
            daysLeft = e.daysLeft(today),
        )
        evaluate(e.id, signals)
    }
}
