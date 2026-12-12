package com.github.dm17ryk.smartaikeyboard.translate

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A grayscale picture for [PictureArt] (#217): [values] row by row, 0 black to 1 white, and [alpha] row by
 * row, 0 transparent to 1 opaque (null: the whole picture is opaque). [fixedLevels]: the levels are set
 * already (a drawn emoji, see DrawMe.emojiPicture), so PictureArt does not stretch them.
 */
class Luma(
    val width: Int,
    val height: Int,
    val values: FloatArray,
    val alpha: FloatArray? = null,
    val fixedLevels: Boolean = false,
) {
    init {
        require(width > 0 && height > 0) { "empty picture: ${width}x$height" }
        require(values.size == width * height) { "${values.size} values for ${width}x$height" }
        require(alpha == null || alpha.size == values.size) { "${alpha?.size} alpha values for ${width}x$height" }
    }

    companion object {
        /** A picture from Android's ARGB pixels (row by row): brightness by the Rec. 601 weights. */
        fun fromArgb(pixels: IntArray, width: Int, height: Int): Luma {
            require(pixels.size == width * height) { "${pixels.size} pixels for ${width}x$height" }
            val values = FloatArray(pixels.size)
            val alpha = FloatArray(pixels.size)
            var opaque = true
            for (i in pixels.indices) {
                val p = pixels[i]
                val r = (p shr 16) and 0xFF
                val g = (p shr 8) and 0xFF
                val b = p and 0xFF
                values[i] = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
                val a = (p ushr 24) / 255f
                alpha[i] = a
                if (a < 1f) opaque = false
            }
            return Luma(width, height, values, if (opaque) null else alpha)
        }
    }
}

/**
 * A picture drawn with characters (#217, part 2), offline and exact: each cell of the picture becomes a
 * character by how dark it is.
 *
 * - [Mode.BRAILLE]: each character holds 2×4 dots (U+2800 block), dithered, so gray shows as a share of
 *   dots. Braille characters keep one width in most phone fonts, so it is the default for pictures.
 * - [Mode.CLASSIC]: the ramp [RAMP], from a space (light) to "@" (dark).
 * - [Mode.BLOCKS]: the shades [BLOCKS], from a space to "█".
 *
 * A character cell is about twice as tall as wide, so Classic and Blocks take one row for every two columns
 * of the picture's width; Braille dots are about square, so they keep the picture's own shape. The art is
 * never wider than the width asked for, its rows lose their trailing blanks, and the blank rows above and
 * below it are dropped. Transparent parts are always blank. Invert draws light parts dark, for dark chat
 * backgrounds.
 */
object PictureArt {
    enum class Mode(val label: String) {
        BRAILLE("Braille"),
        CLASSIC("Classic"),
        BLOCKS("Blocks");

        companion object {
            /** Unknown or missing names fall back to [DEFAULT_MODE]. */
            fun byName(name: String?): Mode = entries.firstOrNull { it.name == name } ?: DEFAULT_MODE
        }
    }

    /** The narrowest art the width slider offers, in columns (#236). */
    const val MIN_WIDTH = 12
    /**
     * The widest art the width slider offers, in columns (#300). Rows this wide only stay whole in a code
     * block, which keeps every line and scrolls sideways (Telegram); elsewhere they wrap.
     */
    const val MAX_WIDTH = 256
    /** Up to this width the slider stops at every column (#300): the widths that fit a chat bubble. */
    const val FINE_WIDTH = 40

    /**
     * The widths the slider offers, narrowest first (#300): every column from [MIN_WIDTH] to [FINE_WIDTH],
     * where a phone's chat bubble is (about 30; a Telegram bubble with a large font about 26, #232), then
     * steps of 4 to 64, of 8 to 128 and of 16 to [MAX_WIDTH]. So the slider has about as many stops as the
     * 12-to-60 one before it, and the small widths keep the most room. The widths of the older fixed list
     * (20, 24, 30, 40, 60) are all in it, so the widths people kept stay valid.
     */
    val WIDTHS: List<Int> = buildList {
        addAll(MIN_WIDTH..FINE_WIDTH)
        addAll(FINE_WIDTH + 4..64 step 4)
        addAll(72..128 step 8)
        addAll(144..MAX_WIDTH step 16)
    }
    const val DEFAULT_WIDTH = 30

    /** The width offered nearest to [width] (the narrower of two as near), e.g. for a width kept before #300. */
    fun nearestWidth(width: Int): Int = WIDTHS.minBy { abs(it - width) }
    val DEFAULT_MODE = Mode.BRAILLE

    /** The contrast steps offered, softest first; 1 is the picture as it is (after the levels are stretched). */
    val CONTRASTS = listOf(0.7f, 1f, 1.5f, 2f)
    const val DEFAULT_CONTRAST = 1f

    /** Classic: light to dark. */
    const val RAMP = " .:-=+*#%@"
    /** Blocks: light to dark. */
    const val BLOCKS = " ░▒▓█"
    /** The Braille character without dots: blank, but as wide as the others. */
    const val BRAILLE_BLANK = '⠀'

    /** The most rows art gets: a very tall picture is drawn narrower instead. */
    const val MAX_ROWS = 80
    /** How much taller than wide a character cell is. */
    private const val CELL_ASPECT = 2f
    private const val DOTS_X = 2
    private const val DOTS_Y = 4
    /** Levels closer than this are a flat picture: they are not stretched. */
    private const val FLAT = 0.02f
    /** Pixels at least this opaque count when the levels are stretched. */
    private const val SOLID = 0.5f

    /** A 4×4 Bayer matrix: the order dots are lit in as a cell gets darker. */
    private val BAYER = arrayOf(
        intArrayOf(0, 8, 2, 10),
        intArrayOf(12, 4, 14, 6),
        intArrayOf(3, 11, 1, 9),
        intArrayOf(15, 7, 13, 5),
    )

    data class Options(
        val mode: Mode = DEFAULT_MODE,
        val width: Int = DEFAULT_WIDTH,
        val contrast: Float = DEFAULT_CONTRAST,
        val invert: Boolean = false,
    )

    /** The size of the art in characters: [columns] by [rows]. */
    data class Size(val columns: Int, val rows: Int)

    /** The art for [image], rows joined by "\n"; empty when the picture is blank. */
    fun render(image: Luma, options: Options): String {
        val ink = ink(image, options.contrast, options.invert)
        val size = size(image.width, image.height, options.mode, options.width)
        val rows = when (options.mode) {
            Mode.BRAILLE -> braille(ink, image.width, image.height, size)
            Mode.CLASSIC -> shades(ink, image.width, image.height, size, RAMP)
            Mode.BLOCKS -> shades(ink, image.width, image.height, size, BLOCKS)
        }
        val blank = if (options.mode == Mode.BRAILLE) BRAILLE_BLANK else ' '
        val trimmed = rows.map { row -> row.trimEnd { it == blank } }
        val first = trimmed.indexOfFirst { it.isNotEmpty() }
        if (first < 0) return ""
        val last = trimmed.indexOfLast { it.isNotEmpty() }
        return trimmed.subList(first, last + 1).joinToString("\n")
    }

    /**
     * How many characters a [width]×[height] picture takes at [columns] (at least 1, and never more than
     * [columns]); rows keep the picture's shape, up to [MAX_ROWS].
     */
    fun size(width: Int, height: Int, mode: Mode, columns: Int): Size {
        require(width > 0 && height > 0) { "empty picture: ${width}x$height" }
        var cols = columns.coerceAtLeast(1)
        var rows = rowsFor(width, height, mode, cols)
        if (rows > MAX_ROWS) {
            cols = (cols * MAX_ROWS / rows).coerceIn(1, cols)
            rows = rowsFor(width, height, mode, cols).coerceAtMost(MAX_ROWS)
        }
        return Size(cols, rows)
    }

    private fun rowsFor(width: Int, height: Int, mode: Mode, cols: Int): Int {
        val rows = if (mode == Mode.BRAILLE) {
            // Square dots: the dots' rows follow the picture's shape, four of them to a character.
            val dotRows = (height.toFloat() * cols * DOTS_X / width).roundToInt().coerceAtLeast(1)
            (dotRows + DOTS_Y - 1) / DOTS_Y
        } else {
            (height.toFloat() * cols / (width * CELL_ASPECT)).roundToInt()
        }
        return rows.coerceAtLeast(1)
    }

    /** The Classic character for [ink] (0 none to 1 full). */
    fun classicChar(ink: Float): Char = shade(RAMP, ink)

    /** The Blocks character for [ink] (0 none to 1 full). */
    fun blockChar(ink: Float): Char = shade(BLOCKS, ink)

    /** The Braille character with the dots of [bits] (see [brailleBit]). */
    fun brailleChar(bits: Int): Char = (BRAILLE_BLANK.code + (bits and 0xFF)).toChar()

    /** The bit of the dot at column [dx] (0 or 1) and row [dy] (0 to 3) of a Braille character (dots 1 to 8). */
    fun brailleBit(dx: Int, dy: Int): Int = when {
        dy == 3 -> if (dx == 0) 0x40 else 0x80
        dx == 0 -> 1 shl dy
        else -> 1 shl (dy + 3)
    }

    /** Whether a Braille dot at ([x], [y]) of the dot grid is drawn for [ink]: ordered dithering. */
    fun dot(ink: Float, x: Int, y: Int): Boolean = ink > (BAYER[y and 3][x and 3] + 0.5f) / 16f

    /**
     * The art in a code block (```), on lines of its own: chat apps show it in a monospace font. No
     * language (#300): Telegram reads the text between the opening fence and the line's end as one, so the
     * art always starts on the next line. Telegram makes the fences a code block when the message is sent
     * from its field, and its expanded editor turns them into a Code block that keeps every line whole.
     */
    fun codeBlock(art: String): String = "```\n$art\n```"

    /**
     * What goes into the field for [art]: in a code block if [codeBlock], and on a line of its own when the
     * field has text before the cursor ([before]), so the first row lines up with the others. Text after
     * the cursor ([after]) starts on a new line, so it doesn't join the last row or the closing fence.
     */
    fun forField(art: String, codeBlock: Boolean, before: String, after: String = ""): String {
        val body = if (codeBlock) codeBlock(art) else art
        val lead = if (before.isEmpty() || before.endsWith('\n')) "" else "\n"
        val tail = if (after.isEmpty() || after.startsWith('\n')) "" else "\n"
        return lead + body + tail
    }

    private fun shade(chars: String, ink: Float): Char =
        chars[(ink.coerceIn(0f, 1f) * (chars.length - 1)).roundToInt()]

    /**
     * How much ink each pixel takes: the levels stretched (unless the picture's are fixed), the contrast
     * applied, transparent parts none.
     */
    private fun ink(image: Luma, contrast: Float, invert: Boolean): FloatArray {
        val values = image.values
        val alpha = image.alpha
        var lo = 1f
        var hi = 0f
        for (i in values.indices) {
            if (alpha != null && alpha[i] < SOLID) continue
            lo = minOf(lo, values[i])
            hi = maxOf(hi, values[i])
        }
        val stretch = !image.fixedLevels && hi - lo > FLAT
        return FloatArray(values.size) { i ->
            var v = values[i]
            if (stretch) v = (v - lo) / (hi - lo)
            v = ((v - 0.5f) * contrast + 0.5f).coerceIn(0f, 1f)
            val dark = if (invert) v else 1f - v
            dark * (alpha?.get(i) ?: 1f)
        }
    }

    /** [ink] (a [w]×[h] grid) averaged into [outW]×[outH] cells: each cell is the mean of the pixels under it. */
    private fun resample(ink: FloatArray, w: Int, h: Int, outW: Int, outH: Int): FloatArray {
        val out = FloatArray(outW * outH)
        for (oy in 0 until outH) {
            val y0 = (oy.toLong() * h / outH).toInt()
            val y1 = maxOf(y0 + 1, ((oy + 1).toLong() * h / outH).toInt()).coerceAtMost(h)
            for (ox in 0 until outW) {
                val x0 = (ox.toLong() * w / outW).toInt()
                val x1 = maxOf(x0 + 1, ((ox + 1).toLong() * w / outW).toInt()).coerceAtMost(w)
                var sum = 0f
                for (y in y0 until y1) for (x in x0 until x1) sum += ink[y * w + x]
                out[oy * outW + ox] = sum / ((y1 - y0) * (x1 - x0))
            }
        }
        return out
    }

    private fun shades(ink: FloatArray, w: Int, h: Int, size: Size, chars: String): List<String> {
        val cells = resample(ink, w, h, size.columns, size.rows)
        return List(size.rows) { r ->
            buildString(size.columns) { for (c in 0 until size.columns) append(shade(chars, cells[r * size.columns + c])) }
        }
    }

    private fun braille(ink: FloatArray, w: Int, h: Int, size: Size): List<String> {
        val dotsW = size.columns * DOTS_X
        // The dots' own rows, as in rowsFor(); the last character row may have dots under the picture.
        val dotsH = (h.toFloat() * dotsW / w).roundToInt().coerceIn(1, size.rows * DOTS_Y)
        val dots = resample(ink, w, h, dotsW, dotsH)
        return List(size.rows) { r ->
            buildString(size.columns) {
                for (c in 0 until size.columns) {
                    var bits = 0
                    for (dy in 0 until DOTS_Y) for (dx in 0 until DOTS_X) {
                        val x = c * DOTS_X + dx
                        val y = r * DOTS_Y + dy
                        if (y < dotsH && dot(dots[y * dotsW + x], x, y)) bits = bits or brailleBit(dx, dy)
                    }
                    append(brailleChar(bits))
                }
            }
        }
    }
}
