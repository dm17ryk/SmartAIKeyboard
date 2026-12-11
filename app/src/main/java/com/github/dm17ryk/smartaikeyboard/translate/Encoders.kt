package com.github.dm17ryk.smartaikeyboard.translate

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction

/**
 * The exact encoders of the Translate panel's To menu (#150): plain tables, no AI model, so they are
 * instant, always the same, and work offline. Morse, Braille, upside-down text, ASCII codes and Base64
 * can be read back ([decode]); runes and leet lose letters (c, k and q are one rune; "1" may be i or l),
 * so they cannot, and neither can an ASCII-art banner.
 *
 * [font] is the FIGlet font of an ASCII-art banner (#217), read from assets/figlet/<font>.flf.
 */
enum class Encoder(
    val code: String,
    val label: String,
    val icon: String,
    val aliases: List<String>,
    val font: String? = null,
) {
    RUNES("x-runes", "Runes (Elder Futhark)", "ᚱ", listOf("Futhark", "Runic")),
    MORSE("x-morse", "Morse code", "📡", listOf("Morse")),
    BRAILLE("x-braille", "Braille", "⠃", listOf("Braille cells")),
    LEET("x-leet", "Leet (1337)", "💻", listOf("Leetspeak", "1337")),
    UPSIDE_DOWN("x-upside", "Upside-down text", "🙃", listOf("Flip text", "Upside down")),

    // For programmers (#215).
    ASCII("x-ascii", "ASCII codes", "🔢", listOf("ASCII", "Char codes", "Character codes", "Code points")),
    BINARY("x-binary", "Binary", "🤖", listOf("Bits", "Base 2", "Binary bytes")),
    HEX("x-hex", "Hex", "🔣", listOf("Hexadecimal", "Base 16", "Hex bytes")),
    BASE64("x-base64", "Base64", "🧩", listOf("Base 64")),

    // ASCII art: text as a FIGlet banner (#217).
    FIGLET_STANDARD("x-figlet-standard", "ASCII art: Standard", BANNER_ICON, bannerAliases("Standard"), "standard"),
    FIGLET_SMALL("x-figlet-small", "ASCII art: Small", BANNER_ICON, bannerAliases("Small"), "small"),
    FIGLET_BIG("x-figlet-big", "ASCII art: Big", BANNER_ICON, bannerAliases("Big"), "big"),
    FIGLET_SLANT("x-figlet-slant", "ASCII art: Slant", BANNER_ICON, bannerAliases("Slant", "Italic"), "slant"),
    FIGLET_BLOCK("x-figlet-block", "ASCII art: Block", BANNER_ICON, bannerAliases("Block"), "block"),
    FIGLET_SHADOW("x-figlet-shadow", "ASCII art: Shadow", BANNER_ICON, bannerAliases("Shadow"), "shadow");

    fun encode(text: String): String = when (this) {
        RUNES -> Runes.encode(text)
        MORSE -> Morse.encode(text)
        BRAILLE -> Braille.encode(text)
        LEET -> Leet.encode(text)
        UPSIDE_DOWN -> UpsideDown.encode(text)
        ASCII -> AsciiCodes.encode(text)
        BINARY -> ByteCodes.BINARY.encode(text)
        HEX -> ByteCodes.HEX.encode(text)
        BASE64 -> Base64Text.encode(text)
        FIGLET_STANDARD, FIGLET_SMALL, FIGLET_BIG, FIGLET_SLANT, FIGLET_BLOCK, FIGLET_SHADOW ->
            Figlet.banner(text, checkNotNull(font))
    }

    /** The text back, for the encoders that can be read back; null for the others and for broken Base64. */
    fun decode(text: String): String? = when (this) {
        MORSE -> Morse.decode(text)
        BRAILLE -> Braille.decode(text)
        UPSIDE_DOWN -> UpsideDown.decode(text)
        ASCII -> AsciiCodes.decode(text)
        BINARY -> ByteCodes.BINARY.decode(text)
        HEX -> ByteCodes.HEX.decode(text)
        BASE64 -> Base64Text.decode(text)
        RUNES, LEET, FIGLET_STANDARD, FIGLET_SMALL, FIGLET_BIG, FIGLET_SLANT, FIGLET_BLOCK, FIGLET_SHADOW -> null
    }

    companion object {
        fun of(code: String?): Encoder? = entries.firstOrNull { it.code == code }
    }
}

