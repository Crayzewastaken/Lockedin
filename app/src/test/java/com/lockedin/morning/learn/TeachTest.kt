package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TeachTest {
    private fun card(id: Long, front: String, back: String) =
        Card(id = id, videoId = "bio", kind = CardKind.FLASH, front = front, back = back)

    @Test fun hardWordsFlagsJargonAndIgnoresCommonWords() {
        val text = "Photosynthesis is important because everything works together with mitochondria and chlorophyll."
        val hard = Teach.hardWords(text)
        assertTrue(hard.contains("photosynthesis"))
        assertTrue(hard.contains("mitochondria"))
        assertTrue(hard.contains("chlorophyll"))
        assertFalse(hard.contains("everything"))
        assertFalse(hard.contains("important"))
        assertFalse(hard.contains("together"))
    }

    @Test fun detectsExamplesAndLongSentences() {
        assertTrue(Teach.hasExample("Think of a cell like a tiny kitchen."))
        assertTrue(Teach.hasExample("For example, plants turn sun into food."))
        assertFalse(Teach.hasExample("Cells store energy and divide."))

        val long = "This is a very long sentence that keeps going and going without taking any pause so a young learner quickly gets lost trying to track every piece of it."
        assertEquals(1, Teach.sentences(long).count { Teach.wordCount(it) > Teach.MAX_SENTENCE_WORDS })
        assertEquals(2, Teach.sentences("Short one. Another short one!").size)
    }

    @Test fun simplerDraftScoresHigherThanJargonDraft() {
        val rough = "Photosynthesis uses electrochemical phosphorylation inside chloroplasts to synthesize carbohydrates through complicated metabolic pathways that convert photons into chemical storage molecules."
        val clear = "Plants make their own food using sunlight. Think of a leaf like a tiny kitchen. It takes in sun, water and air, and turns them into sugar for energy."
        val r1 = Teach.analyze(rough)
        val r2 = Teach.analyze(clear)
        assertTrue("Expected clear (${r2.clarity}) > rough (${r1.clarity})", r2.clarity > r1.clarity)
        assertTrue(r1.hardWords.isNotEmpty())
        assertFalse(r1.hasExample)
        assertTrue(r2.hasExample)
        assertEquals(0, r2.longSentences)
    }

    @Test fun offlineQuestionsTargetGapsAndMissedCards() {
        val cards = listOf(card(1L, "Where does respiration happen?", "Mitochondria"))
        val r = Teach.analyze("Photosynthesis makes sugar from sunlight.", cards)
        assertEquals(1, r.missedCards.size)
        assertEquals(3, r.questions.size)
        assertTrue(r.questions.any { it.contains("Where does respiration happen") })
        assertTrue(r.questions.any { it.contains("photosynthesis") })
        assertTrue(r.questions.any { it.contains("example", ignoreCase = true) })
    }

    @Test fun bestScoreNeverGoesDown() {
        assertNull(Teach.bestOf("", "bio"))
        var raw = Teach.putBest("", "bio", 62)
        assertEquals(62, Teach.bestOf(raw, "bio"))
        raw = Teach.putBest(raw, "bio", 88)
        assertEquals(88, Teach.bestOf(raw, "bio"))
        raw = Teach.putBest(raw, "bio", 50)
        assertEquals(88, Teach.bestOf(raw, "bio"))
        raw = Teach.putBest(raw, "chem", 75)
        assertEquals(88, Teach.bestOf(raw, "bio"))
        assertEquals(75, Teach.bestOf(raw, "chem"))
    }
}
