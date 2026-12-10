package com.github.dm17ryk.smartaikeyboard.engine

import com.github.dm17ryk.smartaikeyboard.ime.AutocorrectSession
import com.github.dm17ryk.smartaikeyboard.ime.TextTarget
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiHintsTest {

    private fun list(lang: String): EmojiHints =
        File(TestData.resourceDir.parentFile.parentFile, "main/assets/emoji/$lang.txt")
            .bufferedReader(Charsets.UTF_8).use { EmojiHints.load(it) }

    private val en = list("en")
    private val ru = list("ru")
    private val he = list("he")

    @Test
    fun `every list loads with many words`() {
        for ((lang, hints) in listOf("en" to en, "ru" to ru, "he" to he)) assertTrue(lang, hints.size >= 80)
    }

    @Test
    fun `a typed word gets its emoji whatever its case`() {
        assertEquals("🐱", en.lookup("cat").first())
        assertEquals("☕", en.lookup("Coffee").first())
        assertEquals("🐱", ru.lookup("кот").first())
        assertEquals("🐶", he.lookup("כלב").first())
    }

    @Test
    fun `a stem also matches its inflected forms`() {
        assertEquals("❤️", en.lookup("loved").first())
        assertEquals("🐶", ru.lookup("собаками").first())
        assertEquals("🐱", ru.lookup("кошку").first())
        assertEquals("🙏", ru.lookup("благодарю").first())
    }

    @Test
    fun `a stem does not reach unrelated longer words`() {
        // "кошк*" takes endings of up to three letters, not a whole different word.
        assertTrue(ru.lookup("кошкодавство").isEmpty())
        // Common words that start like a listed one stay without an emoji.
        for (word in listOf("card", "care", "catch", "start", "huge")) assertTrue(word, en.lookup(word).isEmpty())
        for (word in listOf("деньги", "цвет", "деревня", "мышца", "котлета")) {
            assertFalse(word, ru.lookup(word).firstOrNull() in setOf("🎂", "🌸", "🌳", "🐭", "🐱"))
        }
    }

    @Test
    fun `a whole word wins over a stem`() {
        val hints = EmojiHints(listOf("кот" to listOf("🐱"), "кот*" to listOf("🐈"), "котлет" to listOf("🍖")))
        assertEquals("🐱", hints.lookup("кот").first())
        assertEquals("🍖", hints.lookup("котлет").first())
        assertEquals("🐈", hints.lookup("коты").first())
    }

    @Test
    fun `an unknown word has no emoji`() {
        assertTrue(en.lookup("xyzzy").isEmpty())
        assertTrue(EmojiHints.EMPTY.lookup("cat").isEmpty())
    }

    @Test
    fun `tapping the emoji replaces the word being typed and learns nothing`() {
        val editor = Editor()
        val committed = ArrayList<String>()
        val session = AutocorrectSession(editor) { null }
        session.onCommitted = { committed += it.committed }
        "мой кот".forEach { if (it == ' ') session.onSpace() else session.onLetter(it.toString()) }
        session.replaceWord("🐱")
        assertEquals("мой 🐱 ", editor.toString())
        assertEquals("", session.currentWord)
        assertFalse("🐱" in committed)
    }

    /** Editor with the cursor at the end of the text. */
    private class Editor : TextTarget {
        private val text = StringBuilder()
        private var composingStart = -1
        override fun setComposing(text: CharSequence) {
            clear()
            composingStart = this.text.length
            this.text.append(text)
            if (text.isEmpty()) composingStart = -1
        }
        override fun commit(text: CharSequence) { clear(); this.text.append(text) }
        override fun finishComposing() { composingStart = -1 }
        override fun deleteBefore(count: Int) { text.setLength(maxOf(0, text.length - count)) }
        override fun textBefore(count: Int): CharSequence = text.substring(maxOf(0, text.length - count))
        private fun clear() {
            if (composingStart >= 0) text.setLength(composingStart)
            composingStart = -1
        }
        override fun toString() = text.toString()
    }
}