private const val BANNER_ICON = "🅰"

/** What the search finds every ASCII-art banner by, and the font's own names. */
private fun bannerAliases(vararg font: String) = listOf("ASCII art", "Banner", "FIGlet") + font

/**
 * Russian Cyrillic spelled in Latin letters ("щ" is "shch", "ъ" and "ь" are dropped): for runes, and for
 * banners in fonts that have no Cyrillic letters.
 */
internal object CyrillicLatin {
    private val LATIN = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "jo", 'ж' to "zh",
        'з' to "z", 'и' to "i", 'й' to "j", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o",
        'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "ts",
        'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "ju",
        'я' to "ja",
    )

    /** The Latin spelling of a lower-case letter, or null when it is not one of the table. */
    fun of(c: Char): String? = LATIN[c]

    /**
     * The Latin spelling of the letter at [index] in [text], in its case: a capital starts with a capital
     * ("Щука" → "Shchuka"), and is all capitals next to another capital ("ЩИ" → "SHCHI"). Null when it is
     * not a letter of the table.
     */
    fun spellAt(text: String, index: Int): String? {
        val c = text[index]
        val latin = LATIN[c.lowercaseChar()] ?: return null
        if (!c.isUpperCase()) return latin
        val capitalNear = text.getOrNull(index - 1)?.isUpperCase() == true || text.getOrNull(index + 1)?.isUpperCase() == true
        return if (capitalNear) latin.uppercase() else latin.replaceFirstChar { it.uppercaseChar() }
    }
}

/**
 * International Morse code for Latin letters, digits and common punctuation, and Russian Morse for
 * Cyrillic. Letters are separated by a space, words by " / ". A character with no code stays as it is.
 * Read back, Cyrillic comes out as the Latin letters with the same codes, so only Latin text round-trips.
 */
object Morse {
    const val WORD_GAP = " / "

    private val LATIN = mapOf(
        'a' to ".-", 'b' to "-...", 'c' to "-.-.", 'd' to "-..", 'e' to ".", 'f' to "..-.", 'g' to "--.",
        'h' to "....", 'i' to "..", 'j' to ".---", 'k' to "-.-", 'l' to ".-..", 'm' to "--", 'n' to "-.",
        'o' to "---", 'p' to ".--.", 'q' to "--.-", 'r' to ".-.", 's' to "...", 't' to "-", 'u' to "..-",
        'v' to "...-", 'w' to ".--", 'x' to "-..-", 'y' to "-.--", 'z' to "--..",
        '0' to "-----", '1' to ".----", '2' to "..---", '3' to "...--", '4' to "....-", '5' to ".....",
        '6' to "-....", '7' to "--...", '8' to "---..", '9' to "----.",
        '.' to ".-.-.-", ',' to "--..--", '?' to "..--..", '\'' to ".----.", '!' to "-.-.--", '/' to "-..-.",
        '(' to "-.--.", ')' to "-.--.-", '&' to ".-...", ':' to "---...", ';' to "-.-.-.", '=' to "-...-",
        '+' to ".-.-.", '-' to "-....-", '"' to ".-..-.", '@' to ".--.-.",
    )

    /** Russian Morse: most letters share the code of a Latin letter. */
    private val CYRILLIC = mapOf(
        'а' to ".-", 'б' to "-...", 'в' to ".--", 'г' to "--.", 'д' to "-..", 'е' to ".", 'ё' to ".",
        'ж' to "...-", 'з' to "--..", 'и' to "..", 'й' to ".---", 'к' to "-.-", 'л' to ".-..", 'м' to "--",
        'н' to "-.", 'о' to "---", 'п' to ".--.", 'р' to ".-.", 'с' to "...", 'т' to "-", 'у' to "..-",
        'ф' to "..-.", 'х' to "....", 'ц' to "-.-.", 'ч' to "---.", 'ш' to "----", 'щ' to "--.-",
        'ъ' to "--.--", 'ы' to "-.--", 'ь' to "-..-", 'э' to "..-..", 'ю' to "..--", 'я' to ".-.-",
    )

