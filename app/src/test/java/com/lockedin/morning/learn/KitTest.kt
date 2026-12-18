package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KitTest {
    private fun names(json: String, id: String = "a") = Kit.parse(json, id).map { it.item }
    private fun ticked(json: String, id: String = "a") = Kit.parse(json, id).filter { it.ticked }.map { it.item }

    @Test fun defaultsWhenEmpty() {
        assertEquals(Kit.DEFAULTS, names(""))
        assertTrue(ticked("").isEmpty())
        assertEquals(0 to Kit.DEFAULTS.size, Kit.count("", "a"))
    }

    @Test fun toggleTicksAndUnticks() {
        val j = Kit.toggle("", "a", "Calculator")
        assertEquals(listOf("Calculator"), ticked(j))
        assertEquals(1 to Kit.DEFAULTS.size, Kit.count(j, "a"))
        assertTrue(ticked(Kit.toggle(j, "a", "Calculator")).isEmpty())
    }

    @Test fun examsAreSeparate() {
        val j = Kit.toggle("", "a", "Calculator")
        assertTrue(ticked(j, "b").isEmpty())
        assertEquals(Kit.DEFAULTS, names(j, "b"))
    }

    @Test fun addTrimsAndSkipsBlanksAndDuplicates() {
        var j = Kit.add("", "a", "  Ruler  ")
        assertEquals(Kit.DEFAULTS + "Ruler", names(j))
        j = Kit.add(j, "a", "   ")
        j = Kit.add(j, "a", "ruler")
        j = Kit.add(j, "a", "Calculator")
        assertEquals(Kit.DEFAULTS + "Ruler", names(j))
    }

    @Test fun removeDropsItemAndKeepsOthers() {
        var j = Kit.toggle("", "a", "Student ID")
        j = Kit.remove(j, "a", "Calculator")
        assertFalse("Calculator" in names(j))
        assertEquals(Kit.DEFAULTS.size - 1, names(j).size)
        assertEquals(listOf("Student ID"), ticked(j))
    }

    @Test fun resetUnticksAll() {
        var j = Kit.toggle("", "a", "Student ID")
        j = Kit.toggle(j, "a", "Water bottle")
        j = Kit.reset(j, "a")
        assertTrue(ticked(j).isEmpty())
        assertEquals(Kit.DEFAULTS, names(j))
    }

    @Test fun badJsonFallsBackToDefaults() {
        for (bad in listOf("{", "not json", "[]", "{\"a\":5}", "{\"a\":{\"items\":\"x\"}}", "null")) {
            assertEquals(bad, Kit.DEFAULTS, names(bad))
            assertEquals(Kit.DEFAULTS.size - 0, Kit.count(bad, "a").second)
        }
        assertEquals(listOf("Ruler"), ticked(Kit.toggle(Kit.add("{", "a", "Ruler"), "a", "Ruler")))
    }
}
