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

    // ------------------------------------------------------------------ ASCII codes and Base64 (#215)

    @Test
    fun `ASCII codes give each character its decimal code, and code points beyond ASCII`() {
        assertEquals("72 105 33", AsciiCodes.encode("Hi!"))
        assertEquals("97 32 98", AsciiCodes.encode("a b"))
        assertEquals("1103", AsciiCodes.encode("я"))
        assertEquals("128512", AsciiCodes.encode("😀"))
        assertEquals("", AsciiCodes.encode(""))
    }

    @Test
    fun `ASCII codes read back exactly, and a token that is no code stays`() {
        for (text in listOf("Hi!", "a b", "привет, мир", "שלום", "h😀i 👍🏽", "tab\tnew\nline")) {
            assertEquals(text, AsciiCodes.decode(AsciiCodes.encode(text)))
        }
        assertEquals("H#i", AsciiCodes.decode(" 72  #\n105 "))
        assertEquals("9999999", AsciiCodes.decode("9999999"))
    }

    @Test
    fun `Base64 matches the RFC 4648 test vectors`() {
        val vectors = listOf("" to "", "f" to "Zg==", "fo" to "Zm8=", "foo" to "Zm9v", "foob" to "Zm9vYg==",
            "fooba" to "Zm9vYmE=", "foobar" to "Zm9vYmFy")
        for ((text, base64) in vectors) {
            assertEquals(text, base64, Base64Text.encode(text))
            assertEquals(base64, text, Base64Text.decode(base64))
        }
    }

    @Test
    fun `Base64 encodes the UTF-8 bytes of any text and reads it back`() {
        assertEquals("SGkh", Base64Text.encode("Hi!"))
        assertEquals("0L/RgNC40LLQtdGC", Base64Text.encode("привет"))
        assertEquals("8J+YgA==", Base64Text.encode("😀"))
        for (text in listOf("Hi!", "привет, мир", "שלום", "h😀i 👍🏽", "tab\tnew\nline", "a".repeat(1000))) {
            assertEquals(text, Base64Text.decode(Base64Text.encode(text)))
        }
    }

    @Test
    fun `binary and hex give the UTF-8 bytes, a byte apart`() {
        assertEquals("01001000 01101001", ByteCodes.BINARY.encode("Hi"))
        assertEquals("00100000", ByteCodes.BINARY.encode(" "))
        assertEquals("48 69 21", ByteCodes.HEX.encode("Hi!"))
        assertEquals("D1 8F", ByteCodes.HEX.encode("я"))
        assertEquals("D0 BF D1 80 D0 B8 D0 B2 D0 B5 D1 82", ByteCodes.HEX.encode("привет"))
        assertEquals("F0 9F 98 80", ByteCodes.HEX.encode("😀"))
        assertEquals("", ByteCodes.HEX.encode(""))
        assertEquals("", ByteCodes.BINARY.encode(""))
    }

    @Test
    fun `binary and hex read back, with or without spaces and in any case`() {
        for (codes in listOf(ByteCodes.BINARY, ByteCodes.HEX)) {
            for (text in listOf("Hi!", "привет, мир", "שלום", "h😀i 👍🏽", "tab\tnew\nline")) {
                assertEquals(text, codes.decode(codes.encode(text)))
            }
        }
        assertEquals("Hi!", ByteCodes.HEX.decode("486921"))
        assertEquals("Hi!", ByteCodes.HEX.decode("48 69\n21"))
        assertEquals("я", ByteCodes.HEX.decode("d1 8f"))
        assertEquals("Hi", ByteCodes.BINARY.decode("0100100001101001"))
    }

    @Test
    fun `binary and hex refuse what is not whole bytes of text`() {
        assertNull(ByteCodes.HEX.decode("486"))
        assertNull(ByteCodes.HEX.decode("4G"))
        assertNull(ByteCodes.HEX.decode("-1"))
        assertNull(ByteCodes.BINARY.decode("0100100"))
        assertNull(ByteCodes.BINARY.decode("01001002"))
        // Half of я, and a lone continuation byte.
        assertNull(ByteCodes.HEX.decode("D1"))
        assertNull(ByteCodes.BINARY.decode("10000000"))
    }

    @Test
    fun `Base64 skips spaces and missing padding, and refuses what is not Base64 of text`() {
        assertEquals("foo", Base64Text.decode(" Zm 9v\n"))
        assertEquals("f", Base64Text.decode("Zg"))
        assertNull(Base64Text.decode("Z"))
        assertNull(Base64Text.decode("Zm9v!"))
        assertNull(Base64Text.decode("Zg==="))
        assertNull(Base64Text.decode("Zm=9v"))
        // 0xFF is no UTF-8.
        assertNull(Base64Text.decode("/w=="))
    }

    // ------------------------------------------------------------------ the table

    @Test
    fun `Morse, Braille, upside-down text, ASCII codes and Base64 can be read back`() {
        assertEquals("sos", Encoder.MORSE.decode(Encoder.MORSE.encode("SOS")))
        assertEquals("Hi", Encoder.BRAILLE.decode(Encoder.BRAILLE.encode("Hi")))
        assertEquals("Hi", Encoder.UPSIDE_DOWN.decode(Encoder.UPSIDE_DOWN.encode("Hi")))
        assertEquals("Hi", Encoder.ASCII.decode(Encoder.ASCII.encode("Hi")))
        assertEquals("Hi", Encoder.BINARY.decode(Encoder.BINARY.encode("Hi")))
        assertEquals("Hi", Encoder.HEX.decode(Encoder.HEX.encode("Hi")))
        assertEquals("Hi", Encoder.BASE64.decode(Encoder.BASE64.encode("Hi")))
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
