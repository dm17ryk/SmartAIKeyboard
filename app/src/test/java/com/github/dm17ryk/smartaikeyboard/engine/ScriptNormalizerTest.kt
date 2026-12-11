package com.github.dm17ryk.smartaikeyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.lang.Character.UnicodeScript

/** Words typed across a language switch are put in one alphabet when look-alikes allow it (#245). */
class ScriptNormalizerTest {

    private fun normalize(word: String, preferred: UnicodeScript? = null) = ScriptNormalizer.normalize(word, preferred)

    @Test
    fun `Cyrillic look-alikes in a Latin word become Latin`() {
        assertEquals("shoot", normalize("shооt")) // two Cyrillic о
        assertEquals("rock'n'roll", normalize("rоck'n'rоll"))
    }

    @Test
    fun `Latin look-alikes in a Cyrillic word become Cyrillic`() {
        assertEquals("сок", normalize("сoк")) // Latin o
        assertEquals("привет", normalize("привeт")) // Latin e
        assertEquals("хорошо", normalize("xорошo")) // Latin x and o
    }

    @Test
    fun `capital look-alikes are replaced too`() {
        assertEquals("HOME", normalize("HОME")) // Cyrillic О
        assertEquals("МОСКВА", normalize("МОСКВA")) // Latin A
        assertEquals("Тест", normalize("Tест")) // Latin T
    }

    @Test
    fun `a word that really mixes alphabets stays as typed`() {
        assertEquals("shжt", normalize("shжt")) // Cyrillic ж has no Latin look-alike
        assertEquals("сlон", normalize("сlон")) // Latin l has no Cyrillic look-alike
    }

    @Test
    fun `alphabets that meet at a hyphen or an apostrophe stay apart`() {
        assertEquals("SMS-ку", normalize("SMS-ку"))
        assertEquals("iPhone'а", normalize("iPhone'а"))
        assertEquals("iPhone-а", normalize("iPhоne-а")) // only the run with the stray о is put right
    }

    @Test
    fun `a word in one alphabet is never changed`() {
        for (word in listOf("shoot", "привет", "שלום", "сок", "", "100%", "за́мок")) assertEquals(word, normalize(word))
    }

    @Test
    fun `Hebrew mixed with another alphabet stays as typed`() {
        assertEquals("שלוםo", normalize("שלוםo"))
        assertEquals("okоש", normalize("okоש"))
    }

    @Test
    fun `a tie goes to the keyboard's alphabet`() {
        val word = "shоо" // two Latin letters, two Cyrillic
        assertEquals("shoo", normalize(word, UnicodeScript.LATIN))
        assertEquals("no look-alike for s and h", word, normalize(word, UnicodeScript.CYRILLIC))
        assertEquals("no alphabet to prefer", word, normalize(word))
    }

    @Test
    fun `the main alphabet of a layout's letters`() {
        assertEquals(UnicodeScript.LATIN, ScriptNormalizer.mainScript(listOf("q", "w", "e", "'", ".")))
        assertEquals(UnicodeScript.CYRILLIC, ScriptNormalizer.mainScript(listOf("й", "ц", "у", ",")))
        assertEquals(UnicodeScript.HEBREW, ScriptNormalizer.mainScript(listOf("ק", "ר", "א")))
        assertNull(ScriptNormalizer.mainScript(listOf("1", "2", "?")))
    }
}
