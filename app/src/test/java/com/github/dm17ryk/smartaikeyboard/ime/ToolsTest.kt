package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsTest {

    @Test
    fun `nothing saved gives the default bar, without the emoji button`() {
        assertEquals(Tools.DEFAULT_PINNED, Tools.parse(null))
        assertFalse(Tool.EMOJI in Tools.DEFAULT_PINNED)
        assertFalse(Tool.ONE_HANDED in Tools.DEFAULT_PINNED)
    }

    @Test
    fun `Translate is on the default bar, and only the AI tools hide in private fields`() {
        assertTrue(Tool.TRANSLATE in Tools.DEFAULT_PINNED)
        assertTrue(Tools.DEFAULT_PINNED.size <= Tools.MAX_PINNED)
        // Draw me reads the field's text and may ask the model (#217), so it is hidden in private fields too.
        assertEquals(listOf(Tool.STYLE, Tool.TRANSLATE, Tool.DRAW_ME), Tool.entries.filter { it.ai })
    }

    @Test
    fun `saved pins keep their order and drop unknown and repeated names`() {
        assertEquals(listOf(Tool.SETTINGS, Tool.STYLE), Tools.parse("SETTINGS, STYLE,GONE,SETTINGS"))
        assertEquals(emptyList<Tool>(), Tools.parse(""))
    }

    @Test
    fun `no more than the bar holds is ever loaded`() {
        val all = Tools.format(Tool.entries + Tool.entries)
        assertEquals(minOf(Tools.MAX_PINNED, Tool.entries.size), Tools.parse(all).size)
    }

    @Test
    fun `format and parse round-trip`() {
        val pins = listOf(Tool.LANGUAGE, Tool.EMOJI)
        assertEquals(pins, Tools.parse(Tools.format(pins)))
    }

    @Test
    fun `Edit text is in the tools panel but not pinned by default`() {
        assertFalse(Tool.EDIT in Tools.DEFAULT_PINNED)
        assertEquals(listOf(Tool.EDIT), Tools.parse("EDIT"))
    }

    @Test
    fun `Incognito is a tool for every field, not pinned by default`() {
        assertFalse(Tool.INCOGNITO.ai)
        assertFalse(Tool.INCOGNITO in Tools.DEFAULT_PINNED)
        assertEquals(listOf(Tool.INCOGNITO, Tool.STYLE), Tools.parse("INCOGNITO,STYLE"))
    }

    @Test
    fun `toggle pins at the end and unpins`() {
        val pins = listOf(Tool.STYLE)
        assertEquals(listOf(Tool.STYLE, Tool.EMOJI), Tools.toggle(pins, Tool.EMOJI))
        assertEquals(emptyList<Tool>(), Tools.toggle(pins, Tool.STYLE))
    }
}
