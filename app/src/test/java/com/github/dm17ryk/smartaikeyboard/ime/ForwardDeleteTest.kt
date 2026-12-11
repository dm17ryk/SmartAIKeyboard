package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Test

class ForwardDeleteTest {
    private fun length(after: String) = LlmKeyboardService.forwardDeleteLength(after)

    @Test
    fun `deletes one plain character`() {
        assertEquals(1, length("abc"))
        assertEquals(1, length(" world"))
        assertEquals(1, length("שלום"))
    }

    @Test
    fun `nothing after the cursor deletes nothing`() {
        assertEquals(0, length(""))
    }

    @Test
    fun `never splits a surrogate pair`() {
        // U+1F600 (grinning face) is two UTF-16 units.
        assertEquals(2, length("😀 hi"))
        assertEquals(2, length("😀"))
    }

    @Test
    fun `a letter goes with its accent`() {
        // e + combining acute accent, then x.
        assertEquals(2, length("éx"))
    }
}
