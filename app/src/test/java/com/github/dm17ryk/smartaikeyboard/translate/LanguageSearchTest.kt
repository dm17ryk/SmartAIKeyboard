package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.LangPair
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic.MenuItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LanguageSearchTest {
    /** Own name and English name, as the panel and Settings give them. */
    private val names = mapOf(
        "ca" to listOf("Català", "Catalan"),
        "de" to listOf("Deutsch", "German"),
        "en" to listOf("English", "English"),
        "fr" to listOf("Français", "French"),
        "he" to listOf("עברית", "Hebrew"),
        "pl" to listOf("Polski", "Polish"),
        "ro" to listOf("Română", "Romanian"),
        "ru" to listOf("Русский", "Russian"),
        "be" to listOf("Беларуская", "Belarusian"),
        "zh" to listOf("中文", "Chinese (Simplified)"),
    )
    private val codes = names.keys.toList()

    private fun search(query: String) = LanguageSearch.filter(query, codes) { names.getValue(it) }

    @Test
    fun `fold drops case and diacritics`() {
        assertEquals("catala", LanguageSearch.fold("Català"))
        assertEquals("francais", LanguageSearch.fold("FRANÇAIS"))
        assertEquals("русскии", LanguageSearch.fold("Русский"))
        assertEquals("елка", LanguageSearch.fold("Ёлка"))
        assertEquals("lodz", LanguageSearch.fold("Łódź"))
        assertEquals("strasse", LanguageSearch.fold("Straße"))
        assertEquals("עברית", LanguageSearch.fold("עִבְרִית"))
    }

    @Test
    fun `the own name matches`() {
        // Russian starts with it; Belarusian (Беларуская) has it inside.
        assertEquals(listOf("ru", "be"), search("Рус"))
        assertEquals(listOf("he"), search("עבר"))
        assertEquals(listOf("zh"), search("中文"))
    }

    @Test
    fun `the English name matches`() {
        assertEquals(listOf("ru"), search("russ"))
        assertEquals(listOf("he"), search("HEBREW"))
        assertEquals(listOf("de"), search("germ"))
    }

    @Test
    fun `the code matches`() {
        assertEquals("ru", search("ru").first())
        assertEquals("he", search("he").first())
        // Polish by its code, then Chinese (Simplified), which has "pl" inside a word.
        assertEquals(listOf("pl", "zh"), search("pl"))
    }

    @Test
    fun `case and diacritics are ignored`() {
        assertEquals(listOf("ca"), search("catala"))
        assertEquals(listOf("fr"), search("francais"))
        assertEquals(listOf("ro"), search("ROMANA"))
        assertEquals(listOf("ru"), search("русскии"))
        assertEquals(listOf("he"), search("עִבְרִית"))
    }

    @Test
    fun `an empty or blank query keeps every language in order`() {
        assertEquals(codes, search(""))
        assertEquals(codes, search("   "))
    }

    @Test
    fun `nothing matches nonsense`() {
        assertEquals(emptyList<String>(), search("xyzzy"))
    }

    @Test
    fun `the code or a whole name first, then starts, then words, then the rest`() {
        assertEquals(0, LanguageSearch.rank("ru", "ru", listOf("Русский", "Russian")))
        assertEquals(0, LanguageSearch.rank("english", "en", listOf("English")))
        assertEquals(1, LanguageSearch.rank("rus", "ru", listOf("Русский", "Russian")))
        assertEquals(1, LanguageSearch.rank("r", "ro", listOf("Română")))
        assertEquals(2, LanguageSearch.rank("simp", "zh", listOf("中文", "Chinese (Simplified)")))
        assertEquals(3, LanguageSearch.rank("rus", "be", listOf("Беларуская", "Belarusian")))
        assertNull(LanguageSearch.rank("rus", "de", listOf("Deutsch", "German")))
    }

    @Test
    fun `better matches come first, equal ones in the given order`() {
        // "ru" is Russian's code; it is inside "Belarusian"; and it starts no other name.
        assertEquals(listOf("ru", "be"), search("ru"))
        // "r": the start of Română, Russian (codes ro, ru) and of no other; inside French, German, Hebrew...
        val r = search("r")
        assertEquals(listOf("ro", "ru"), r.take(2))
        assertEquals(listOf("de", "fr", "he", "be"), r.drop(2).filter { it in listOf("de", "fr", "he", "be") })
    }

    @Test
    fun `an empty query keeps the whole menu, recent pairs on top`() {
        val menu = TranslateLogic.menu(true, listOf("en"), listOf(LangPair("en", "ru")), codes)
        assertEquals(menu, LanguageSearch.menu(menu, "") { names.getValue(it) })
        assertEquals(MenuItem.Recent(LangPair("en", "ru")), LanguageSearch.menu(menu, " ") { names.getValue(it) }.first())
    }

    @Test
    fun `a query leaves only the matching languages, without recent pairs and Detect`() {
        val menu = TranslateLogic.menu(true, listOf("en"), listOf(LangPair("en", "ru")), codes)
        assertEquals(listOf(MenuItem.Language("he")), LanguageSearch.menu(menu, "hebr") { names.getValue(it) })
        assertEquals(emptyList<MenuItem>(), LanguageSearch.menu(menu, "xyzzy") { names.getValue(it) })
    }
}
