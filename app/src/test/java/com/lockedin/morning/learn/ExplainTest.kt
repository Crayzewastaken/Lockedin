package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplainTest {
    private fun flash(front: String, back: String) = Card(videoId = "bio", kind = CardKind.FLASH, front = front, back = back)
    private fun mcq(front: String, options: String, answer: Int, fallback: String = "") =
        Card(videoId = "bio", kind = CardKind.MCQ, front = front, back = fallback, options = options, answer = answer)

    @Test fun wordsExtractsDigitsAndNonStopWords() {
        val w = Explain.words("Cells divide into 2 identical cells because of mitosis!")
        assertEquals(listOf("cells", "divide", "into", "2", "identical", "mitosis"), w)
    }

    @Test fun answerUsesMcqOptionOrFallsBackToBack() {
        assertEquals("Mitochondria", Explain.answer(flash("Powerhouse?", "Mitochondria")))
        assertEquals("Green", Explain.answer(mcq("Color?", "Red\nGreen\nBlue", 1, "fallback")))
        assertEquals("fallback", Explain.answer(mcq("Color?", "Red\nGreen", 9, "fallback")))
    }

    @Test fun coversMatchesStemsAndProtectsDigits() {
        val cellCard = flash("What happens?", "Cells dividing rapidly")
        assertTrue(Explain.covers(Explain.words("A cell divides fast"), cellCard))
        assertFalse(Explain.covers(Explain.words("Nothing related here"), cellCard))

        // Different numbers must not stem-match each other.
        val numCard = flash("How many chromosomes?", "46 chromosomes")
        assertFalse(Explain.covers(Explain.words("45"), numCard))
        assertTrue(Explain.covers(Explain.words("Humans have 46"), numCard))

        // When answer has only stop/short words, falls back to checking the question's words.
        val shortAns = flash("Mitosis happens where?", "Yes")
        assertTrue(Explain.covers(Explain.words("Mitosis happens"), shortAns))
    }
}
