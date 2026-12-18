package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BlurtTest {
    private val text = "Photosynthesis happens in the chloroplast. Plants make glucose from carbon dioxide and water. " +
        "Mitocondria make ATP. The war ended in 1945."

    @Test fun findsSingleWords() {
        assertTrue(Blurt.covered(text, "chloroplasts"))
        assertTrue(Blurt.covered(text, "Glucose"))
        assertTrue(Blurt.covered(text, "ATP"))
        assertTrue(Blurt.covered(text, "1945"))
    }

    @Test fun smallSpellingErrorsCount() = assertTrue(Blurt.covered(text, "mitochondria"))

    @Test fun choicesCount() = assertTrue(Blurt.covered(text, "sugar / glucose"))

    @Test fun shortAnswersNeedAllKeyWords() {
        assertTrue(Blurt.covered(text, "carbon dioxide"))
        assertFalse(Blurt.covered(text, "carbon monoxide"))
    }

    @Test fun longAnswersNeedMostKeyWords() {
        assertTrue(Blurt.covered(text, "Plants turn carbon dioxide and water into glucose"))
        assertFalse(Blurt.covered(text, "The ribosome reads messenger RNA to build proteins"))
    }

    @Test fun missingAndEmpty() {
        assertFalse(Blurt.covered(text, "ribosome"))
        assertFalse(Blurt.covered("", "glucose"))
        assertFalse(Blurt.covered(text, ""))
    }

    @Test fun checkSplitsCards() {
        val cards = listOf(
            Card(videoId = "v", kind = CardKind.FLASH, front = "Where?", back = "chloroplast"),
            Card(videoId = "v", kind = CardKind.FLASH, front = "Reads RNA?", back = "ribosome"),
            Card(videoId = "v", kind = CardKind.MCQ, front = "Year?", back = "", options = "1939\n1945\n1918", answer = 1),
        )
        val c = Blurt.check(text, cards)
        assertEquals(2, c.hit.size)
        assertEquals(listOf("ribosome"), c.miss.map { it.back })
        assertEquals(66, c.percent)
    }
}
