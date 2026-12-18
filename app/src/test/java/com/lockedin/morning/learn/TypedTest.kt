package com.lockedin.morning.learn

import com.lockedin.morning.core.Pocket
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedTest {
    @Test fun forgivesCaseAccentsAndArticles() {
        assertEquals(Typed.RIGHT, Typed.score("the mitochondria", "Mitochondria"))
        assertEquals(Typed.RIGHT, Typed.score("Bogota", "Bogotá."))
        assertEquals(Typed.RIGHT, Typed.score("photosinthesis", "Photosynthesis"))
    }

    @Test fun choicesAndCloseAnswers() {
        assertEquals(Typed.RIGHT, Typed.score("water", "H2O / water"))
        assertEquals(Typed.CLOSE, Typed.score("cel", "cell"))
        assertEquals(Typed.CLOSE, Typed.score("energy from sunlight in plants", "Plants make energy from sunlight"))
        assertEquals(Typed.WRONG, Typed.score("1914", "1939"))
        assertEquals(Typed.WRONG, Typed.score("", "cell"))
    }

    @Test fun ratingFollowsResult() {
        assertEquals(Fsrs.GOOD, Typed.rating(Typed.RIGHT))
        assertEquals(Fsrs.HARD, Typed.rating(Typed.CLOSE))
        assertEquals(Fsrs.AGAIN, Typed.rating(Typed.WRONG))
        assertFalse(Typed.fits("x".repeat(Typed.MAX + 1)))
    }

    @Test fun pocketOnlyInTheDayAndAfterTheGap() {
        val h = 3_600_000L
        assertTrue(Pocket.due(10 * h, 10, 0L, 3))
        assertFalse(Pocket.due(10 * h, 22, 0L, 3))
        assertFalse(Pocket.due(10 * h, 10, 8 * h, 3))
        assertTrue(Pocket.due(11 * h, 12, 8 * h, 3))
    }
}
