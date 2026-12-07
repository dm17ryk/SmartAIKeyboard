package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.engine.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AutocorrectSessionTest {

    /** Editor with a cursor at the end and an optional composing region, like InputConnection. */
    private class FakeEditor : TextTarget {
        val text = StringBuilder()
        private var composingStart = -1

        override fun setComposing(text: CharSequence) {
            clearComposing()
            composingStart = this.text.length
            this.text.append(text)
            if (text.isEmpty()) composingStart = -1
        }
        override fun commit(text: CharSequence) { clearComposing(); this.text.append(text) }
        override fun finishComposing() { composingStart = -1 }
        override fun deleteBefore(count: Int) { text.setLength(maxOf(0, text.length - count)) }
        override fun textBefore(count: Int): CharSequence = text.substring(maxOf(0, text.length - count))

        private fun clearComposing() {
            if (composingStart >= 0) text.setLength(composingStart)
            composingStart = -1
        }
        override fun toString() = text.toString()
    }

    private val editor = FakeEditor()
    private val ru = TestData.corrector("ru")
    private val session = AutocorrectSession(editor) { ru }

    private fun type(s: String) {
        for (ch in s) when (ch) {
            ' ' -> session.onSpace()
            ',', '.', '!', '?' -> session.onSeparator(ch.toString())
            else -> session.onLetter(ch.toString())
        }
    }
    private fun backspace() = session.onBackspace { editor.deleteBefore(1) }

    @Test
    fun `letters are composed and a known word is committed as typed`() {
        type("привет")
        assertEquals("привет", editor.toString())
        assertEquals("привет", session.currentWord)
        type(" ")
        assertEquals("привет ", editor.toString())
        assertEquals("", session.currentWord)
    }

    @Test
    fun `space auto-corrects a typo`() {
        type("привкт как дела ")
        assertEquals("привет как дела ", editor.toString())
    }

    @Test
    fun `punctuation finishes and corrects the word`() {
        type("привкт, пожлуйста.")
        assertEquals("привет, пожалуйста.", editor.toString())
    }

    @Test
    fun `backspace right after a correction restores the typed word and learns it`() {
        type("привкт ")
        assertEquals("привет ", editor.toString())
        backspace()
        assertEquals("привкт", editor.toString())
        assertTrue(ru.isKnown("привкт"))
        type(" привкт ")
        assertEquals("привкт привкт ", editor.toString())
    }

    @Test
    fun `backspace without a pending correction deletes one character`() {
        type("да ")
        backspace()
        assertEquals("да", editor.toString())
        backspace()
        assertEquals("д", editor.toString())
    }

    @Test
    fun `backspace while typing edits the composing word`() {
        type("прив")
        backspace()
        assertEquals("при", editor.toString())
        assertEquals("при", session.currentWord)
    }

    @Test
    fun `an accidental space inside a word is merged and can be undone`() {
        type("пр ивет ")
        assertEquals("привет ", editor.toString())
        backspace()
        assertEquals("пр ивет", editor.toString())
    }

    @Test
    fun `nothing is corrected when correction is disabled`() {
        session.correctionEnabled = false
        type("привкт пр ивет ")
        assertEquals("привкт пр ивет ", editor.toString())
    }

    @Test
    fun `a picked suggestion replaces the word being typed`() {
        type("спаси")
        session.pick("спасибо")
        assertEquals("спасибо ", editor.toString())
    }
}
