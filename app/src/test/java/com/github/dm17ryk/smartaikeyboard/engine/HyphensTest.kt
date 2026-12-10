package com.github.dm17ryk.smartaikeyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hyphenated words typed without the hyphen or with a space for it (#177). */
class HyphensTest {

    private val ru = TestData.corrector("ru")
    private val en = TestData.corrector("en")

    @Test
    fun `a hyphenated word typed as one word gets its hyphen back`() {
        val cases = listOf(
            "ктото" to "кто-то", "гдето" to "где-то", "изза" to "из-за", "вопервых" to "во-первых",
            "чтото" to "что-то", "коечто" to "кое-что", "когдалибо" to "когда-либо",
            "гденибудь" to "где-нибудь", "попрежнему" to "по-прежнему", "Ктото" to "Кто-то",
        )
        for ((typed, expected) in cases) for (context in listOf(null, BigramModel.START, "и")) {
            val result = ru.correct(typed, context)
            assertEquals("$typed after $context", expected, result.autoCorrection)
            assertEquals("$typed after $context", expected, result.suggestions.first().text)
        }
    }

    @Test
    fun `a missing hyphen next to a typo is put back too`() {
        assertEquals("по-русски", ru.correct("поруски").autoCorrection)
        assertEquals("кто-то", ru.correct("ктотл").autoCorrection)
    }

    @Test
    fun `words split by a space are joined with a hyphen`() {
        val cases = listOf(
            listOf("кто", "то") to "кто-то", listOf("где", "то") to "где-то", listOf("из", "за") to "из-за",
            listOf("по", "русски") to "по-русски", listOf("во", "первых") to "во-первых",
            listOf("Кто", "то") to "Кто-то",
        )
        for ((parts, expected) in cases) for (context in listOf(null, BigramModel.START, "он")) {
            assertEquals("$parts after $context", expected, ru.tryMerge(parts, context))
        }
    }

    @Test
    fun `real-word pairs stay as typed and so-called так-же is never produced`() {
        for (word in listOf("также", "тоже", "чтобы", "зато")) for (context in listOf(null, "я", "и")) {
            val result = ru.correct(word, context)
            assertNull("$word after $context", result.autoCorrection)
            assertTrue("$word after $context: ${result.suggestions}", result.suggestions.none { it.text.contains('-') })
        }
        for (pair in listOf(listOf("так", "же"), listOf("то", "же"), listOf("что", "бы"), listOf("за", "то"))) {
            // Joining two real words into one ("я то же" -> "я тоже") stays the bigram model's
            // real-word choice, as before; a hyphen never comes into it.
            for (context in listOf(null, BigramModel.START, "я")) {
                val merged = ru.tryMerge(pair, context)
                assertTrue("$pair after $context: $merged", merged == null || merged == pair.joinToString(""))
            }
            assertNull("$pair", ru.hyphenWord(pair))
        }
        assertNull(ru.tryMerge(listOf("так", "же"), "я"))
        // Typos around "также" still find "также", never the subtitle typo "так-же" of the dictionary.
        for (typo in listOf("такде", "тпкже", "тагже", "такжн")) {
            val result = ru.correct(typo, "я")
            assertTrue("$typo: ${result.suggestions}", result.suggestions.none { it.text == "так-же" })
            assertFalse(result.autoCorrection == "так-же")
        }
    }

    @Test
    fun `english follows its dictionary`() {
        // "e-mail" (8903) and "email" (6010) are both common: the dictionary does not prefer one.
        assertNull(en.correct("email").autoCorrection)
        assertEquals("x-ray", en.correct("xray").autoCorrection)
        assertEquals("t-shirt", en.correct("tshirt").autoCorrection)
        // "e mail" may still be an accidental space in "email", never "e-mail" the dictionary does not prefer.
        assertTrue(en.tryMerge(listOf("e", "mail")) != "e-mail")
        // "broke down" and "well known" ("it is well known") are real words apart.
        assertNull(en.tryMerge(listOf("broke", "down"), "car"))
    }

    @Test
    fun `the dash typed for a hyphen is looked up by parts`() {
        assertEquals("кто-то", ru.hyphenWord(listOf("кто", "то")))
        assertEquals("Из-за", ru.hyphenWord(listOf("Из", "за")))
        assertNull(ru.hyphenWord(listOf("москва", "петербург")))
        // Each letter keeps the case it was typed in.
        assertEquals("Нью-Йорк", ru.hyphenWord(listOf("Нью", "Йорк")))
        assertEquals("Нью-Йорк", ru.correct("НьюЙорк").autoCorrection)
        assertEquals("КТО-ТО", ru.correct("КТОТО").autoCorrection)
    }

    @Test
    fun `stammers are not hyphenated and Hebrew gets no hyphens back`() {
        assertEquals("нет", ru.correct("ннет", "его").autoCorrection)
        assertEquals("меня", ru.correct("мменя", "прошу").autoCorrection)
        assertEquals("will", en.correct("wwill", "he").autoCorrection)
        assertTrue(ru.correct("чтоо", "думаете").suggestions.none { it.text == "что-о" })
        assertNull(Hyphens(TestData.lexicon("ru"), null).ofJoined("ктото"))
        assertNull(Languages.hyphenParticles("he"))
    }

    @Test
    fun `the hyphen index is quick to build and to ask`() {
        for (lang in listOf("ru", "en")) {
            val lexicon = TestData.lexicon(lang)
            val particles = Languages.hyphenParticles(lang)
            Hyphens(lexicon, particles) // warm-up
            val t0 = System.nanoTime()
            val hyphens = Hyphens(lexicon, particles)
            val buildMs = (System.nanoTime() - t0) / 1e6
            val inputs = (0 until minOf(QUERIES, lexicon.size)).map { lexicon.word(it).replace("-", "") }
            val t1 = System.nanoTime()
            inputs.forEach { hyphens.ofJoined(it); hyphens.isDominated(it) }
            val perWordUs = (System.nanoTime() - t1) / 1e3 / inputs.size
            println("HYPHENS %s: index built in %.1f ms (on the loader thread), %.2f us per typed word".format(lang, buildMs, perWordUs))
            assertTrue("$lang build $buildMs ms", buildMs < MAX_BUILD_MS)
            assertTrue("$lang $perWordUs us per word", perWordUs < MAX_WORD_US)
        }
    }

    private companion object {
        const val QUERIES = 20000
        /** Desktop JVM guards with a wide margin for slow CI machines. */
        const val MAX_BUILD_MS = 1000.0
        const val MAX_WORD_US = 50.0
    }

    @Test
    fun `particles go on a base the dictionary writes with two particles`() {
        val lexicon = Lexicon.build(mapOf(
            "кто" to 5000L, "то" to 5000L, "кто-нибудь" to 100L, "кто-либо" to 50L, "ктото" to 1L,
            "чьего" to 50L, "чьего-нибудь" to 5L, "чьего-либо" to 3L,
            "за" to 5000L, "зато" to 300L, "за-то" to 1L,
            "так" to 3000L, "же" to 2000L, "также" to 800L, "так-же" to 2L,
            "кое-что" to 40L, "что-либо" to 30L, "что" to 6000L, "лето" to 400L,
            "это" to 9000L, "это-то" to 20L, "вот" to 4000L, "вот-вот" to 30L,
        ))
        val hyphens = Hyphens(lexicon, Languages.hyphenParticles("ru"))
        assertEquals("кто-то", hyphens.ofJoined("ктото")) // a rare typo of a known base
        assertEquals("чьего-то", hyphens.ofJoined("чьегото"))
        assertEquals("кое-кто", hyphens.ofJoined("коекто"))
        assertEquals("кое-что", hyphens.ofJoined("коечто"))
        assertEquals("что-нибудь", hyphens.ofJoined("чтонибудь"))
        // A common word is never split into a base and a particle, and the dictionary's typos lose.
        assertNull(hyphens.ofJoined("зато"))
        assertNull(hyphens.ofJoined("также"))
        assertNull(hyphens.ofJoined("лето"))
        assertNull(hyphens.ofJoined("абвгто"))
        assertNull(hyphens.ofParts(listOf("так", "же")))
        assertTrue(hyphens.isDominated("так-же"))
        assertFalse(hyphens.isDominated("кто-нибудь"))
        // The emphatic "-то" goes on any word: "это" takes one particle only and is no base.
        assertNull(hyphens.ofJoined("этолибо"))
        assertTrue(hyphens.isSpaceMisspelling(listOf("кто", "нибудь"), "кто-нибудь"))
        assertTrue(hyphens.isSpaceMisspelling(listOf("кое", "что"), "кое-что"))
        assertFalse(hyphens.isSpaceMisspelling(listOf("это", "то"), "это-то"))
        assertFalse(hyphens.isSpaceMisspelling(listOf("вот", "вот"), "вот-вот"))
        // Other languages have no particles: only the dictionary's own words.
        assertNull(Hyphens(lexicon, HyphenParticles.NONE).ofJoined("чьегото"))
        assertEquals("чьего-либо", Hyphens(lexicon, HyphenParticles.NONE).ofJoined("чьеголибо"))
    }
}
