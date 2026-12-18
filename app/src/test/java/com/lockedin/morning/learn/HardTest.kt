package com.lockedin.morning.learn

import com.lockedin.morning.data.Card
import com.lockedin.morning.data.CardKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HardTest {
    private fun card(lapses: Int, suspended: Boolean = false) = Card(videoId = "v", kind = CardKind.FLASH, front = "Q", back = "A", lapses = lapses, suspended = suspended, state = 2, reps = 9)

    @Test fun hardAfterThreeLapses() {
        assertFalse(Hard.isHard(card(2)))
        assertTrue(Hard.isHard(card(3)))
        assertFalse(Hard.isHard(card(5, suspended = true)))
    }

    @Test fun freshStartsAgain() {
        val f = Hard.fresh(card(4), front = " New ", back = "B ")
        assertEquals("New", f.front); assertEquals("B", f.back)
        assertEquals(0, f.lapses); assertEquals(0, f.state); assertEquals(0, f.reps)
    }

    @Test fun parseSplitReply() {
        val raw = "Sure!\n```json\n[{\"front\":\"What is A?\",\"back\":\"1\"},{\"front\":\"\",\"back\":\"x\"},{\"front\":\"What is B?\",\"back\":\"2\"}]\n```"
        assertEquals(listOf("What is A?" to "1", "What is B?" to "2"), Hard.parse(raw))
        assertEquals(emptyList<Pair<String, String>>(), Hard.parse("no json"))
    }
}
