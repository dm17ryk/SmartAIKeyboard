package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.DETECT
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Engine
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.LangPair
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.MenuItem
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Route
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Why
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FunTargetsTest {
    private val fast = setOf("en", "ru", "he", "es", "eo")

    /** A translator that only counts its calls: stands in for the AI model and ML Kit. */
    private class CountingTranslator : Translator {
        var calls = 0
        override fun translate(from: String?, to: String, text: String, listener: Translator.Listener) {
            calls++
        }
        override fun cancel() = Unit
        override fun close() = Unit
    }

    private class Answer : Translator.Listener {
        var answer: String? = null
        var note: String? = null
        var error: String? = null
        override fun onDone(answer: String, note: String) {
            this.answer = answer
            this.note = note
        }
        override fun onError(message: String) {
            error = message
        }
    }

    private fun names(code: String) = listOf(TranslateLogic.nativeName(code), TranslateLogic.englishName(code)) + FunTargets.aliases(code)

    // ------------------------------------------------------------------ the To menu

    @Test
    fun `the To menu ends with the fan languages and then the encoders`() {
        val menu = TranslateLogic.menu(forFrom = false, keyboardCodes = listOf("ru"), recent = emptyList(), all = listOf("en", "ru"))
        val codes = menu.filterIsInstance<MenuItem.Language>().map { it.code }
        assertEquals(listOf("ru", "en") + FunTargets.CODES, codes)
        assertEquals(
            listOf("x-klingon", "x-quenya", "x-sindarin", "x-dothraki", "x-valyrian", "x-navi", "x-tokipona"),
            FunTargets.FAN.map { it.code },
        )
        assertEquals(
            listOf(
                "x-runes", "x-morse", "x-braille", "x-leet", "x-upside", "x-ascii", "x-binary", "x-hex", "x-base64",
                "x-figlet-standard", "x-figlet-small", "x-figlet-big", "x-figlet-slant", "x-figlet-block", "x-figlet-shadow",
            ),
            Encoder.entries.map { it.code },
        )
    }

    @Test
    fun `the From menu has no fan languages or encoders, even from a recent pair`() {
        val menu = TranslateLogic.menu(true, listOf("en"), listOf(LangPair("en", "x-morse")), listOf("en", "ru"))
        val codes = menu.filterIsInstance<MenuItem.Language>().map { it.code }
        assertTrue(codes.none { FunTargets.isExtra(it) })
        assertEquals(MenuItem.Recent(LangPair("en", "x-morse")), menu.first())
    }

    @Test
    fun `Esperanto stays an ordinary language with a pack, not a fan entry`() {
        assertFalse(FunTargets.isExtra("eo"))
        assertEquals(Route.Fast, TranslateLogic.route("en", "eo", Engine.FAST, fast, aiReady = false))
    }

    @Test
    fun `the extras have names, icons and a fuller name for the AI model`() {
        assertEquals("Klingon", TranslateLogic.englishName("x-klingon"))
        assertEquals("tlhIngan Hol", TranslateLogic.nativeName("x-klingon"))
        assertEquals("Elvish (Quenya)", TranslateLogic.englishName("x-quenya"))
        assertEquals("Morse code", TranslateLogic.englishName("x-morse"))
        assertEquals("🐉", TranslateLogic.flag("x-valyrian"))
        assertTrue(TranslateLogic.promptName("x-sindarin").startsWith("Sindarin"))
        assertEquals("Russian", TranslateLogic.promptName("ru"))
        assertEquals("Morse code", TranslateLogic.shortName("x-morse"))
        assertEquals("RU", TranslateLogic.shortName("ru"))
    }

    @Test
    fun `a saved pair with an extra reads back`() {
        val pair = LangPair(DETECT, "x-braille")
        assertEquals(pair, TranslateLogic.parse(TranslateLogic.format(pair)))
    }

    @Test
    fun `an extra is only a To language, so it does not swap`() {
        assertNull(TranslateLogic.swap(LangPair("en", "x-klingon"), null))
        assertNull(TranslateLogic.swap(LangPair(DETECT, "x-morse"), "en"))
        assertEquals(LangPair("ru", "en"), TranslateLogic.swap(LangPair("en", "ru"), null))
    }

    // ------------------------------------------------------------------ search

    @Test
    fun `the search finds the extras by name, own name and alias`() {
        val codes = listOf("en", "ru") + FunTargets.CODES
        assertEquals(listOf("x-klingon"), LanguageSearch.filter("kling", codes, ::names))
        assertEquals(listOf("x-klingon"), LanguageSearch.filter("tlhingan", codes, ::names))
        assertEquals(listOf("x-quenya", "x-sindarin"), LanguageSearch.filter("elvish", codes, ::names))
        assertEquals(listOf("x-navi"), LanguageSearch.filter("navi", codes, ::names))
        assertEquals(listOf("x-valyrian"), LanguageSearch.filter("valyrian", codes, ::names))
        assertEquals(listOf("x-tokipona"), LanguageSearch.filter("toki", codes, ::names))
        assertEquals(listOf("x-morse"), LanguageSearch.filter("morse", codes, ::names))
        assertEquals(listOf("x-braille"), LanguageSearch.filter("braille", codes, ::names))
        assertEquals(listOf("x-runes"), LanguageSearch.filter("futhark", codes, ::names))
        assertEquals(listOf("x-leet"), LanguageSearch.filter("1337", codes, ::names))
        assertEquals(listOf("x-upside"), LanguageSearch.filter("upside", codes, ::names))
        assertEquals("x-ascii", LanguageSearch.filter("ascii", codes, ::names).first())
        assertEquals(listOf("x-ascii"), LanguageSearch.filter("char codes", codes, ::names))
        val banners = Encoder.entries.filter { it.font != null }.map { it.code }
        assertEquals(6, banners.size)
        assertEquals(banners, LanguageSearch.filter("ascii art", codes, ::names))
        assertEquals(banners, LanguageSearch.filter("banner", codes, ::names))
        assertEquals(banners, LanguageSearch.filter("figlet", codes, ::names))
        assertEquals(listOf("x-figlet-slant"), LanguageSearch.filter("slant", codes, ::names))
        assertEquals(listOf("x-binary"), LanguageSearch.filter("binary", codes, ::names))
        assertEquals(listOf("x-hex"), LanguageSearch.filter("hexadecimal", codes, ::names))
        assertEquals(listOf("x-base64"), LanguageSearch.filter("base64", codes, ::names))
    }

    @Test
    fun `the To menu search keeps the extras it matches`() {
        val menu = TranslateLogic.menu(false, listOf("en"), emptyList(), listOf("en", "ru"))
        assertEquals(listOf(MenuItem.Language("x-dothraki")), LanguageSearch.menu(menu, "Dothr", ::names))
    }

    // ------------------------------------------------------------------ routes

    @Test
    fun `a fan language goes to the AI model, whatever the engine, and asks for it when it is missing`() {
        assertEquals(Route.Ai, TranslateLogic.route("en", "x-klingon", Engine.FAST, fast, aiReady = true))
        assertEquals(Route.Ai, TranslateLogic.route(null, "x-navi", Engine.FAST, fast, aiReady = true))
        assertEquals(Route.Missing(Why.AI_MODEL_FOR_LANGUAGE), TranslateLogic.route("en", "x-klingon", Engine.FAST, fast, aiReady = false))
        assertEquals(Route.Missing(Why.AI_MODEL_CHOSEN), TranslateLogic.route("en", "x-klingon", Engine.AI, fast, aiReady = false))
        assertTrue(TranslateLogic.needsDetect(LangPair(DETECT, "x-klingon")))
    }

    @Test
    fun `an encoder needs no language, no engine and no model`() {
        for (engine in Engine.entries) for (ready in listOf(true, false)) for (from in listOf(null, "en", "ru")) {
            assertEquals(Route.Encode(Encoder.MORSE), TranslateLogic.route(from, "x-morse", engine, fast, ready))
        }
        assertFalse(TranslateLogic.needsDetect(LangPair(DETECT, "x-morse")))
        assertTrue(TranslateLogic.needsDetect(LangPair(DETECT, "en")))
        assertFalse(TranslateLogic.needsDetect(LangPair("en", "ru")))
    }

    @Test
    fun `encoders never call the AI model or ML Kit`() {
        TestFigletFonts.install() // the ASCII-art banners draw with the shipped fonts
        val ai = CountingTranslator()
        val mlkit = CountingTranslator()
        val encoders = EncoderTranslator("exact")
        for (encoder in Encoder.entries) {
            // The user chose the AI model and it is ready: still no model for an encoder.
            val route = TranslateLogic.route(null, encoder.code, Engine.AI, fast, aiReady = true)
            val translator = TranslateLogic.engineFor(route, mlkit, ai, encoders)
            assertTrue(translator === encoders)
            val result = Answer()
            translator!!.translate(null, encoder.code, " SOS ", result)
            assertEquals(encoder.encode("SOS"), result.answer)
            assertEquals("exact", result.note)
        }
        assertEquals(0, ai.calls)
        assertEquals(0, mlkit.calls)
    }

    @Test
    fun `the AI model and ML Kit keep their routes`() {
        val ai = CountingTranslator()
        val mlkit = CountingTranslator()
        val encoders = EncoderTranslator("exact")
        assertTrue(TranslateLogic.engineFor(Route.Ai, mlkit, ai, encoders) === ai)
        assertTrue(TranslateLogic.engineFor(Route.Fast, mlkit, ai, encoders) === mlkit)
        assertNull(TranslateLogic.engineFor(Route.Missing(Why.SAME_LANGUAGE), mlkit, ai, encoders))
    }

    @Test
    fun `the encoder translator answers at once and refuses a language`() {
        val result = Answer()
        EncoderTranslator("exact").translate("en", "ru", "hi", result)
        assertNull(result.answer)
        assertTrue(result.error!!.contains("ru"))
    }
}
