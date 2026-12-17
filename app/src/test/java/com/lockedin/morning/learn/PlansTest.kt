package com.lockedin.morning.learn

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlansTest {
    private fun book(n: String) = Plans.BOOKS.indexOfFirst { it.name == n }
    private fun bible(a: String, b: String = a, per: Int = 1, pos: Int = 0) =
        Plans.range(book(a), book(b)).let { Plans.Plan("x", a, Plans.BIBLE, it.first, it.last, per, pos) }

    @Test fun theBibleHas1189Chapters() {
        assertEquals(66, Plans.BOOKS.size)
        assertEquals(929, Plans.BOOKS.take(Plans.OLD_BOOKS).sumOf { it.chapters })
        assertEquals(1189, Plans.BOOKS.sumOf { it.chapters })
        assertEquals(1..1189, Plans.range(0, 65))
    }

    @Test fun chapterNames() {
        assertEquals("John 1", bible("John").next())
        assertEquals("John 3–4", bible("John", per = 2, pos = 2).next())
        assertEquals("John 21", bible("John", per = 2, pos = 20).next())
        assertEquals("Psalm 23", bible("Psalms", pos = 22).next())
        assertEquals("Psalms 23–24", bible("Psalms", per = 2, pos = 22).next())
        assertEquals("Jude", bible("Jude").next())
        assertEquals("Jude – Revelation 2", bible("Jude", "Revelation", per = 3).next())
        assertEquals("Malachi 4 – Matthew 1", Plans.chapters(929, 930))
        assertEquals("Song of Songs 8", Plans.chapters(Plans.range(book("Song of Songs")).last, Plans.range(book("Song of Songs")).last))
        assertEquals("Revelation 22", Plans.chapters(1189, 1189))
    }

    @Test fun pagesAndProgress() {
        val p = Plans.Plan("x", "Biology", Plans.PAGES, 11, 45, 10)
        assertEquals("Biology, pages 11–20", p.next())
        assertEquals(4, p.sessions)
        assertNull(p.place())
        val q = p.copy(pos = 30)
        assertEquals("Biology, pages 41–45", q.next())
        assertEquals("page 40", q.place())
        assertEquals(35, q.end())
        val end = q.copy(pos = q.end())
        assertTrue(end.done)
        assertEquals(0, end.sessions)
        assertEquals("page 45", end.place())
        assertEquals("Biology, page 45", p.copy(pos = 34).next())
    }

    @Test fun simpleCards() {
        val c = Recall.builtIn("Mitochondria: the part of the cell that makes energy.\nJesus turned water into wine at a wedding in Cana. The war ended in 1945. Ok.")
        assertEquals(Recall.QA("Mitochondria", "the part of the cell that makes energy"), c[0])
        assertEquals("Cana", c[1].back)
        assertEquals("Jesus turned water into wine at a wedding in _____.", c[1].front)
        assertEquals(Recall.QA("The war ended in _____.", "1945"), c[2])
        assertEquals(3, c.size)
        // A verse number is not "word: meaning".
        assertEquals("loved", Recall.builtIn("John 3:16 says God loved us").let { if (it[0].front.contains("says")) "loved" else "bad" })
        assertTrue(Recall.builtIn("").isEmpty())
    }

    @Test fun savedPlans() {
        val l = listOf(bible("John", per = 2, pos = 3), Plans.Plan("y", "Bio \"2\"", Plans.PAGES, 1, 9, 3, created = "2026-12-17"))
        assertEquals(l, Plans.read(Plans.write(l)))
        assertTrue(Plans.read("oops").isEmpty())
        // A broken plan is left out: it would divide by zero.
        assertTrue(Plans.read(Plans.write(listOf(l[1].copy(per = 0)))).isEmpty())
    }

    @Test fun cardsFromTheAi() {
        val ok = "```json\n{\"cards\":[{\"front\":\"Who spoke about the light?\",\"back\":\"John\"},{\"front\":\"\",\"back\":\"x\"}]}\n```"
        assertEquals(listOf(Recall.QA("Who spoke about the light?", "John")), Recall.parse(ok))
        assertTrue(Recall.parse("{}").isEmpty())
        assertTrue(runCatching { Recall.parse("Sorry, I can't.") }.isFailure)
    }
}