    private val BACK = LATIN.entries.associate { (char, code) -> code to char }

    fun encode(text: String): String =
        text.trim().split(SPACES).filter { it.isNotEmpty() }.joinToString(WORD_GAP) { encodeWord(it) }

    /**
     * One code per letter, separated by spaces. A run of characters with no code (an emoji, with its
     * surrogate halves, joiners and variation selectors) stays together as one token, so it is not broken.
     */
    private fun encodeWord(word: String): String {
        val tokens = mutableListOf<String>()
        val other = StringBuilder()
        for (c in word.lowercase()) {
            val code = LATIN[c] ?: CYRILLIC[c]
            if (code == null) {
                other.append(c)
                continue
            }
            if (other.isNotEmpty()) {
                tokens += other.toString()
                other.clear()
            }
            tokens += code
        }
        if (other.isNotEmpty()) tokens += other.toString()
        return tokens.joinToString(" ")
    }

    /** Morse back to lower-case Latin text; a token that is not a code stays as it is. */
    fun decode(morse: String): String = morse.trim().split(WORDS).filter { it.isNotBlank() }.joinToString(" ") { word ->
        word.trim().split(SPACES).joinToString("") { BACK[it]?.toString() ?: it }
    }

    private val SPACES = Regex("\\s+")
    private val WORDS = Regex("\\s*/\\s*")
}

/**
 * English Braille, grade 1, as Unicode Braille cells: a capital sign before a capital letter, a number
 * sign before digits (and a letter sign when a letter a-j follows them). Spaces stay spaces; a character
 * with no cell stays as it is.
 */
object Braille {
    private const val CAPITAL = '⠠'
    private const val NUMBER = '⠼'
    private const val LETTER = '⠰'

    private val LETTERS = mapOf(
        'a' to '⠁', 'b' to '⠃', 'c' to '⠉', 'd' to '⠙', 'e' to '⠑', 'f' to '⠋', 'g' to '⠛', 'h' to '⠓',
        'i' to '⠊', 'j' to '⠚', 'k' to '⠅', 'l' to '⠇', 'm' to '⠍', 'n' to '⠝', 'o' to '⠕', 'p' to '⠏',
        'q' to '⠟', 'r' to '⠗', 's' to '⠎', 't' to '⠞', 'u' to '⠥', 'v' to '⠧', 'w' to '⠺', 'x' to '⠭',
        'y' to '⠽', 'z' to '⠵',
    )

    private val PUNCTUATION = mapOf(
        ',' to '⠂', ';' to '⠆', ':' to '⠒', '.' to '⠲', '!' to '⠖', '?' to '⠦', '\'' to '⠄', '-' to '⠤',
    )

    /** Digits 1-9 and 0 are the cells of a-j after a number sign. */
    private const val DIGIT_LETTERS = "jabcdefghi"

    private val BACK_LETTERS = LETTERS.entries.associate { (char, cell) -> cell to char }
    private val BACK_PUNCTUATION = PUNCTUATION.entries.associate { (char, cell) -> cell to char }

    fun encode(text: String): String {
        val out = StringBuilder()
        var inNumber = false
        for (c in text) {
            if (c.isDigit() && c in '0'..'9') {
                if (!inNumber) out.append(NUMBER)
                inNumber = true
                out.append(LETTERS.getValue(DIGIT_LETTERS[c - '0']))
                continue
            }
            val lower = c.lowercaseChar()
            val cell = LETTERS[lower]
            // After a number, a-j would read as digits: the letter sign says a letter comes.
            if (inNumber && cell != null && lower in 'a'..'j') out.append(LETTER)
            inNumber = false
            when {
                cell != null -> {
                    if (c.isUpperCase()) out.append(CAPITAL)
                    out.append(cell)
                }
                else -> out.append(PUNCTUATION[c] ?: c)
            }
        }
        return out.toString()
    }

