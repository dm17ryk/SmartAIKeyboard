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
        assertTrue(Accents.of("1").isEmpty())
    }

    @Test
    fun `russian vowels offer the stress mark first, then other cyrillic letters`() {
        assertEquals("а́", Accents.of("а").first())
        assertEquals("я́", Accents.of("Я").first())
        assertEquals(listOf("о́", "ө"), Accents.of("о"))
        assertTrue("ё" in Accents.of("е") && "є" in Accents.of("е"))
        assertTrue("ґ" in Accents.of("г"))
        assertTrue("җ" in Accents.of("ж"))
        // Consonants carry no stress mark.
        assertTrue(Accents.of("г").none { it.endsWith("́") })
    }

    @Test
    fun `hebrew letters offer final forms, geresh and dagesh`() {
        assertEquals("ף", Accents.of("פ").first())
        assertTrue("פּ" in Accents.of("פ"))
        assertTrue("צ׳" in Accents.of("צ"))
        assertTrue("ג׳" in Accents.of("ג"))
        assertEquals(listOf("ם"), Accents.of("מ"))
        assertEquals(2, Accents.of("ש").size)
    }

    @Test
    fun `every variant is a short letter, never a blank`() {
        for (letter in "abcdefghijklmnopqrstuvwxyzабвгдеёжзийклмнопрстуфхцчшщъыьэюяאבגדהוזחטיכלמנסעפצקרשת") {
            for (v in Accents.of(letter.toString())) {
                assertTrue("'$letter' -> '$v'", v.isNotBlank() && v.length <= 3)
            }
        }
    }
}
