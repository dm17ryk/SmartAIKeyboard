package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

/** The recent own instructions kept on the phone (#328): newest first, each once, at most [RecentInstructions.MAX]. */
class RecentInstructionsTest {

    @Test
    fun `a new instruction goes first`() {
        val recent = RecentInstructions.remember(listOf("make it polite"), "turn into a haiku")
        assertEquals(listOf("turn into a haiku", "make it polite"), recent)
    }

    @Test
    fun `an instruction used again moves first, once, in its newest wording`() {
        val recent = RecentInstructions.remember(listOf("a", "Make it Polite", "b"), "make it  polite ")
        assertEquals(listOf("make it polite", "a", "b"), recent)
    }

    @Test
    fun `the list keeps the newest few`() {
        var recent = emptyList<String>()
        for (i in 1..RecentInstructions.MAX + 3) recent = RecentInstructions.remember(recent, "instruction $i")
        assertEquals(RecentInstructions.MAX, recent.size)
        assertEquals("instruction ${RecentInstructions.MAX + 3}", recent.first())
        assertEquals("instruction 4", recent.last())
    }

    @Test
    fun `a blank instruction is not kept`() {
        assertEquals(listOf("a"), RecentInstructions.remember(listOf("a"), "   "))
    }

    @Test
    fun `delete takes one out`() {
        assertEquals(listOf("a", "c"), RecentInstructions.forget(listOf("a", "b", "c"), "b"))
        assertEquals(listOf("a"), RecentInstructions.forget(listOf("a"), "missing"))
    }

    @Test
    fun `saved and read back as they were`() {
        val recent = listOf("make it shorter", "сделай вежливее", "תקצר את זה")
        assertEquals(recent, RecentInstructions.parse(RecentInstructions.format(recent)))
    }

    @Test
    fun `reading drops empty lines, repeats and the extra ones`() {
        assertEquals(emptyList<String>(), RecentInstructions.parse(null))
        assertEquals(emptyList<String>(), RecentInstructions.parse(""))
        assertEquals(listOf("a", "b"), RecentInstructions.parse("a\n\nA\nb\n"))
        val many = (1..20).joinToString("\n") { "x$it" }
        assertEquals(RecentInstructions.MAX, RecentInstructions.parse(many).size)
    }
}