    fun decode(cells: String): String {
        val out = StringBuilder()
        var inNumber = false
        var capital = false
        for (c in cells) {
            when {
                c == NUMBER -> inNumber = true
                c == LETTER -> inNumber = false
                c == CAPITAL -> capital = true
                inNumber && BACK_LETTERS[c]?.let { it in DIGIT_LETTERS } == true ->
                    out.append('0' + DIGIT_LETTERS.indexOf(BACK_LETTERS.getValue(c)))
                else -> {
                    inNumber = false
                    val letter = BACK_LETTERS[c]
                    out.append(
                        when {
                            letter != null && capital -> letter.uppercaseChar()
                            letter != null -> letter
                            else -> BACK_PUNCTUATION[c] ?: c
                        }
                    )
                    capital = false
                }
            }
        }
        return out.toString()
    }
}

/**
 * Elder Futhark runes, letter by letter (a transliteration, not a translation): "th" is ᚦ and "ng" ᛜ;
 * c, k and q are all ᚲ. Cyrillic is first spelled in Latin letters. Other characters stay as they are.
 */
object Runes {
    private val RUNES = mapOf(
        'a' to "ᚨ", 'b' to "ᛒ", 'c' to "ᚲ", 'd' to "ᛞ", 'e' to "ᛖ", 'f' to "ᚠ", 'g' to "ᚷ", 'h' to "ᚺ",
        'i' to "ᛁ", 'j' to "ᛃ", 'k' to "ᚲ", 'l' to "ᛚ", 'm' to "ᛗ", 'n' to "ᚾ", 'o' to "ᛟ", 'p' to "ᛈ",
        'q' to "ᚲ", 'r' to "ᚱ", 's' to "ᛊ", 't' to "ᛏ", 'u' to "ᚢ", 'v' to "ᚹ", 'w' to "ᚹ", 'x' to "ᚲᛊ",
        'y' to "ᛃ", 'z' to "ᛉ",
    )

    private val PAIRS = mapOf("th" to "ᚦ", "ng" to "ᛜ")

    fun encode(text: String): String {
        val latin = text.lowercase().map { CyrillicLatin.of(it) ?: it.toString() }.joinToString("")
        val out = StringBuilder()
        var i = 0
        while (i < latin.length) {
            val pair = if (i + 1 < latin.length) PAIRS[latin.substring(i, i + 2)] else null
            if (pair != null) {
                out.append(pair)
                i += 2
                continue
            }
            out.append(RUNES[latin[i]] ?: latin[i].toString())
            i++
        }
        return out.toString()
    }
}

/** Basic leetspeak: a few letters become the digits they look like. Not readable back ("1" is i or l). */
object Leet {
    private val DIGITS = mapOf('a' to '4', 'b' to '8', 'e' to '3', 'g' to '6', 'i' to '1', 'o' to '0', 's' to '5', 't' to '7', 'z' to '2')

    fun encode(text: String): String = text.map { DIGITS[it.lowercaseChar()] ?: it }.joinToString("")
}

/**
 * Text turned upside down: each character becomes the one that looks like it rotated by half a turn, and
 * the order is reversed. Every mapped character maps back, so the flip reads back exactly; characters
 * with no flipped twin (Cyrillic, Hebrew, emoji) keep their shape and only change places.
 */
