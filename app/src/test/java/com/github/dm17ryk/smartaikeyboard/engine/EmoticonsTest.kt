package com.github.dm17ryk.smartaikeyboard.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Emoticons and emoji offer each other (#288): the table, the word boundary, and whole emoji. */
class EmoticonsTest {

    private fun emojiFor(before: String, fieldStart: Boolean = true) = Emoticons.emojiBefore(before, fieldStart)

    @Test
    fun `the table has emoji for every row and each emoticon once`() {
        val texts = Emoticons.TABLE.flatMap { it.texts }
        assertEquals("an emoticon in two rows", texts.size, texts.toSet().size)
        Emoticons.TABLE.forEach { assertTrue(it.texts.isNotEmpty() && it.emoji.isNotEmpty()) }
        // The issue's own list.
        listOf(":)", ":-)", "=)", ":D", "xD", "XD", ":(", ":'(", ";)", ":P", ";P", ":O", ":|", ":/", ":*", "<3", "</3",
            "B)", "8)", ">:(", ":S", "O:)", ">:)", "^_^", "^^", "-_-", "o_O", "O_o", "T_T", ":3", "¯\\_(ツ)_/¯")
            .forEach { assertTrue("$it is missing", it in texts) }
    }

    @Test
    fun `an emoticon at the start of a word offers its emoji, best first`() {
        assertEquals(Emoticons.Match(":)", listOf("🙂", "😊")), emojiFor(":)"))
        assertEquals(":)", emojiFor("great :)")?.text)
        assertEquals(":D", emojiFor("so\n:D")?.text)
        assertEquals("❤️", emojiFor("love you <3")?.emoji?.first())
        assertEquals("🤷", emojiFor("well ¯\\_(ツ)_/¯")?.emoji?.first())
    }

    @Test
    fun `the longest emoticon wins`() {
        assertEquals(Emoticons.Match(">:(", listOf("😠")), emojiFor("no >:("))
        assertEquals("💔", emojiFor("</3")?.emoji?.first())
        assertEquals("😇", emojiFor("O:)")?.emoji?.first())
        assertEquals("😈", emojiFor(">:)")?.emoji?.first())
    }

    @Test
    fun `no emoticon inside a word, a link, a time, a ratio or an address`() {
        assertNull(emojiFor("great:)"))
        assertNull(emojiFor("see http:/"))
        assertNull(emojiFor("http://"))
        assertNull(emojiFor("at 10:3"))
        assertNull(emojiFor("at 10:30"))
        assertNull(emojiFor("1:3"))
        assertNull(emojiFor("a:b"))
        assertNull(emojiFor("me@site.com"))
        assertNull(emojiFor("hexD"))
        assertNull(emojiFor("abc"))
    }

    @Test
    fun `an emoticon that may be cut off at the start of what was read is not trusted`() {
        assertNull(emojiFor(":)", fieldStart = false))
        assertEquals(":)", emojiFor(" :)", fieldStart = false)?.text)
    }

    @Test
    fun `the start of an emoticon is told from other punctuation`() {
        listOf(":)", ":-", ":'", ";)", ";-", ":3", ":/", ":P").forEach { assertTrue(it, Emoticons.startsEmoticon(it)) }
        listOf(":.", ":1", ";,", "").forEach { assertFalse(it, Emoticons.startsEmoticon(it)) }
        assertTrue(Emoticons.isEmoticon(";P"))
        assertFalse(Emoticons.isEmoticon(";Pe"))
    }

    @Test
    fun `a text form is labelled left to right, an emoji as it is`() {
        val back = Emoticons.offerFor("ну 🙂", fieldStart = true, emojiJustPut = true)!!
        assertEquals(listOf(":)", "=)"), back.choices)
        // Isolated, so a right-to-left strip never shows "(:"; the text put in stays ":)".
        assertEquals("⁦:)⁩", back.labelOf(":)"))
        val forward = Emoticons.offerFor("ну :)", fieldStart = true, emojiJustPut = false)!!
        assertEquals("🙂", forward.labelOf("🙂"))
    }

    @Test
    fun `the start of an emoticon before the cursor counts only at the start of a word`() {
        listOf("ok O:", "ok o_", "ok T_", "ok B)", "ok ¯\\_(ツ)").forEach {
            assertTrue(it, Emoticons.startsEmoticonBefore(it, fieldStart = false))
        }
        assertTrue(Emoticons.startsEmoticonBefore("O:", fieldStart = true))
        assertFalse(Emoticons.startsEmoticonBefore("O:", fieldStart = false))
        listOf("okO:", "ok so:", "10:", "ok teh:", "ok x_y").forEach {
            assertFalse(it, Emoticons.startsEmoticonBefore(it, fieldStart = false))
        }
    }

    @Test
    fun `an emoji offers its best one or two text forms`() {
        assertEquals(listOf(":)", "=)"), Emoticons.backFor("🙂"))
        assertEquals(listOf(":D", "xD"), Emoticons.backFor("😀"))
        assertEquals("the rows it leads first", listOf("^_^", "^^"), Emoticons.backFor("😊"))
        assertEquals("a second choice still has a form", listOf(":D", "xD"), Emoticons.backFor("😄"))
        assertEquals(listOf(":P"), Emoticons.backFor("😛"))
        assertEquals(listOf("<3"), Emoticons.backFor("❤️"))
        assertEquals(listOf("¯\\_(ツ)_/¯"), Emoticons.backFor("🤷"))
        assertEquals(listOf("T_T"), Emoticons.backFor("😭"))
        assertEquals(listOf("-_-"), Emoticons.backFor("😑"))
        assertEquals(listOf("o_O"), Emoticons.backFor("😳"))
        assertEquals(listOf(">:("), Emoticons.backFor("😠"))
        assertEquals(emptyList<String>(), Emoticons.backFor("🌹"))
        Emoticons.backTable().forEach { (emoji, texts) -> assertTrue("$emoji has no text form", texts.isNotEmpty()) }
    }

    @Test
    fun `a whole emoji is read before the cursor, with its selector, skin tone and gender`() {
        assertEquals(Emoticons.Retro("❤️", listOf("<3")), Emoticons.retroBefore("I ❤️"))
        assertEquals("the text heart too", Emoticons.Retro("❤", listOf("<3")), Emoticons.retroBefore("❤"))
        val shrug = listOf("¯\\_(ツ)_/¯")
        assertEquals(Emoticons.Retro("🤷‍♂️", shrug), Emoticons.retroBefore("ok 🤷‍♂️"))
        assertEquals(Emoticons.Retro("🤷🏽", shrug), Emoticons.retroBefore("🤷🏽"))
        assertEquals(Emoticons.Retro("🤷🏽‍♀️", shrug), Emoticons.retroBefore("x🤷🏽‍♀️"))
        assertEquals("only the last of two", Emoticons.Retro("😀", listOf(":D", "xD")), Emoticons.retroBefore("😀😀"))
        assertNull("another emoji joined to it is an emoji of its own", Emoticons.retroBefore("❤️‍🔥"))
        assertNull(Emoticons.retroBefore("ok"))
        assertNull(Emoticons.retroBefore(""))
    }

    @Test
    fun `the strip offers the emoji of a typed emoticon, and the text of an emoji just put in`() {
        assertEquals(Emoticons.Offer(":)", "", listOf("🙂", "😊"), toEmoji = true), Emoticons.offerFor("hi :)", true, emojiJustPut = false))
        assertEquals(Emoticons.Offer("🙂", "", listOf(":)", "=)"), toEmoji = false), Emoticons.offerFor("hi 🙂", true, emojiJustPut = true))
        assertEquals("the space the strip adds after an emoji",
            Emoticons.Offer("😀", " ", listOf(":D", "xD"), toEmoji = false), Emoticons.offerFor("hi 😀 ", true, emojiJustPut = true))
        assertNull("an emoji not just put in", Emoticons.offerFor("hi 🙂", true, emojiJustPut = false))
        assertEquals("a pasted emoticon", ":)", Emoticons.offerFor("lol :)", true, emojiJustPut = true)?.original)
        assertNull(Emoticons.offerFor("10:30", true, emojiJustPut = false))
    }
}
