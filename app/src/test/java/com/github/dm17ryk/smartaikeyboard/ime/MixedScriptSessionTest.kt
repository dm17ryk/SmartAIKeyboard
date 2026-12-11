package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.ScriptNormalizer
import com.github.dm17ryk.smartaikeyboard.engine.TestData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A word typed across a language switch is committed in one alphabet (#245). */
class MixedScriptSessionTest {

    /** Editor with the cursor at the end of the text and an optional composing region, like InputConnection. */
    private class FakeEditor : TextTarget {
        val text = StringBuilder()
        private var composingStart = -1

        override fun setComposing(text: CharSequence) {
            clearComposing()
            composingStart = if (text.isEmpty()) -1 else this.text.length
            this.text.append(text)
        }
        override fun commit(text: CharSequence) { clearComposing(); this.text.append(text) }
        override fun finishComposing() { composingStart = -1 }
        override fun deleteBefore(count: Int) { text.setLength(maxOf(0, text.length - count)) }
        override fun textBefore(count: Int): CharSequence = text.substring(maxOf(0, text.length - count))
        override fun textAfter(count: Int): CharSequence = ""
        override fun composeBefore(count: Int, text: CharSequence) {
            composingStart = maxOf(0, this.text.length - count)
            setComposing(text)
        }

        private fun clearComposing() {
            if (composingStart >= 0) text.setLength(composingStart)
            composingStart = -1
        }
        override fun toString() = text.toString()
    }

    private val editor = FakeEditor()
    private val correctors = mapOf("en" to TestData.corrector("en"), "ru" to TestData.corrector("ru"))
    /** The corrector of the language on the keys; null while its dictionary loads. */
    private var corrector: Corrector? = correctors["en"]
    private val session = AutocorrectSession(editor) { corrector }
    private val events = ArrayList<Pair<String, Map<String, Any?>>>()

    init {
        session.script = scriptOf("en")
        session.trace = { event, fields -> events += event to fields.toMap() }
    }

    private fun scriptOf(lang: String) = ScriptNormalizer.mainScript(TestData.letterRows(lang).flatten())

    /** What the keyboard does on LANG_NEXT / LANG_PREV: finish the word, then type in [lang]. */
    private fun switchTo(lang: String, loaded: Boolean = true) {
        session.reset()
        session.script = scriptOf(lang)
        corrector = if (loaded) correctors[lang] else null
    }

    private fun type(s: String) {
        for (ch in s) if (ch == ' ') session.onSpace() else session.onLetter(ch.toString())
    }

    private fun lastWord(): Map<String, Any?> = events.last { it.first == "word" }.second

    @Test
    fun `sh, Russian оо, then English t gives a Latin shoot`() {
        type("sh")
        switchTo("ru")
        type("оо") // Cyrillic о о
        switchTo("en")
        type("t ")
        assertEquals("shoot ", editor.toString())
        assertEquals("shoot", lastWord()["committed"])
        assertEquals(true, lastWord()["checked"])
    }

    @Test
    fun `a word in another alphabet is not picked up by the first key after a switch`() {
        type("sh")
        switchTo("ru")
        events.clear()
        type("о")
        assertTrue("the Cyrillic о only continues the Latin letters", session.continuesText)
        assertEquals("о", session.currentWord)
        assertFalse(events.any { it.first == "pick_up" })
    }

    @Test
    fun `the whole word is put in one alphabet while the new dictionary is still loading`() {
        session.whyNoCorrector = { "loading" }
        type("sh")
        switchTo("ru", loaded = false)
        type("оо")
        switchTo("en", loaded = false)
        type("t ")
        assertEquals("shoot ", editor.toString())
        assertEquals(false, lastWord()["checked"])
        assertEquals("loading", lastWord()["why"])
    }

    @Test
    fun `a look-alike typed onto a word and finished right away joins its alphabet`() {
        type("sh")
        switchTo("ru")
        type("о ")
        assertEquals("sho ", editor.toString())
    }

    @Test
    fun `a Latin look-alike in a Russian word becomes Cyrillic`() {
        corrector = correctors["ru"]
        session.script = scriptOf("ru")
        type("прив")
        switchTo("en")
        type("e") // Latin e
        switchTo("ru")
        type("т ")
        assertEquals("привет ", editor.toString())
    }

    @Test
    fun `a word that really mixes alphabets stays as typed`() {
        session.autoCorrectEnabled = false // only the alphabets are under test, not the corrector
        type("sh")
        switchTo("ru")
        type("ж") // ж: no Latin look-alike
        switchTo("en")
        type("t ")
        assertEquals("shжt ", editor.toString())
    }

    @Test
    fun `a word typed while the dictionary loads says why it was not checked`() {
        session.whyNoCorrector = { "loading" }
        switchTo("en", loaded = false)
        type("Just ")
        assertEquals(false, lastWord()["checked"])
        assertEquals("loading", lastWord()["why"])
    }

    @Test
    fun `the first word after a language switch is checked once the dictionary is there`() {
        switchTo("ru")
        switchTo("en")
        type("Just ")
        assertEquals(true, lastWord()["checked"])
        assertEquals("Just ", editor.toString())
    }
}
