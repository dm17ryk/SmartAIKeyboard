package com.github.dm17ryk.smartaikeyboard.translate

import java.io.IOException
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * The FIGlet fonts shipped in assets/figlet (#217), each read once, on first use. The keyboard [install]s
 * a loader that opens the app's assets; the unit tests install one that reads app/src/main/assets.
 */
object FigletFonts {
    /** The assets folder of the fonts: assets/figlet/<name>.flf. */
    const val DIR = "figlet"

    @Volatile
    private var loader: ((String) -> String?)? = null
    private val fonts = ConcurrentHashMap<String, FigFont>()

    /** Where the font files come from: [load] gets a path such as "figlet/standard.flf" and gives its text. */
    fun install(load: (String) -> String?) {
        loader = load
        fonts.clear()
    }

    /**
     * The font [name] ("standard"), or null when no loader is installed or the file cannot be read. The
     * shipped files are checked by the unit tests, so a font that will not parse is a broken install.
     */
    fun font(name: String): FigFont? {
        fonts[name]?.let { return it }
        val load = loader ?: return null
        val text = try {
            load("$DIR/$name.flf")
        } catch (e: IOException) {
            null
        } ?: return null
        val font = try {
            FigFont.parse(text)
        } catch (e: IllegalArgumentException) {
            return null
        }
        return fonts.putIfAbsent(name, font) ?: font
    }
}

/**
 * Text as a FIGlet banner (#217): big letters drawn with characters, never wider than [MAX_WIDTH] columns.
 *
 * - Too wide a text is wrapped at spaces into several banners, one under the other with a blank line
 *   between them; a word wider than the limit is broken between letters. A line break in the text starts
 *   a new banner too.
 * - A letter the font lacks is drawn in Latin when it has a Latin spelling: Cyrillic is transliterated
 *   ([CyrillicLatin]), an accented letter loses its accent ("ő" → "o"), and typographic quotes and
 *   dashes become the plain ones. Anything else (Hebrew, emoji)
 *   is left out, as FIGlet itself does, so the rest of the text still makes a clean banner.
 * - Hardblanks become spaces, trailing spaces are cut from every row, and the blank rows above and below
 *   a banner are dropped.
 */
object Figlet {
    /** The widest a banner gets, in columns: what fits a phone's message field (the width chooser comes later). */
    const val MAX_WIDTH = 30

    private const val SPACE = 32

    /** [text] in the shipped font [fontName], or [text] as it is when the font is not there. */
    fun banner(text: String, fontName: String, maxWidth: Int = MAX_WIDTH): String {
        val font = FigletFonts.font(fontName) ?: return text
        return banner(text, font, maxWidth)
    }

    /** [text] in [font], wrapped to [maxWidth] columns; empty when nothing in it can be drawn. */
    fun banner(text: String, font: FigFont, maxWidth: Int = MAX_WIDTH): String =
        text.split('\n')
            .flatMap { paragraph -> wrap(words(paragraph, font), font, maxWidth) }
            .map { block(font.render(it), font.hardblank) }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n")

    /** The words of [text] as code points the font draws, after the Latin spellings; empty words dropped. */
    private fun words(text: String, font: FigFont): List<List<Int>> =
        drawable(text, font).split(' ').filter { it.isNotEmpty() }.map { it.codePoints().toArray().toList() }

    /** [text] with every gap a single space and every character one the font draws, or its Latin spelling. */
    private fun drawable(text: String, font: FigFont): String {
        val out = StringBuilder()
        var i = 0
        while (i < text.length) {
            val point = text.codePointAt(i)
            val size = Character.charCount(point)
            when {
                Character.isWhitespace(point) -> out.append(' ')
                font.has(point) -> out.appendCodePoint(point)
                else -> {
                    val latin = CyrillicLatin.spellAt(text, i) ?: plain(point)
                    latin.codePoints().forEach { if (font.has(it)) out.appendCodePoint(it) }
                }
            }
            i += size
        }
        return out.toString()
    }

    /**
     * The plain ASCII form of a character the font lacks: typographic quotes, dashes and the ellipsis as
     * the keys type them, a letter without its accents ("ő" → "o"); empty when there is none.
     */
    private fun plain(point: Int): String {
        PUNCTUATION[point]?.let { return it }
        val char = String(Character.toChars(point))
        val bare = Normalizer.normalize(char, Normalizer.Form.NFD)
            .filter { Character.getType(it) != Character.NON_SPACING_MARK.toInt() }
        return if (bare != char) bare else ""
    }

    private val PUNCTUATION = mapOf(
        0x2018 to "'", 0x2019 to "'", 0x201C to "\"", 0x201D to "\"", 0x00AB to "\"", 0x00BB to "\"",
        0x2013 to "-", 0x2014 to "-", 0x2026 to "...",
    )

    /**
     * The lines of one paragraph: as many whole words on a line as fit in [maxWidth]; a word that fits no
     * line alone is broken between letters, and its last piece takes the next words after it.
     */
    private fun wrap(words: List<List<Int>>, font: FigFont, maxWidth: Int): List<List<Int>> {
        val lines = mutableListOf<List<Int>>()
        var line = emptyList<Int>()
        for (word in words) {
            val joined = if (line.isEmpty()) word else line + SPACE + word
            if (fits(joined, font, maxWidth)) {
                line = joined
                continue
            }
            if (line.isNotEmpty()) lines += line
            line = emptyList()
            if (fits(word, font, maxWidth)) {
                line = word
                continue
            }
            for (point in word) {
                val longer = line + point
                if (line.isEmpty() || fits(longer, font, maxWidth)) {
                    // A single character wider than the limit still goes on a line of its own.
                    line = longer
                } else {
                    lines += line
                    line = listOf(point)
                }
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    private fun fits(points: List<Int>, font: FigFont, maxWidth: Int) = width(font.render(points)) <= maxWidth

    private fun width(rows: List<String>) = rows.maxOfOrNull { it.trimEnd().length } ?: 0

    /** One banner: hardblanks as spaces, no trailing spaces, no blank rows above or below. */
    private fun block(rows: List<String>, hardblank: Char): String {
        val clean = rows.map { it.replace(hardblank, ' ').trimEnd() }
        val first = clean.indexOfFirst { it.isNotEmpty() }
        if (first < 0) return ""
        val last = clean.indexOfLast { it.isNotEmpty() }
        return clean.subList(first, last + 1).joinToString("\n")
    }
}