object UpsideDown {
    private val FLIP = mapOf(
        'a' to 'ɐ', 'b' to 'q', 'c' to 'ɔ', 'd' to 'p', 'e' to 'ǝ', 'f' to 'ɟ', 'g' to 'ƃ', 'h' to 'ɥ',
        'i' to 'ᴉ', 'j' to 'ɾ', 'k' to 'ʞ', 'm' to 'ɯ', 'n' to 'u', 'p' to 'd', 'q' to 'b', 'r' to 'ɹ',
        't' to 'ʇ', 'u' to 'n', 'v' to 'ʌ', 'w' to 'ʍ', 'y' to 'ʎ',
        'A' to '∀', 'C' to 'Ɔ', 'E' to 'Ǝ', 'F' to 'Ⅎ', 'G' to '⅁', 'J' to 'ſ', 'L' to '⅂', 'M' to 'W',
        'P' to 'Ԁ', 'T' to '⊥', 'U' to '∩', 'V' to 'Λ', 'W' to 'M', 'Y' to '⅄',
        '1' to 'Ɩ', '2' to 'ᄅ', '3' to 'Ɛ', '4' to 'ㄣ', '5' to 'ϛ', '6' to '9', '7' to 'ㄥ', '9' to '6',
        '.' to '˙', ',' to '\'', '\'' to ',', '?' to '¿', '!' to '¡', '(' to ')', ')' to '(',
        '[' to ']', ']' to '[', '{' to '}', '}' to '{', '<' to '>', '>' to '<', '_' to '‾', '&' to '⅋',
    )

    /** The flip back: mapped characters swap in pairs (b and q) or go to their own twin (a and ɐ). */
    private val BACK = FLIP.entries.associate { (from, to) -> to to from }

    fun encode(text: String): String = flip(text, FLIP)

    fun decode(text: String): String = flip(text, BACK)

    /**
     * Each visible character ([Graphemes.split]) through [table], in reverse order. A character made of
     * several code points (an emoji with a skin tone, a flag, a joined emoji, a letter with an accent mark)
     * moves as one piece and keeps its inside order, so it is never broken.
     */
    private fun flip(text: String, table: Map<Char, Char>): String =
        Graphemes.split(text).asReversed().joinToString("") { piece ->
            if (piece.length == 1) (table[piece[0]] ?: piece[0]).toString() else piece
        }

    /** Whether no two characters flip into the same one (the table can be read back). Used by the tests. */
    internal fun isOneToOne() = FLIP.values.toSet().size == FLIP.size && FLIP.all { (from, to) -> BACK[to] == from }
}

/**
 * Each character as its decimal code, separated by spaces (`Hi!` is `72 105 33`): the ASCII code for an
 * ASCII character and the Unicode code point for any other (`я` is `1103`), so every text has an answer.
 * A space is `32` like any character, so the text reads back exactly.
 */
object AsciiCodes {
    fun encode(text: String): String {
        val out = StringBuilder()
        text.codePoints().forEach { point ->
            if (out.isNotEmpty()) out.append(' ')
            out.append(point)
        }
        return out.toString()
    }

    /** Codes back to text; a token that is no code point stays as it is. */
    fun decode(codes: String): String {
        val out = StringBuilder()
        for (token in codes.trim().split(SPACES)) {
            if (token.isEmpty()) continue
            val point = token.toIntOrNull()
            if (point != null && Character.isValidCodePoint(point)) out.appendCodePoint(point) else out.append(token)
        }
        return out.toString()
    }

    private val SPACES = Regex("\\s+")
}

/**
 * The text's UTF-8 bytes in standard Base64 (RFC 4648): the `+` and `/` alphabet, `=` padding, no line
 * breaks. Written out here because minSdk 24 has no `java.util.Base64`, and `android.util.Base64` does
 * not run in the unit tests.
 */
object Base64Text {
    private const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val PAD = '='

    fun encode(text: String): String {
        val bytes = text.toByteArray(Charsets.UTF_8)
        val out = StringBuilder((bytes.size + 2) / 3 * 4)
        for (start in bytes.indices step 3) {
            val count = minOf(3, bytes.size - start)
            var group = 0
            for (i in 0 until 3) group = (group shl 8) or (if (i < count) bytes[start + i].toInt() and 0xFF else 0)
            // 1, 2 or 3 bytes make 2, 3 or 4 characters; the rest of the 4 is padding.
            for (i in 0 until 4) out.append(if (i <= count) ALPHABET[(group shr (18 - 6 * i)) and 0x3F] else PAD)
        }
        return out.toString()
    }

