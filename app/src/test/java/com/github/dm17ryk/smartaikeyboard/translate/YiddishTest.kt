package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.ime.StylePanelLogic
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Engine
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.MenuItem
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Route
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Why
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Yiddish as a language of the Translate and Fix & style menus: through the on-device AI model only. */
class YiddishTest {
    private val fast = setOf("en", "ru", "he", "de")

    @Test
    fun `Yiddish has no ML Kit pack, so the AI model translates it`() {
        assertTrue("yi" in TranslateLogic.AI_ONLY)
        assertEquals(Route.Ai, TranslateLogic.route("en", "yi", Engine.FAST, fast, aiReady = true))
        assertEquals(Route.Missing(Why.AI_MODEL_FOR_LANGUAGE), TranslateLogic.route("en", "yi", Engine.FAST, fast, aiReady = false))
    }

    @Test
    fun `Yiddish is in the From and To menus`() {
        val all = TranslateLogic.languages(listOf("en"), fast)
        assertTrue(MenuItem.Language("yi") in TranslateLogic.menu(false, listOf("en"), emptyList(), all))
        assertTrue(MenuItem.Language("yi") in TranslateLogic.menu(true, listOf("en"), emptyList(), all))
    }

    @Test
    fun `Yiddish has its own name in Hebrew letters, written right to left, and its English name`() {
        val native = TranslateLogic.nativeName("yi")
        assertEquals("ייִדיש", native)
        assertEquals(Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.getDirectionality(native.first()))
        assertEquals("Yiddish", TranslateLogic.englishName("yi"))
    }

    @Test
    fun `the AI model is told to write it in Hebrew letters`() {
        assertEquals("Yiddish, in Hebrew letters (YIVO spelling)", TranslateLogic.promptName("yi"))
        assertEquals("Hebrew", TranslateLogic.promptName("he"))
    }

    @Test
    fun `language identification's old code lines up`() {
        assertEquals("yi", TranslateLogic.normalize("ji"))
        assertEquals("yi", TranslateLogic.normalize("yi"))
    }

    @Test
    fun `the search finds it by its names in English, Yiddish, Russian and Hebrew, and by its code`() {
        val codes = TranslateLogic.languages(emptyList(), fast + TranslateLogic.AI_ONLY)
        val names = { code: String ->
            listOf(TranslateLogic.nativeName(code), TranslateLogic.englishName(code)) + TranslateLogic.aliases(code)
        }
        for (query in listOf("yiddish", "Yidd", "ייִדיש", "יידיש", "идиш", "אידיש", "yi")) {
            assertEquals(query, "yi", LanguageSearch.filter(query, codes, names).first())
        }
    }

    @Test
    fun `the Fix and style language menu offers it and finds it`() {
        val targets = StylePanelLogic.targets(listOf("en", "ru"))
        val yiddish = targets.single { it.code == "yi" }
        assertEquals("ייִדיש", yiddish.label)
        assertEquals("Yiddish, in Hebrew letters (YIVO spelling)", yiddish.language)
        assertEquals("yi", StylePanelLogic.searchTargets(targets, "идиш").first().code)
        assertEquals("yi", StylePanelLogic.searchTargets(targets, "yiddish").first().code)
    }
}
