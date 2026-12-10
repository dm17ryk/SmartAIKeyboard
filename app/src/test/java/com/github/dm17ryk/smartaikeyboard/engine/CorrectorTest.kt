package com.github.dm17ryk.smartaikeyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectorTest {

    private val en = TestData.corrector("en")
    private val ru = TestData.corrector("ru")
    private val he = TestData.corrector("he")

    // ------------------------------------------------------------ geometry

    @Test
    fun `neighbour keys are closer than distant keys`() {
        val g = TestData.geometry("en")
        assertEquals(1.0, g.distance('q', 'w')!!, 0.01)
        assertTrue(g.distance('q', 'p')!! > 8)
        assertTrue(g.spaceDistance('b')!! < g.spaceDistance('q')!!)
    }

    // ------------------------------------------------------------ single-word corrections

    @Test
    fun `neighbour-key typos are auto-corrected`() {
        assertEquals("hello", en.correct("hrllo").autoCorrection)
        assertEquals("привет", ru.correct("привкт").autoCorrection)
    }

    @Test
    fun `missing, doubled and swapped letters are auto-corrected`() {
        assertEquals("the", en.correct("teh").autoCorrection)
        assertEquals("пожалуйста", ru.correct("пожлуйста").autoCorrection)
        assertEquals("спасибо", ru.correct("спассибо").autoCorrection)
    }

    @Test
    fun `known words are never auto-corrected`() {
        for (w in listOf("the", "form", "мама", "ты", "то", "שלום")) {
            val c = listOf(en, ru, he).first { it.isKnown(w) }
            assertNull("$w must stay", c.correct(w).autoCorrection)
        }
    }

    @Test
    fun `capitalisation of the typed word is kept`() {
        assertEquals("Hello", en.correct("Hrllo").autoCorrection)
        assertEquals("ПРИВЕТ", ru.correct("ПРИВКТ").autoCorrection)
    }

    @Test
    fun `hebrew final letter forms and neighbour keys`() {
        assertEquals("שלום", he.correct("שלומ").autoCorrection)
        assertEquals("תודה", he.correct("תודנ").autoCorrection)
    }

    @Test
    fun `suggestions include completions of a word in progress`() {
        val texts = ru.correct("спаси").suggestions.map { it.text }
        assertTrue(texts.toString(), "спасибо" in texts)
    }

    // ------------------------------------------------------------ space errors

    @Test
    fun `glued words are split`() {
        assertEquals("привет как", ru.correct("приветкак").autoCorrection)
        assertEquals("hello world", en.correct("helloworld").autoCorrection)
    }

    @Test
    fun `accidental space inside a word is merged`() {
        assertEquals("привет", ru.tryMerge("пр", "ивет"))
        assertEquals("hello", en.tryMerge("hel", "lo"))
    }

    @Test
    fun `space hit instead of a bottom-row letter is merged`() {
        assertEquals("спасибо", ru.tryMerge("спаси", "о"))
    }

    @Test
    fun `two real words are not merged`() {
        assertNull(ru.tryMerge("и", "так"))
        assertNull(en.tryMerge("i", "am"))
        assertNull(ru.tryMerge("как", "дела"))
    }

    // ------------------------------------------------------------ personal words

    @Test
    fun `user words stop being corrected`() {
        val c = TestData.corrector("ru")
        val typed = "шломик"
        c.addUserWord(typed)
        assertTrue(c.isKnown(typed))
        assertNull(c.correct(typed).autoCorrection)
    }

    @Test
    fun `a dictionary word the user kept is not real-word corrected again`() {
        val c = TestData.corrector("en")
        assertEquals("graduates", c.correct("graduated", "university").autoCorrection)
        c.addUserWord("graduated")
        assertNull(c.correct("graduated", "university").autoCorrection)
    }

    @Test
    fun `the letter model uses the longest history`() {
        // After "abc" only "d" was seen; a 3-letter history must tell "abcd" from "abcz".
        val model = CharModel.train(listOf("abcd", "xbcz"))
        assertTrue(model.logProb("abcd") > model.logProb("abcz") + 1.0)
    }

    @Test
    fun `learned words carry over to a rebuilt corrector`() {
        val first = TestData.corrector("en")
        first.addUserWord("graduated") // a dictionary word kept as typed
        first.addUserWord("Zorbly")    // an unknown word
        assertEquals(listOf("graduated", "zorbly"), first.learnedWords())

        val rebuilt = TestData.corrector("en")
        first.learnedWords().forEach(rebuilt::addUserWord)
        assertNull(rebuilt.correct("graduated", "university").autoCorrection)
        assertTrue(rebuilt.isKnown("zorbly"))
    }
}