    /**
     * Base64 back to text; spaces and line breaks are skipped and the padding may be left out. Null when
     * it is not Base64, or its bytes are not UTF-8 text.
     */
    fun decode(base64: String): String? {
        val body = base64.filterNot { it.isWhitespace() }
        val clean = body.trimEnd(PAD)
        if (body.length - clean.length > 2 || clean.length % 4 == 1) return null
        val bytes = ByteArrayOutputStream(clean.length * 3 / 4)
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val value = ALPHABET.indexOf(c)
            if (value < 0) return null
            buffer = ((buffer shl 6) or value) and 0x3FFF
            bits += 6
            if (bits >= 8) {
                bits -= 8
                bytes.write((buffer shr bits) and 0xFF)
            }
        }
        return Utf8.decode(bytes.toByteArray())
    }
}

/**
 * The text's UTF-8 bytes as numbers in [radix], [width] digits each, separated by spaces: binary
 * (`Hi` is `01001000 01101001`) and hex in capitals (`Hi!` is `48 69 21`, `я` is `D1 8F`).
 */
class ByteCodes private constructor(private val radix: Int, private val width: Int) {
    fun encode(text: String): String = text.toByteArray(Charsets.UTF_8).joinToString(" ") { byte ->
        Integer.toString(byte.toInt() and 0xFF, radix).uppercase().padStart(width, '0')
    }

    /**
     * Back to text; spaces and line breaks are skipped, and hex digits may be lower case. Null when the
     * digits do not make whole bytes, or the bytes are not UTF-8 text.
     */
    fun decode(codes: String): String? {
        val digits = codes.filterNot { it.isWhitespace() }
        if (digits.length % width != 0 || digits.any { Character.digit(it, radix) < 0 }) return null
        val bytes = ByteArray(digits.length / width) { i ->
            digits.substring(i * width, (i + 1) * width).toInt(radix).toByte()
        }
        return Utf8.decode(bytes)
    }

    companion object {
        val BINARY = ByteCodes(radix = 2, width = 8)
        val HEX = ByteCodes(radix = 16, width = 2)
    }
}

/** Bytes as UTF-8 text, or null when they are not UTF-8 (a broken or cut-off character). */
internal object Utf8 {
    fun decode(bytes: ByteArray): String? = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    } catch (e: CharacterCodingException) {
        null
    }
}

/**
 * Text split into the characters a reader sees, close enough for emoji and accents: a code point joins
 * the one before it when it is a combining mark, a variation selector, a skin-tone modifier, a tag, a
 * zero-width joiner or the code point after one, or the second regional indicator of a flag. Plain Kotlin,
 * so it behaves the same in the tests and on every Android version.
 */
internal object Graphemes {
    private const val ZWJ = 0x200D

    fun split(text: String): List<String> {
        val out = mutableListOf<String>()
        val piece = StringBuilder()
        var afterJoiner = false
        var regionals = 0
        text.codePoints().forEach { p ->
            val joins = piece.isNotEmpty() && (afterJoiner || extends(p) || (isRegional(p) && regionals == 1))
            if (!joins && piece.isNotEmpty()) {
                out += piece.toString()
                piece.setLength(0)
                regionals = 0
            }
            piece.appendCodePoint(p)
            afterJoiner = p == ZWJ
            if (isRegional(p)) regionals++
        }
        if (piece.isNotEmpty()) out += piece.toString()
        return out
    }

    private fun isRegional(p: Int) = p in 0x1F1E6..0x1F1FF

    private fun extends(p: Int): Boolean {
        if (p == ZWJ || p in 0xFE00..0xFE0F || p in 0x1F3FB..0x1F3FF || p in 0xE0020..0xE007F || p in 0xE0100..0xE01EF) {
            return true
        }
        val type = Character.getType(p)
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.ENCLOSING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt()
    }
}
