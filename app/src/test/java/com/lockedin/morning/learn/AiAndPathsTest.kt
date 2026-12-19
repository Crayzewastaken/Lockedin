package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiAndPathsTest {
    // ---- Ai pure helpers

    @Test fun sentencesGroupsShortOnesAndCapsLength() {
        val short = "One two three. Four five six. Seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen."
        val s = Ai.sentences(short)
        assertEquals(1, s.size)
        assertEquals(16, s[0].size)

        val giant = (1..60).joinToString(" ") { "word$it" } + "."
        assertEquals(45, Ai.sentences(giant).first().size)
    }

    @Test fun fitLeavesShortTextAndSamplesLongText() {
        assertEquals("short text", Ai.fit("short text", 100))
        val long = (0 until 1200).joinToString("") { if (it < 100) "A" else if (it >= 1100) "Z" else "m" }
        val shrunk = Ai.fit(long, 240)
        assertTrue(shrunk.startsWith("AAA"))
        assertTrue(shrunk.contains("ZZZ"))
        assertTrue(shrunk.contains("\n…\n"))
        assertTrue(shrunk.length < long.length)
    }

    @Test fun builtInQuizRequiresEnoughSegmentsAndBuildsValidMcqs() {
        assertNull(Ai.builtIn("Too short to make any quiz.", 3, note = true))

        val transcript = """
            [0:00] Scientists carefully investigate cellular respiration inside living mitochondria during aerobic metabolism across diverse mammalian organisms every single day.
            [0:40] Chlorophyll pigments efficiently absorb sunlight wavelengths across chloroplasts while producing carbohydrate molecules and releasing atmospheric oxygen continuously.
            [1:20] Genetic mutations sometimes introduce structural variations inside chromosomes that natural selection evaluates across changing environmental pressures everywhere.
            [2:00] Tectonic collisions gradually elevate mountainous geological formations while volcanic eruptions redistribute subterranean minerals across oceanic continents.
        """.trimIndent()
        val pack = Ai.builtIn(transcript, 4)
        assertNotNull(pack)
        assertEquals("Built-in", pack!!.by)
        assertTrue(pack.questions.size >= 3)
        assertEquals(pack.questions.size, pack.flashcards.size)
        for (q in pack.questions) {
            assertEquals(4, q.options.size)
            assertEquals(4, q.options.distinct().size)
            assertTrue(q.answer in 0..3)
            assertTrue(q.q.contains("_____"))
        }
    }

    // ---- Paths

    @Test fun builtInPathsHaveUniqueIdsAndWellFormedUnits() {
        assertTrue(Paths.BUILT_IN.size >= 5)
        val ids = Paths.BUILT_IN.map { it.id }
        assertEquals(ids.size, ids.distinct().size)
        for (p in Paths.BUILT_IN) {
            assertTrue(p.title.isNotBlank())
            assertTrue(p.emoji.isNotBlank())
            assertTrue(p.about.isNotBlank())
            assertTrue("${p.id} should have at least 8 units", p.units.size >= 8)
            assertTrue(p.units.all { it.title.isNotBlank() && it.query.isNotBlank() })
            assertEquals("path:${p.id}:2", Paths.tag(p, 2))
        }
    }
}
