package com.github.dm17ryk.smartaikeyboard.translate

/**
 * A FIGlet font (`.flf`, the "flf2a" format of figfont.txt in the FIGlet 2.2.5 distribution), read by our
 * own code so no GPL library comes in (#217). A FIGfont is plain text: a header line, comment lines, the
 * 95 printable ASCII characters and the 7 German ones (Ä Ö Ü ä ö ü ß), then any number of characters
 * tagged with their code. Each character is [height] rows; each row ends with an endmark (`@`, `@@` on
 * the last row). [hardblank] is a space that is never squeezed away, shown as a space in the output.
 *
 * [render] puts characters side by side the way FIGlet does: full width, kerning (moved together until
 * they touch) or smushing (moved one column further, where the touching characters merge), with the
 * universal rule or the controlled rules the font asks for. It follows FIGlet 2.2.5's own code (figlet.c,
 * `smushamt` and `smushem`), left to right only; no shipped font is written right to left.
 */
class FigFont private constructor(
    val hardblank: Char,
    val height: Int,
    val baseline: Int,
    /** The horizontal layout: [KERNING], [SMUSHING] with rule bits, or neither for full width. */
    val layout: Int,
    private val glyphs: Map<Int, List<String>>,
) {
    /** Whether the font draws [codePoint]. */
    fun has(codePoint: Int) = codePoint in glyphs

    /** The rows of [codePoint] as the font has them (hardblanks kept), or null when it has no such character. */
    fun glyph(codePoint: Int): List<String>? = glyphs[codePoint]

    /** Every character the font draws. */
    val codePoints: Set<Int> get() = glyphs.keys

    /**
     * [codePoints] as one line of big letters: [height] rows of the same width, hardblanks kept, no
     * wrapping. A character the font lacks is left out, as FIGlet draws it with an empty glyph.
     */
    fun render(codePoints: List<Int>): List<String> {
        val rows = List(height) { StringBuilder() }
        var currentWidth = 0
        for (point in codePoints) {
            val glyph = glyphs[point] ?: continue
            val previousWidth = currentWidth
            currentWidth = glyph[0].length
            val amount = overlap(rows, glyph, previousWidth, currentWidth)
            val lineLength = rows[0].length
            for (r in 0 until height) {
                val row = rows[r]
                val part = glyph[r]
                for (k in 0 until amount) {
                    // FIGlet writes the first columns of a line onto column 0; past the end it changes nothing.
                    val column = maxOf(0, lineLength - amount + k)
                    if (column >= row.length) continue
                    smush(row[column], part[k], previousWidth, currentWidth)?.let { row.setCharAt(column, it) }
                }
                row.append(part, amount, part.length)
            }
        }
        return rows.map { it.toString() }
    }

    /** [render] of a text, code point by code point. */
    fun render(text: String): List<String> = render(text.codePoints().toArray().toList())

    /**
     * How many columns the next character moves left over the line (FIGlet's `smushamt`): on each row,
     * the blank columns between the line's last mark and the character's first one, plus one when those
     * two marks smush; the smallest over the rows, and never more than the character is wide.
     */
    private fun overlap(rows: List<StringBuilder>, glyph: List<String>, previousWidth: Int, currentWidth: Int): Int {
        if (layout and (KERNING or SMUSHING) == 0) return 0
        var most = currentWidth
        for (r in 0 until height) {
            val line = rows[r]
            var lineEnd = line.length
            var left: Char
            while (true) {
                left = if (lineEnd < line.length) line[lineEnd] else NONE
                if (lineEnd > 0 && (left == NONE || left == ' ')) lineEnd-- else break
            }
            val part = glyph[r]
            var start = 0
            while (start < part.length && part[start] == ' ') start++
            val right = if (start < part.length) part[start] else NONE
            var amount = start + line.length - 1 - lineEnd
            if (left == NONE || left == ' ') {
                amount++
            } else if (right != NONE && smush(left, right, previousWidth, currentWidth) != null) {
                amount++
            }
            if (amount < most) most = amount
        }
        return most
    }

    /** The character two touching characters merge into (FIGlet's `smushem`), or null when they do not merge. */
    private fun smush(left: Char, right: Char, previousWidth: Int, currentWidth: Int): Char? {
        if (left == ' ') return right
        if (right == ' ') return left
        // A character one column wide (or less) never overlaps.
        if (previousWidth < 2 || currentWidth < 2) return null
        if (layout and SMUSHING == 0) return null
        if (layout and RULES == 0) {
            // Universal smushing: the later character wins, but a visible character beats a hardblank.
            if (left == hardblank) return right
            if (right == hardblank) return left
            return right
        }
        if (layout and RULE_HARDBLANK != 0 && left == hardblank && right == hardblank) return left
        if (left == hardblank || right == hardblank) return null
        if (layout and RULE_EQUAL != 0 && left == right) return left
        if (layout and RULE_UNDERSCORE != 0) {
            if (left == '_' && right in "|/\\[]{}()<>") return right
            if (right == '_' && left in "|/\\[]{}()<>") return left
        }
        if (layout and RULE_HIERARCHY != 0) hierarchy(left, right)?.let { return it }
        if (layout and RULE_PAIR != 0) {
            val pair = "$left$right"
            if (pair in PAIRS) return '|'
        }
        if (layout and RULE_BIG_X != 0) {
            if (left == '/' && right == '\\') return '|'
            if (left == '\\' && right == '/') return 'Y'
            if (left == '>' && right == '<') return 'X'
        }
        return null
    }

    /** Of two characters from different classes of `| /\ [] {} () <>`, the one from the later class. */
    private fun hierarchy(left: Char, right: Char): Char? {
        for (i in CLASSES.indices) {
            val later = CLASSES.drop(i + 1).joinToString("")
            if (left in CLASSES[i] && right in later) return right
            if (right in CLASSES[i] && left in later) return left
        }
        return null
    }

    companion object {
        /** Characters move together until they touch. */
        const val KERNING = 64

        /** Characters move one column further, and the touching characters merge. */
        const val SMUSHING = 128

        const val RULE_EQUAL = 1
        const val RULE_UNDERSCORE = 2
        const val RULE_HIERARCHY = 4
        const val RULE_PAIR = 8
        const val RULE_BIG_X = 16
        const val RULE_HARDBLANK = 32
        private const val RULES = 63

        /** The 7 German characters every FIGfont has after the ASCII ones: Ä Ö Ü ä ö ü ß. */
        val DEUTSCH = listOf(196, 214, 220, 228, 246, 252, 223)

        private const val NONE = '\u0000'
        private val CLASSES = listOf("|", "/\\", "[]", "{}", "()", "<>")
        private val PAIRS = setOf("[]", "][", "{}", "}{", "()", ")(")
        private val SPACES = Regex("\\s+")

        /**
         * Reads a FIGfont. The required characters may end early, as FIGlet allows; a code tag that is not
         * a number ends the tagged ones. Rows of one character are padded to the same width.
         *
         * @throws IllegalArgumentException when [text] is not a FIGfont.
         */
        fun parse(text: String): FigFont {
            val lines = text.split('\n').map { it.removeSuffix("\r") }
            val header = lines.firstOrNull()?.trim()?.split(SPACES) ?: emptyList()
            val signature = header.firstOrNull() ?: ""
            require(signature.startsWith("flf2a") && signature.length > 5) { "not a FIGfont: no flf2a signature" }
            val numbers = header.drop(1).map { it.toIntOrNull() ?: throw IllegalArgumentException("bad FIGfont header: $it") }
            require(numbers.size >= 5) { "FIGfont header is too short" }
            val height = numbers[0]
            require(height in 1..MAX_HEIGHT) { "bad FIGfont height $height" }
            val oldLayout = numbers[3]
            val comments = numbers[4]
            val layout = numbers.getOrNull(6) ?: when {
                oldLayout < 0 -> 0
                oldLayout == 0 -> KERNING
                else -> (oldLayout and RULES) or SMUSHING
            }

            val glyphs = HashMap<Int, List<String>>()
            var at = 1 + comments
            fun readGlyph(): List<String>? {
                if (at + height > lines.size) return null
                val rows = (0 until height).map { strip(lines[at + it]) }
                at += height
                val width = rows.maxOf { it.length }
                return rows.map { it.padEnd(width) }
            }
            for (code in (32..126) + DEUTSCH) {
                glyphs[code] = readGlyph() ?: break
            }
            while (at < lines.size) {
                val tag = lines[at].trim()
                if (tag.isEmpty()) {
                    at++
                    continue
                }
                val code = codeOf(tag.split(SPACES).first()) ?: break
                at++
                val glyph = readGlyph() ?: break
                if (code != -1L && code in Int.MIN_VALUE..Int.MAX_VALUE) glyphs[code.toInt()] = glyph
            }
            require(32 in glyphs) { "FIGfont has no characters" }
            return FigFont(signature[5], height, numbers[1], layout, glyphs)
        }

        /** A row without its trailing spaces and endmarks (the last character, repeated). */
        private fun strip(line: String): String {
            val trimmed = line.trimEnd()
            if (trimmed.isEmpty()) return trimmed
            return trimmed.trimEnd(trimmed.last())
        }

        /** A code tag as C reads it: decimal, `0x` hex or `0` octal, with an optional minus. */
        private fun codeOf(token: String): Long? {
            val negative = token.startsWith('-')
            val digits = token.removePrefix("-").removePrefix("+")
            val value = when {
                digits.startsWith("0x", ignoreCase = true) -> digits.substring(2).toLongOrNull(16)
                digits.length > 1 && digits.startsWith('0') -> digits.substring(1).toLongOrNull(8)
                else -> digits.toLongOrNull()
            } ?: return null
            return if (negative) -value else value
        }

        private const val MAX_HEIGHT = 64
    }
}
