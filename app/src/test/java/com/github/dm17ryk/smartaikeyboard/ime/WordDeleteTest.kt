package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class WordDeleteTest {
    private fun left(before: String) = before.dropLast(LlmKeyboardService.wordDeleteLength(before))

    @Test
    fun `deletes the last word and the spaces after it`() {
        assertEquals("hello ", left("hello world"))
        assertEquals("hello ", left("hello world  "))
        assertEquals("", left("hello"))
    }

    @Test
    fun `keeps apostrophes and hyphens inside the word`() {
        assertEquals("I ", left("I don't"))
        assertEquals("a ", left("a well-known"))
    }

    @Test
    fun `punctuation is a word of its own`() {
        assertEquals("hello", left("hello!!"))
        assertEquals("hello, ", left("hello, world"))
    }

    @Test
    fun `works for Russian and Hebrew`() {
        assertEquals("\u043f\u0440\u0438\u0432\u0435\u0442 ", left("\u043f\u0440\u0438\u0432\u0435\u0442 \u043c\u0438\u0440"))
        assertEquals("\u05e9\u05dc\u05d5\u05dd ", left("\u05e9\u05dc\u05d5\u05dd \u05e2\u05d5\u05dc\u05dd"))
        assertEquals("", left("\u05e6\u05d4\u05f4\u05dc"))
    }

    @Test
    fun `only spaces are deleted when there is no word`() {
        assertEquals("", left("   "))
        assertEquals("", left(""))
    }

    private fun leftAfter(before: String, words: Int) =
        before.dropLast(LlmKeyboardService.wordsDeleteLength(before, words))

    @Test
    fun `a slide selects one more word for each step`() {
        assertEquals("one two three ", leftAfter("one two three four", 1))
        assertEquals("one two ", leftAfter("one two three four", 2))
        assertEquals("one ", leftAfter("one two, three", 3))
    }

    @Test
    fun `a slide of no steps selects nothing`() {
        assertEquals(0, LlmKeyboardService.wordsDeleteLength("one two", 0))
    }

    @Test
    fun `a slide past the first word selects the whole text`() {
        assertEquals("", leftAfter("one two", 5))
        assertEquals("", leftAfter("", 3))
    }
}
