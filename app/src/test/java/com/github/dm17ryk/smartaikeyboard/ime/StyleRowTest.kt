package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.llm.Style
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The style row's playful styles and slangs (#150). */
class StyleRowTest {
    private val russianSlangs = listOf(Style.FENYA, Style.ODESSA, Style.PADONKI)
    private val englishSlangs = listOf(Style.COCKNEY, Style.SCOTS, Style.AUSSIE, Style.JAZZ)
    private val hebrewSlangs = listOf(Style.ARMY, Style.YIDDISH)
    private val playful = listOf(Style.YODA, Style.PIRATE, Style.SHAKESPEARE)

    @Test
    fun `the playful styles and the slangs come after Plain language, all for fun`() {
        val after = Style.entries.drop(Style.PLAIN.ordinal + 1)
        assertEquals(playful + russianSlangs + englishSlangs + hebrewSlangs, after)
        assertTrue(after.all { it.forFun })
        assertTrue(Style.entries.take(Style.PLAIN.ordinal + 1).none { it.forFun || it.base != null })
    }

    @Test
    fun `each slang has its base language, the playful styles none`() {
        assertTrue(russianSlangs.all { it.base == "ru" })
        assertTrue(englishSlangs.all { it.base == "en" })
        assertTrue(hebrewSlangs.all { it.base == "he" })
        assertTrue(playful.all { it.base == null })
    }

    @Test
    fun `fun chips carry the mark, the others do not`() {
        assertEquals("Yoda ${StylePanelLogic.FUN_MARK}", StylePanelLogic.chipLabel(Style.YODA))
        assertEquals("Феня ${StylePanelLogic.FUN_MARK}", StylePanelLogic.chipLabel(Style.FENYA))
        assertEquals("Formal", StylePanelLogic.chipLabel(Style.FORMAL))
    }

    @Test
    fun `a slang shows only for text in its base language`() {
        val ru = StylePanelLogic.styles("ru", null)
        assertTrue(ru.containsAll(russianSlangs + playful))
        assertTrue(ru.none { it in englishSlangs || it in hebrewSlangs })
        val en = StylePanelLogic.styles("en", null)
        assertTrue(en.containsAll(englishSlangs) && en.none { it in russianSlangs || it in hebrewSlangs })
        val he = StylePanelLogic.styles("he", null)
        assertTrue(he.containsAll(hebrewSlangs) && he.none { it in russianSlangs || it in englishSlangs })
    }

    @Test
    fun `with the language unknown, or another one, only the styles for every language show`() {
        val everyLanguage = Style.entries.filter { it.base == null }
        assertEquals(everyLanguage, StylePanelLogic.styles(null, null))
        assertEquals(everyLanguage, StylePanelLogic.styles("fr", null))
    }

    @Test
    fun `a slang hides when the answer goes into another language`() {
        assertTrue(StylePanelLogic.styles("ru", "en").none { it.base != null })
        assertTrue(StylePanelLogic.styles("ru", "ru").containsAll(russianSlangs))
        assertTrue(StylePanelLogic.styles("ru", "en").containsAll(playful))
    }

    @Test
    fun `the targets carry their language codes`() {
        val targets = StylePanelLogic.targets(listOf("Ru"))
        assertNull(targets[0].code)
        assertEquals("ru", targets[1].code)
    }

    // ------------------------------------------------------------------ the text's language

    @Test
    fun `the language is guessed from the letters`() {
        assertEquals("ru", StylePanelLogic.guessLanguage("Привет, как дела? Всё ок."))
        assertEquals("he", StylePanelLogic.guessLanguage("מה נשמע? הכל בסדר"))
        assertEquals("en", StylePanelLogic.guessLanguage("I think the exam was hard"))
        assertEquals("en", StylePanelLogic.guessLanguage("Hello there, see you at 5"))
    }

    @Test
    fun `no guess when it could be another language`() {
        assertNull(StylePanelLogic.guessLanguage(null))
        assertNull(StylePanelLogic.guessLanguage("   "))
        assertNull(StylePanelLogic.guessLanguage("12:30 !!!"))
        // Ukrainian letters: not Russian.
        assertNull(StylePanelLogic.guessLanguage("Привіт, як справи? Їжак"))
        // Latin with accents, or without a common English word.
        assertNull(StylePanelLogic.guessLanguage("Ça va très bien, merci"))
        assertNull(StylePanelLogic.guessLanguage("Hola amigo como estas"))
        // Mostly Cyrillic with an English word: still Russian.
        assertEquals("ru", StylePanelLogic.guessLanguage("Скинь мне link на документ, пожалуйста"))
    }

    // ------------------------------------------------------------------ prompts

    @Test
    fun `a slang is a rewrite in the text's own language`() {
        val task = Style.COCKNEY.task(null)
        assertTrue(task.startsWith("Rewrite this text in Cockney rhyming slang"))
        assertTrue(task.endsWith("Keep the meaning and the language of the text."))
        assertTrue(Style.YODA.task("Russian").startsWith("Translate this text into Russian, writing it the way Yoda speaks"))
        assertFalse(Style.FENYA.fixes)
        assertEquals("Rewrite", Style.PIRATE.action(translating = false))
    }
}
