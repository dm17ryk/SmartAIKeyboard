package com.github.dm17ryk.smartaikeyboard.translate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncodersTest {
    private val ascii = "The quick brown fox jumps over the lazy dog"

    // ------------------------------------------------------------------ Morse

    @Test
    fun `Morse spells letters with spaces and words with a slash`() {
        assertEquals("... --- ...", Morse.encode("SOS"))
        assertEquals(".... .. / - .... . .-. .", Morse.encode("Hi there"))
    }

    @Test
    fun `Morse reads back Latin text, digits and punctuation`() {
        for (text in listOf(ascii, "sos 112, help! where are you?", "meet at 10:30 (gate 4)")) {
            assertEquals(text.lowercase(), Morse.decode(Morse.encode(text)))
        }
    }

    @Test
    fun `Morse spells Cyrillic with the Russian codes and keeps unknown characters`() {
        assertEquals("-- .. .-.", Morse.encode("мир"))
        assertEquals("---. / ----", Morse.encode("ч ш"))
        assertEquals("# / .-", Morse.encode("# a"))
        assertEquals("# a", Morse.decode("# / .-"))
    }

    @Test
    fun `Morse keeps an emoji whole, surrogate pairs and joined sequences included`() {
        assertEquals("😀 / .-", Morse.encode("😀 a"))
        assertEquals(".... 😀 ..", Morse.encode("h😀i"))
        assertEquals("❤️ / 👩‍💻", Morse.encode("❤️ 👩‍💻"))
        assertEquals("h😀i", Morse.decode(Morse.encode("h😀i")).replace(" ", ""))
    }

    // ------------------------------------------------------------------ Braille

    @Test
    fun `Braille gives Unicode cells with capital and number signs`() {
        assertEquals("⠓⠊", Braille.encode("hi"))
        assertEquals("⠠⠓⠊", Braille.encode("Hi"))
        assertEquals("⠼⠁⠃⠉", Braille.encode("123"))
        assertEquals("⠼⠁⠰⠁", Braille.encode("1a"))
        assertTrue(Braille.encode(ascii).all { it == ' ' || it in '⠀'..'⣿' })
    }

    @Test
    fun `Braille reads back letters, capitals, digits and punctuation`() {
        for (text in listOf(ascii, "Hello, World!", "Room 101a, floor 3; gate 7b. Ok? Don't-stop", "2024 Z9 j0")) {
            assertEquals(text, Braille.decode(Braille.encode(text)))
        }
    }

    // ------------------------------------------------------------------ upside down

    @Test
    fun `upside-down text flips and reverses`() {
        assertEquals("plɹoʍ ollǝɥ", UpsideDown.encode("hello world"))
        assertEquals("¿ʎɥʍ", UpsideDown.encode("why?"))
    }

    @Test
    fun `upside-down text reads back for every ASCII letter, digit and the common punctuation`() {
        assertTrue(UpsideDown.isOneToOne())
        val all = ('a'..'z').joinToString("") + ('A'..'Z').joinToString("") + "0123456789 .,?!'()[]{}<>_&"
        for (text in listOf(ascii, ascii.uppercase(), all, "Ok, 69 (or 96)?")) {
            assertEquals(text, UpsideDown.decode(UpsideDown.encode(text)))
        }
    }

    @Test
    fun `upside-down keeps emoji whole and other scripts as they are`() {
        assertEquals("😀 тевирп", UpsideDown.encode("привет 😀"))
        assertEquals("привет 😀", UpsideDown.decode(UpsideDown.encode("привет 😀")))
    }

    @Test
    fun `upside-down moves emoji of several code points as one piece`() {
        // A skin tone, a flag, a joined emoji, a keycap and a letter with a combining accent.
        for (piece in listOf("👍🏽", "🇺🇸", "👩‍💻", "❤️", "1️⃣", "é", "🏴󠁧󠁢󠁳󠁣󠁴󠁿")) {
            assertEquals("${piece}ɐ", UpsideDown.encode("a$piece"))
            assertEquals("a$piece", UpsideDown.decode(UpsideDown.encode("a$piece")))
        }
        assertEquals("🇩🇪🇺🇸", UpsideDown.encode("🇺🇸🇩🇪"))
    }

    @Test
    fun `graphemes split text into the characters a reader sees`() {
        assertEquals(listOf("a", "👍🏽", "🇺🇸", "🇩🇪", "👩‍💻", "b"), Graphemes.split("a👍🏽🇺🇸🇩🇪👩‍💻b"))
        assertEquals(emptyList<String>(), Graphemes.split(""))
    }

    // ------------------------------------------------------------------ runes and leet

    @Test
    fun `runes transliterate letter by letter, with th and ng as one rune`() {
        assertEquals("ᚦᛟᚱ", Runes.encode("Thor"))
        assertEquals("ᛊᛁᛜ", Runes.encode("sing"))
        assertEquals("ᚲᚨᛏ ᚲᛁᛏ", Runes.encode("cat kit"))
        assertEquals("ᛗᛁᚱ", Runes.encode("мир"))
        assertEquals("ᚺᛁ!", Runes.encode("hi!"))
    }

    @Test
    fun `leet swaps letters for digits`() {
        assertEquals("l337 5p34k", Leet.encode("leet speak"))
        assertEquals("H3ll0 W0rld", Leet.encode("Hello World"))
    }

    // ------------------------------------------------------------------ the table

    @Test
    fun `only Morse, Braille and upside-down text can be read back`() {
        assertEquals("sos", Encoder.MORSE.decode(Encoder.MORSE.encode("SOS")))
        assertEquals("Hi", Encoder.BRAILLE.decode(Encoder.BRAILLE.encode("Hi")))
        assertEquals("Hi", Encoder.UPSIDE_DOWN.decode(Encoder.UPSIDE_DOWN.encode("Hi")))
        assertNull(Encoder.RUNES.decode("ᚦᛟᚱ"))
        assertNull(Encoder.LEET.decode("l337"))
    }

    @Test
    fun `every encoder has its own private-use code and is found by it`() {
        val codes = Encoder.entries.map { it.code }
        assertEquals(codes.distinct(), codes)
        assertTrue(codes.all { it.startsWith("x-") })
        for (e in Encoder.entries) assertEquals(e, Encoder.of(e.code))
        assertNull(Encoder.of("en"))
        assertNull(Encoder.of(null))
    }
}
