package com.github.dm17ryk.smartaikeyboard.ui.theme

/** Gallery sections of the backgrounds. */
enum class BackdropGroup(val title: String) {
    NONE("None"),
    MATERIALS("Materials"),
    MOODS("Moods"),
    PHOTO("Your photo"),
}

/**
 * What is drawn behind the keys (#163). [NONE] leaves the theme's deck or the chosen case; [PHOTO]
 * is the user's own picture (see BackdropPhoto); every other entry is drawn by us in code by its
 * [painter], the same way every time, and rendered once at the keyboard's size. Each one comes with
 * matching key colors (see [BackdropKeys]): [accent] colors Enter, and [highlights] are the
 * brightest colors its fine details reach (stars, sparks), so those colors stay readable too.
 * Stored by name: never rename an entry.
 */
enum class Backdrop(
    val title: String,
    val group: BackdropGroup,
    internal val painter: BackdropPainter?,
    val accent: Int = 0,
    internal val highlights: IntArray = IntArray(0),
) {
    NONE("Plain", BackdropGroup.NONE, null),

    LIGHT_OAK("Light oak", BackdropGroup.MATERIALS,
        Materials.wood(0xFFDDB784.toInt(), 0xFFBF9159.toInt(), 0xFF7E5428.toInt(), 1), 0xFF2F6B3A.toInt()),
    WALNUT("Walnut", BackdropGroup.MATERIALS,
        Materials.wood(0xFF8A5634.toInt(), 0xFF5E3720.toInt(), 0xFF2E190C.toInt(), 2), 0xFFC9A227.toInt()),
    EBONY("Ebony", BackdropGroup.MATERIALS,
        Materials.wood(0xFF3A2E27.toInt(), 0xFF221A15.toInt(), 0xFF0C0806.toInt(), 3), 0xFFB08D57.toInt()),
    CARBON("Carbon fibre", BackdropGroup.MATERIALS, Materials.CARBON, 0xFFE11D48.toInt()),
    BRUSHED_STEEL("Brushed steel", BackdropGroup.MATERIALS,
        Materials.brushed(0xFF9EA4AB.toInt(), 0.13f, 0.14f, 4), 0xFF1D4ED8.toInt()),
    ANODIZED_BLUE("Anodized blue", BackdropGroup.MATERIALS,
        Materials.brushed(0xFF1E4F8F.toInt(), 0.08f, 0.1f, 5), 0xFFF59E0B.toInt()),
    ANODIZED_ROSE("Anodized rose", BackdropGroup.MATERIALS,
        Materials.brushed(0xFFB9707C.toInt(), 0.1f, 0.1f, 6), 0xFF6D28D9.toInt()),
    LEATHER("Cognac leather", BackdropGroup.MATERIALS,
        Materials.leather(0xFF9A5530.toInt(), 0xFF5A2C14.toInt(), 7), 0xFFD9B26A.toInt()),
    FELT("Green felt", BackdropGroup.MATERIALS, Materials.felt(0xFF1F5C40.toInt(), 8), 0xFFE7C35A.toInt()),
    MARBLE("White marble", BackdropGroup.MATERIALS, Materials.MARBLE, 0xFF0F766E.toInt()),
    CONCRETE("Concrete", BackdropGroup.MATERIALS, Materials.CONCRETE, 0xFFEA580C.toInt()),
    PAPER("Paper", BackdropGroup.MATERIALS, Materials.PAPER, 0xFFB91C1C.toInt()),

    DUSK("Dusk", BackdropGroup.MOODS, Moods.gradient(
        intArrayOf(0xFF16163F.toInt(), 0xFF4A2468.toInt(), 0xFF9C3A72.toInt(), 0xFFD9665C.toInt()), 0.45f, false, 11),
        0xFFF59E0B.toInt()),
    LAGOON("Lagoon", BackdropGroup.MOODS, Moods.gradient(
        intArrayOf(0xFF062A3A.toInt(), 0xFF0B5E6B.toInt(), 0xFF17958E.toInt(), 0xFF56C6A9.toInt()), 0.35f, true, 12),
        0xFFFDE68A.toInt()),
    EMBER("Ember", BackdropGroup.MOODS, Moods.EMBER, 0xFFFBBF24.toInt(), intArrayOf(0xFFE0601C.toInt())),
    AURORA("Aurora", BackdropGroup.MOODS, Moods.AURORA, 0xFF34D399.toInt(), intArrayOf(0xFF7CFFC8.toInt(), 0xFFFFFFFF.toInt())),
    STARRY_NIGHT("Starry night", BackdropGroup.MOODS, Moods.STARRY_NIGHT, 0xFF6366F1.toInt(), intArrayOf(0xFFFFFFFF.toInt())),
    SUNSET("Sunset", BackdropGroup.MOODS, Moods.SUNSET, 0xFFF97316.toInt(), intArrayOf(0xFFFFE6B0.toInt())),
    OCEAN("Ocean", BackdropGroup.MOODS, Moods.OCEAN, 0xFF22D3EE.toInt(), intArrayOf(0xFFA6E6F2.toInt())),
    BOKEH("City lights", BackdropGroup.MOODS, Moods.BOKEH, 0xFFF472B6.toInt(), intArrayOf(0xFFFFFFFF.toInt())),
    NEON_GRID("Neon grid", BackdropGroup.MOODS, Moods.NEON_GRID, 0xFFFF2BD6.toInt(), intArrayOf(0xFFFFE08A.toInt(), 0xFFFF9BEF.toInt())),
    PASTEL("Pastel", BackdropGroup.MOODS, Moods.PASTEL, 0xFF7C3AED.toInt()),

    PHOTO("Your photo", BackdropGroup.PHOTO, null);

    /** Drawn by us in code (not [NONE] or [PHOTO]). */
    val builtIn: Boolean get() = painter != null

    /**
     * The background as [w] x [h] ARGB pixels, row by row. The same size always gives the same
     * pixels. Only for [builtIn] backgrounds.
     */
    fun render(w: Int, h: Int): IntArray {
        val p = requireNotNull(painter) { "$name is not drawn in code" }
        val out = IntArray(w * h)
        val aspect = w.toFloat() / h
        for (py in 0 until h) {
            val y = (py + 0.5f) / h
            val row = py * w
            for (px in 0 until w) out[row + px] = p.at((px + 0.5f) / h, y, aspect)
        }
        return out
    }

    companion object {
        fun byName(name: String?): Backdrop = entries.firstOrNull { it.name == name } ?: NONE

        /** The backgrounds drawn in code, in gallery order. */
        val BUILT_IN: List<Backdrop> = entries.filter { it.builtIn }
    }
}
