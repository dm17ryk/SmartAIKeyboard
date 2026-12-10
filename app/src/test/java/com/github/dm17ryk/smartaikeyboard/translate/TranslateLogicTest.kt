package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.DETECT
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Engine
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.LangPair
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.MenuItem
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Route
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Source
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Use
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.Why
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TranslateLogicTest {
    private val fast = setOf("en", "ru", "he", "es", "de", "fr")

    // ------------------------------------------------------------------ pair memory

    @Test
    fun `a pair is saved and read back`() {
        val pair = LangPair("en", "ru")
        assertEquals(pair, TranslateLogic.parse(TranslateLogic.format(pair)))
        assertEquals(LangPair(DETECT, "he"), TranslateLogic.parse("auto>he"))
    }

    @Test
    fun `broken saves and Detect as the target are not read`() {
        for (saved in listOf(null, "", "en", "en>", ">ru", "en>ru>he", "en>auto")) {
            assertNull(saved, TranslateLogic.parse(saved))
        }
    }

    @Test
    fun `the last pair used comes first, each pair once, at most four`() {
        var recent = emptyList<LangPair>()
        for (pair in listOf("en>ru", "ru>en", "en>he", "en>ru", "en>es", "de>en")) {
            recent = TranslateLogic.remember(recent, TranslateLogic.parse(pair)!!)
        }
        assertEquals(listOf("de>en", "en>es", "en>ru", "en>he"), recent.map { TranslateLogic.format(it) })
    }

    @Test
    fun `recent pairs round-trip and drop broken or repeated entries`() {
        val recent = listOf(LangPair("en", "ru"), LangPair(DETECT, "he"))
        assertEquals(recent, TranslateLogic.parseRecent(TranslateLogic.formatRecent(recent)))
        assertEquals(recent, TranslateLogic.parseRecent("en>ru,junk,en>ru,auto>he,en>auto"))
        assertEquals(emptyList<LangPair>(), TranslateLogic.parseRecent(null))
        assertEquals(TranslateLogic.MAX_RECENT, TranslateLogic.parseRecent("a>b,b>c,c>d,d>e,e>f").size)
    }

    @Test
    fun `with nothing saved Detect translates into English or the keyboard's second language`() {
        assertEquals(LangPair(DETECT, "en"), TranslateLogic.defaultPair(listOf("ru", "en")))
        assertEquals(LangPair(DETECT, "ru"), TranslateLogic.defaultPair(listOf("EN", "RU", "HE")))
        assertEquals(LangPair(DETECT, "en"), TranslateLogic.defaultPair(listOf("en")))
        assertEquals(LangPair(DETECT, "en"), TranslateLogic.defaultPair(emptyList()))
    }

    // ------------------------------------------------------------------ swap and choosing

    @Test
    fun `swap turns the pair around`() {
        assertEquals(LangPair("ru", "en"), TranslateLogic.swap(LangPair("en", "ru"), detected = null))
        assertEquals(LangPair("en", "ru"), TranslateLogic.swap(TranslateLogic.swap(LangPair("en", "ru"), null)!!, null))
    }

    @Test
    fun `Detect swaps with the language it found and never becomes the target`() {
        assertEquals(LangPair("ru", "he"), TranslateLogic.swap(LangPair(DETECT, "ru"), detected = "he"))
        assertNull(TranslateLogic.swap(LangPair(DETECT, "ru"), detected = null))
    }

    @Test
    fun `picking the other side's language swaps the pair`() {
        assertEquals(LangPair("ru", "en"), TranslateLogic.chooseFrom(LangPair("en", "ru"), "ru"))
        assertEquals(LangPair("ru", "en"), TranslateLogic.chooseTo(LangPair("en", "ru"), "en"))
        assertEquals(LangPair("he", "ru"), TranslateLogic.chooseFrom(LangPair("en", "ru"), "he"))
        assertEquals(LangPair("en", "he"), TranslateLogic.chooseTo(LangPair("en", "ru"), "he"))
    }

    @Test
    fun `Detect can be chosen as From but not as To`() {
        assertEquals(LangPair(DETECT, "ru"), TranslateLogic.chooseFrom(LangPair("en", "ru"), DETECT))
        assertEquals(LangPair("en", "ru"), TranslateLogic.chooseTo(LangPair("en", "ru"), DETECT))
        // From Detect, picking the target language as From has nothing to swap with.
        assertEquals(LangPair("ru", "ru"), TranslateLogic.chooseFrom(LangPair(DETECT, "ru"), "ru"))
    }

    @Test
    fun `menus list recent pairs, then Detect for From, then the keyboard's languages, then the rest`() {
        val recent = listOf(LangPair("en", "ru"))
        val all = TranslateLogic.languages(listOf("he", "en"), listOf("de", "en", "es"))
        val from = TranslateLogic.menu(forFrom = true, keyboardCodes = listOf("HE", "EN"), recent = recent, all = all)
        assertEquals(MenuItem.Recent(LangPair("en", "ru")), from[0])
        assertEquals(MenuItem.Detect, from[1])
        assertEquals(listOf("he", "en", "de", "es"), from.drop(2).take(4).map { (it as MenuItem.Language).code })
        val codes = from.filterIsInstance<MenuItem.Language>().map { it.code }
        assertEquals(codes.distinct(), codes)
        assertTrue(TranslateLogic.AI_ONLY.all { it in codes })

        val to = TranslateLogic.menu(forFrom = false, keyboardCodes = listOf("he"), recent = recent, all = all)
        assertFalse(MenuItem.Detect in to)
        assertEquals(MenuItem.Language("he"), to[1])
    }

    // ------------------------------------------------------------------ engines

    @Test
    fun `ML Kit translates the pairs it has packs for`() {
        assertEquals(Route.Fast, TranslateLogic.route("en", "ru", Engine.FAST, fast, aiReady = false))
        assertEquals(Route.Fast, TranslateLogic.route("en", "ru", Engine.FAST, fast, aiReady = true))
    }

    @Test
    fun `the AI model takes languages ML Kit lacks, and the pairs the user gives it`() {
        assertEquals(Route.Ai, TranslateLogic.route("en", "hy", Engine.FAST, fast, aiReady = true))
        assertEquals(Route.Ai, TranslateLogic.route("en", "ru", Engine.AI, fast, aiReady = true))
        // Detect found nothing: only the model can translate without knowing the language.
        assertEquals(Route.Ai, TranslateLogic.route(null, "ru", Engine.FAST, fast, aiReady = true))
    }

    @Test
    fun `without the AI model the panel says what is missing`() {
        assertEquals(Route.Missing(Why.AI_MODEL_FOR_LANGUAGE), TranslateLogic.route("en", "hy", Engine.FAST, fast, false))
        assertEquals(Route.Missing(Why.AI_MODEL_CHOSEN), TranslateLogic.route("en", "ru", Engine.AI, fast, false))
        assertEquals(Route.Missing(Why.UNKNOWN_SOURCE), TranslateLogic.route(null, "ru", Engine.FAST, fast, false))
        assertEquals(Route.Missing(Why.SAME_LANGUAGE), TranslateLogic.route("ru", "ru", Engine.FAST, fast, true))
    }

    @Test
    fun `detected tags become the panel's codes`() {
        assertEquals("he", TranslateLogic.normalize("iw"))
        assertEquals("pt", TranslateLogic.normalize("pt-BR"))
        assertEquals("zh", TranslateLogic.normalize("zh"))
        assertEquals("no", TranslateLogic.normalize("nb"))
        assertEquals("ru-latn", TranslateLogic.normalize("ru-Latn"))
        assertNull(TranslateLogic.normalize("und"))
        assertNull(TranslateLogic.normalize(""))
        assertNull(TranslateLogic.normalize(null))
    }

    @Test
    fun `flags are emoji regional indicators, with a globe for the rest`() {
        assertEquals("🇷🇺", TranslateLogic.flag("ru"))
        assertEquals("🇮🇱", TranslateLogic.flag("HE"))
        assertEquals(TranslateLogic.GLOBE, TranslateLogic.flag("eo"))
    }

    @Test
    fun `the download button says what and how much`() {
        assertEquals("Download Russian (about 30 MB)", TranslateLogic.downloadLabel(listOf("Russian")))
        assertEquals("Download Russian and Hebrew (about 60 MB)", TranslateLogic.downloadLabel(listOf("Russian", "Hebrew")))
    }

    // ------------------------------------------------------------------ typing into the panel

    @Test
    fun `backspace takes one character, a whole emoji at once`() {
        assertEquals("ab", TranslateLogic.backspace("abc"))
        assertEquals("a", TranslateLogic.backspace("a😀"))
        assertEquals("", TranslateLogic.backspace(""))
    }

    @Test
    fun `delete word takes the last word and the spaces after it`() {
        assertEquals("hello ", TranslateLogic.deleteWord("hello world"))
        assertEquals("hello ", TranslateLogic.deleteWord("hello world  "))
        assertEquals("", TranslateLogic.deleteWord("hello"))
        assertEquals("", TranslateLogic.deleteWord(""))
    }

    @Test
    fun `a capital starts the text and each sentence`() {
        assertTrue(TranslateLogic.startsSentence(""))
        assertTrue(TranslateLogic.startsSentence("Hi. "))
        assertTrue(TranslateLogic.startsSentence("Really?\n"))
        assertFalse(TranslateLogic.startsSentence("Hi."))
        assertFalse(TranslateLogic.startsSentence("hi there "))
    }

    // ------------------------------------------------------------------ Use

    /** "Say hi to Anna" at 10..24 in the field "Dear Bob. Say hi to Anna Thanks", the cursor after it. */
    private val scope = RewriteEdit.Scope(10, 24, "Say hi to Anna")
    private val source = Source.FromField(scope)
    private val unchanged = RewriteEdit.Field("Dear Bob. Say hi to Anna", "", " Thanks", 24, 24)

    @Test
    fun `Use replaces exactly the text the answer was made from`() {
        val use = TranslateLogic.use(source, unchanged, "  Передай привет Анне ")
        assertEquals(Use.Replace(RewriteEdit.Edit(10, 24, "Передай привет Анне")), use)
    }

    @Test
    fun `Use refuses when the text is no longer where it was`() {
        // Text typed before it moved it; the same words further on are not a guess to make.
        val moved = RewriteEdit.Field("Hi! Dear Bob. Say hi to Anna", "", "", 28, 28)
        assertEquals(Use.Gone, TranslateLogic.use(source, moved, "Передай привет Анне"))
        // The text itself was edited.
        val edited = RewriteEdit.Field("Dear Bob. Say hi to Ann", "", "", 23, 23)
        assertEquals(Use.Gone, TranslateLogic.use(source, edited, "Передай привет Анне"))
        // The field cannot be read.
        assertEquals(Use.Gone, TranslateLogic.use(source, null, "Передай привет Анне"))
    }

    @Test
    fun `Use after Use changes nothing`() {
        val after = RewriteEdit.Field("Dear Bob. Передай привет Анне", "", "", 29, 29)
        val placed = Source.FromField(RewriteEdit.Scope(10, 29, "Передай привет Анне"))
        assertEquals(Use.Unchanged, TranslateLogic.use(placed, after, "Передай привет Анне"))
    }

    @Test
    fun `a typed text goes in at the cursor and deletes nothing`() {
        assertEquals(Use.Insert("Привет"), TranslateLogic.use(Source.Typed("Hello"), unchanged, " Привет "))
        assertEquals(Use.Insert("Привет"), TranslateLogic.use(Source.Typed("Hello"), null, "Привет"))
    }

    @Test
    fun `no answer, nothing to use`() {
        assertEquals(Use.Empty, TranslateLogic.use(source, unchanged, "  "))
        assertEquals(Use.Empty, TranslateLogic.use(Source.Typed("Hello"), unchanged, ""))
    }

    @Test
    fun `the source's text is the field's text or the typed one`() {
        assertEquals("Say hi to Anna", source.text)
        assertEquals("Hello", Source.Typed("Hello").text)
    }
}
