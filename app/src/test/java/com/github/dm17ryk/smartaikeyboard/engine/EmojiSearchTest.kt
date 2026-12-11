package com.github.dm17ryk.smartaikeyboard.engine

import com.github.dm17ryk.smartaikeyboard.emoji.Emoji
import com.github.dm17ryk.smartaikeyboard.emoji.EmojiCatalog
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiSearchTest {

    private val rose = Emoji("🌹", "rose")
    private val rosette = Emoji("🏵️", "rosette")
    private val rocket = Emoji("🚀", "rocket")
    private val sparkling = Emoji("💖", "sparkling heart")
    private val red = Emoji("❤️", "red heart")
    private val suit = Emoji("♥️", "heart suit")
    private val thumbs = Emoji("👍", "thumbs up", listOf("👍🏻", "👍🏽"))
    private val small = listOf(rose, rosette, rocket, sparkling, red, suit, thumbs)

    private fun EmojiSearch.texts(query: String, recent: List<String> = emptyList()) =
        find(query, recent).map { it.base }

    private val assetDir = File(TestData.resourceDir.parentFile.parentFile, "main/assets/emoji")
    private val catalog by lazy { File(assetDir, "emoji.tsv").useLines { EmojiCatalog.parse(it) }.flatMap { it.emoji } }
    private fun hints(lang: String) = File(assetDir, "$lang.txt").bufferedReader(Charsets.UTF_8).use { EmojiHints.load(it) }

    @Test
    fun `an exact name comes before names that only start with the code`() {
        val search = EmojiSearch(small)
        assertEquals(listOf("🌹", "🏵️"), search.texts("rose"))
        // Prefix matches: the key closest in length first.
        assertEquals(listOf("🌹", "🚀", "🏵️"), search.texts("ro"))
    }

    @Test
    fun `the language list comes first, then a word of a name`() {
        val en = EmojiHints(listOf("heart" to listOf("❤️")))
        assertEquals(listOf("❤️", "💖", "♥️"), EmojiSearch(small, en).texts("heart"))
        // Without the list, names with the word keep the list's order.
        assertEquals(listOf("💖", "❤️", "♥️"), EmojiSearch(small).texts("heart"))
    }

    @Test
    fun `a recent emoji comes first among exact matches, in any skin tone`() {
        val search = EmojiSearch(small)
        assertEquals(listOf("♥️", "💖", "❤️"), search.texts("heart", recent = listOf("🚀", "♥️")))
        assertEquals("👍", search.texts("thumbs", recent = listOf("👍🏽")).first())
        // A recent emoji that only starts with the code does not pass an exact match.
        assertEquals(listOf("🌹", "🏵️"), search.texts("rose", recent = listOf("🏵️")))
    }

    @Test
    fun `codes are found case-insensitively and each emoji once`() {
        val search = EmojiSearch(small, EmojiHints(listOf("rose" to listOf("🌹"))))
        assertEquals(listOf("🌹", "🏵️"), search.texts("ROSE"))
    }

    @Test
    fun `codes are found in every language with a list and by English names everywhere`() {
        val ru = EmojiSearch(catalog, hints("ru"))
        assertEquals("😂", ru.texts("смех").first())
        assertEquals("😊", ru.texts("радостью").first()) // a stem with its ending
        assertTrue(ru.texts("рад").contains("😊"))
        assertEquals("🌹", ru.texts("rose").first())
        assertEquals("❤️", EmojiSearch(catalog, hints("he")).texts("לב").first())
        assertEquals("❤️", EmojiSearch(catalog, hints("en")).texts("heart").first())
        assertEquals("🇮🇱", EmojiSearch(catalog).texts("israel").first())
    }

    @Test
    fun `the code needs two letters and finds at most three emoji`() {
        val search = EmojiSearch(catalog)
        assertTrue(search.find("r").isEmpty())
        assertEquals(EmojiSearch.LIMIT, search.find("ro").size)
        assertEquals(2, EmojiSearch.MIN_QUERY)
    }

    @Test
    fun `an unknown code finds nothing`() {
        assertTrue(EmojiSearch(catalog, hints("en")).find("xyzzyq").isEmpty())
        assertTrue(EmojiSearch(emptyList()).find("rose").isEmpty())
    }

    @Test
    fun `an emoji of the language list that the phone cannot draw is not offered`() {
        val search = EmojiSearch(listOf(rose), EmojiHints(listOf("flower" to listOf("🪻", "🌹"))))
        assertEquals(listOf("🌹"), search.texts("flower"))
    }

    @Test
    fun `a code is letters right after a colon that starts a word`() {
        assertEquals(EmojiSearch.Code("rose", 5), EmojiSearch.codeBefore(":rose", fieldStart = true))
        assertEquals(EmojiSearch.Code("rose", 5), EmojiSearch.codeBefore("I love :rose", fieldStart = false))
        assertEquals(EmojiSearch.Code("смех", 5), EmojiSearch.codeBefore("ну\n:смех", fieldStart = false))
        assertEquals(EmojiSearch.Code("לב", 3), EmojiSearch.codeBefore("(:לב", fieldStart = false))
    }

    @Test
    fun `the code to replace covers the colon`() {
        val text = "I love :rose"
        val code = EmojiSearch.codeBefore(text, fieldStart = false)!!
        assertEquals(":rose", text.takeLast(code.length))
    }

    @Test
    fun `a colon in the middle of a word, a time or a link starts no code`() {
        for (text in listOf("10:30", "10:ab", "http://", "http:abc", "word:rose", "::rose", ":", "x :", "x : rose")) {
            assertNull(text, EmojiSearch.codeBefore(text, fieldStart = true))
        }
        // Text cut off right before the colon: what comes before it is not known.
        assertNull(EmojiSearch.codeBefore(":rose", fieldStart = false))
    }
}
