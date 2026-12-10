package com.github.dm17ryk.smartaikeyboard.engine

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhrasesTest {

    private fun file(lang: String) = File(TestData.resourceDir.parentFile.parentFile, "main/assets/phrases/$lang.txt")

    private fun list(lang: String): Phrases = file(lang).bufferedReader(Charsets.UTF_8).use { Phrases.load(it) }

    private val en = list("en")
    private val ru = list("ru")
    private val he = list("he")

    @Test
    fun `every list loads and no phrase has a comma or end mark inside`() {
        for ((lang, phrases) in listOf("en" to en, "ru" to ru, "he" to he)) assertTrue(lang, phrases.size >= 30)
        for (lang in listOf("en", "ru", "he")) {
            val lines = file(lang).readLines(Charsets.UTF_8).map { it.substringBefore('#').trim() }.filter { it.isNotEmpty() }
            for (line in lines) {
                val words = line.split(' ')
                assertTrue("$lang: $line", words.size >= 2)
                // A typed comma or period ends the match, so a phrase with one inside could never finish.
                assertFalse("$lang: $line", words.dropLast(1).any { w -> w.last() in "?!.," })
                // Lowercase, as in the middle of a sentence; only the English "I" keeps its capital.
                assertEquals("$lang: $line", line, line.lowercase().replace(Regex("\\bi\\b"), "I"))
            }
        }
    }

    @Test
    fun `the first letters of a phrase offer the whole phrase`() {
        assertEquals("доброе утро", ru.complete(emptyList(), "доб"))
        assertEquals("добрый день", ru.complete(emptyList(), "добры"))
        assertEquals("вечер", ru.complete(listOf("добрый"), "в"))
        assertEquals("good morning", en.complete(emptyList(), "good"))
        assertEquals("בוקר טוב", he.complete(emptyList(), "בוק"))
    }

    @Test
    fun `a capital typed first carries over`() {
        assertEquals("Доброе утро", ru.complete(emptyList(), "Доб"))
        assertEquals("Good morning", en.complete(emptyList(), "Goo"))
        assertEquals("Дела?", ru.complete(listOf("Как"), "Д"))
    }

    @Test
    fun `fewer than three letters of a first word offer nothing`() {
        assertNull(ru.complete(emptyList(), "до"))
        assertNull(en.complete(emptyList(), "i"))
        assertNull(en.complete(emptyList(), "no"))
        assertNull(he.complete(emptyList(), "מה"))
    }

    @Test
    fun `the words typed before finish the phrase they start`() {
        assertEquals("дела?", ru.complete(listOf("как"), "д"))
        assertEquals("ты?", ru.complete(listOf("Как"), "т"))
        assertEquals("тебя дела?", ru.complete(listOf("как", "у"), "т"))
        assertEquals("are you?", en.complete(listOf("how"), "a"))
        assertEquals("doing?", en.complete(listOf("how", "are", "you"), "d"))
        assertEquals("love you", en.complete(listOf("I"), "l"))
        assertEquals("on my way", en.complete(listOf("I’m"), "o"))
        assertEquals("שלומך?", he.complete(listOf("מה"), "ש"))
        assertEquals("טוב", he.complete(listOf("בוקר"), "ט"))
    }

    @Test
    fun `the longest match with the words before wins`() {
        // "are you sure" comes first in the list, but "how are you?" matches two typed words, not one.
        val phrases = Phrases(listOf("are you sure", "how are you?"))
        assertEquals("you?", phrases.complete(listOf("how", "are"), "y"))
        assertEquals("you sure", phrases.complete(listOf("so", "are"), "y"))
        assertEquals("тебе", ru.complete(listOf("я", "скучаю", "по"), "те"))
        // No phrase starts with "у", and one letter is not enough to start a phrase.
        assertNull(ru.complete(listOf("вот", "у"), "т"))
    }

    @Test
    fun `ё may be typed as е`() {
        assertEquals("днём рождения", ru.complete(listOf("с"), "дне"))
        assertEquals("прошёл день?", ru.complete(listOf("как"), "прош"))
    }

    @Test
    fun `a fully typed phrase is not offered again`() {
        assertNull(en.complete(listOf("good"), "morning"))
        assertEquals("дела?", ru.complete(listOf("как"), "дела")) // only the question mark is added
    }

    @Test
    fun `words before are read from the current sentence and stop at a comma`() {
        assertEquals(listOf("как"), Phrases.wordsBefore("Привет, как ", cutOff = false))
        assertEquals(listOf("good"), Phrases.wordsBefore("Hi. good ", cutOff = false))
        assertEquals(emptyList<String>(), Phrases.wordsBefore("Привет, ", cutOff = false))
        assertEquals(emptyList<String>(), Phrases.wordsBefore("", cutOff = false))
        assertEquals(listOf("morning"), Phrases.wordsBefore("ood morning ", cutOff = true))
        assertEquals(listOf("b", "c", "d", "e"), Phrases.wordsBefore("a b c d e ", cutOff = false))
        // The word being typed continues letters in the text: it does not start a word.
        assertNull(Phrases.wordsBefore("any", cutOff = false))
    }
}
