package com.github.dm17ryk.smartaikeyboard.layout

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeySpecTest {

    @Test
    fun `single characters are one option each`() {
        assertEquals(listOf("@", "á", "à", "ä"), KeySpec("a", "@áàä").options)
    }

    @Test
    fun `options with spaces may be longer than one character`() {
        assertEquals(listOf("5", "⅚", "⅝", "gʹ", "😊"), KeySpec("5", "5 ⅚ ⅝ gʹ 😊").options)
    }

    @Test
    fun `an emoji written without spaces is not cut in half`() {
        assertEquals(listOf("😊", "!"), KeySpec(",", "😊!").options)
    }

    @Test
    fun `the corner shows the first option unless the key asks for none`() {
        assertEquals("!", KeySpec(".", "! ? ,").hintText)
        assertNull(KeySpec("5", "5 ⅚", hint = false).hintText)
        assertNull(KeySpec("x").hintText)
    }

    @Test
    fun `latin letters offer their accented forms`() {
        assertTrue("ı" in Accents.of("i"))
        assertTrue("ğ" in Accents.of("G"))
        assertTrue(Accents.of("ж").isEmpty())
    }
}
