package com.lockedin.morning.learn

import com.lockedin.morning.core.Crash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotesTest {
    @Test fun `finds a shared link but leaves long text alone`() {
        assertEquals("https://a.com/x", Notes.linkIn("Nice read https://a.com/x."))
        assertNull(Notes.linkIn("word ".repeat(200) + "https://a.com"))
        assertNull(Notes.linkIn("no link here"))
    }

    @Test fun `takes the article and drops menus and scripts`() {
        val body = "<p>The heart pumps blood &amp; oxygen&nbsp;around the body.</p>".repeat(30)
        val html = "<html><head><title>Heart &#8211; facts</title></head><body><nav>Home Login</nav><script>var x='<p>bad</p>'</script>" +
            "<article><h1>Heart</h1>$body</article><footer>Cookies</footer></body></html>"
        val t = Notes.htmlText(html)
        assertTrue(t.startsWith("Heart\nThe heart pumps blood & oxygen around the body."))
        for (bad in listOf("Login", "bad", "Cookies", "<", "&amp;")) assertFalse(bad, bad in t)
        assertEquals("Heart – facts", Notes.titleOf(html))
    }

    @Test fun `drops the sources of a page`() {
        val t = Notes.withoutSources("Sleep\nSee also\nGood sleep matters.[12]\nIt helps memory.\nAnd mood.\nReferences\nSmith 2014")
        assertEquals("Sleep\nSee also\nGood sleep matters.\nIt helps memory.\nAnd mood.", t)
    }

    @Test fun `joins words that a PDF breaks`() = assertEquals("photosynthesis works\nnext", Notes.tidy("photo-\nsynthesis   works\n\n\n next "))

    @Test fun `a plain text gets a quiz without AI`() {
        val topics = listOf("Photosynthesis", "Respiration", "Evaporation", "Condensation", "Transpiration", "Fermentation", "Germination", "Pollination", "Digestion", "Circulation")
        val text = topics.joinToString(" ") { "$it happens slowly inside living organisms, and scientists carefully measured $it during ${it.length}00 separate laboratory experiments across several different countries." }
        val p = Ai.builtIn(text, 5, note = true)
        assertNotNull(p)
        assertTrue(p!!.questions.size >= 3)
        p.questions.forEach { assertEquals("", it.at); assertFalse("at )" in it.explain || "(at" in it.explain); assertEquals(4, it.options.size) }
    }

    @Test fun `a crash report cuts long messages and keeps the cause`() {
        val t = Crash.text(RuntimeException("a".repeat(500), IllegalStateException("inner")))
        assertTrue("Caused by: java.lang.IllegalStateException: inner" in t)
        assertFalse("a".repeat(121) in t)
        assertTrue(t.length <= 6000)
    }
}
