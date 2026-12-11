package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.engine.Emoticons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Help page's emoticon table (#288) is built from the keyboard's own table, both ways. */
class EmoticonsPageTest {

    @Test
    fun `every row of the table is listed, with every emoticon and emoji of it`() {
        val rows = emoticonHelpRows()
        assertEquals(Emoticons.TABLE.size, rows.size)
        Emoticons.TABLE.zip(rows).forEach { (row, shown) ->
            assertEquals(row.texts, shown.first.split(HELP_SEPARATOR))
            assertEquals(row.emoji, shown.second.split(HELP_SEPARATOR))
        }
    }

    @Test
    fun `every emoji of the table is listed once, with the text forms it offers`() {
        val rows = emojiHelpRows()
        val emoji = Emoticons.TABLE.flatMap { it.emoji }.distinct()
        assertEquals(emoji, rows.map { it.first })
        rows.forEach { (e, texts) ->
            assertEquals(Emoticons.backFor(e), texts.split(HELP_SEPARATOR))
            assertTrue(texts.isNotEmpty())
        }
    }

    @Test
    fun `the page opens from Help and stays off the home list`() {
        assertEquals(SettingsPage.HELP, SettingsPage.EMOTICONS.parent)
        assertTrue(SettingsPage.EMOTICONS !in SettingsPage.home)
    }
}
