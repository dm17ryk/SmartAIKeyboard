package com.github.dm17ryk.smartaikeyboard.ui.theme

/** Colors of one kind of key: the top surface, the side (skirt) under it and the legend. */
data class KeyPalette(val top: Int, val side: Int, val legend: Int)

/**
 * Colors of the whole keyboard. Pure data (ARGB ints), no Android types, so it can be tested on the JVM.
 *
 * - [letter]: letters, digits and the space bar.
 * - [function]: Shift, Delete, mode switches and other function keys.
 * - [accent]: Enter.
 */
data class KeyboardTheme(
    val id: String,
    val name: String,
    val dark: Boolean,
    val deck: Int,
    val letter: KeyPalette,
    val function: KeyPalette,
    val accent: KeyPalette,
    /** Long-press symbol shown in the corner of a letter key. */
    val hint: Int,
    /** Suggestion strip text; the strip itself is drawn on [deck]. */
    val stripText: Int,
    val popup: Int,
    val popupText: Int,
)

/** Built-in themes. Colors are our own; every legend keeps at least 4.5:1 contrast (see KeyboardThemeTest). */
object Themes {
    val PAPER = KeyboardTheme(
        id = "paper", name = "Paper", dark = false,
        deck = 0xFFE6E2DA.toInt(),
        letter = KeyPalette(0xFFFBFAF7.toInt(), 0xFFC9C3B8.toInt(), 0xFF1F1D1A.toInt()),
        function = KeyPalette(0xFFD3CEC4.toInt(), 0xFFA9A296.toInt(), 0xFF1F1D1A.toInt()),
        accent = KeyPalette(0xFFC2410C.toInt(), 0xFF8A2E08.toInt(), 0xFFFFFFFF.toInt()),
        hint = 0xFF6B655B.toInt(), stripText = 0xFF1F1D1A.toInt(),
        popup = 0xFFFFFFFF.toInt(), popupText = 0xFF1F1D1A.toInt(),
    )

    val GRAPHITE = KeyboardTheme(
        id = "graphite", name = "Graphite", dark = true,
        deck = 0xFF1A1A19.toInt(),
        letter = KeyPalette(0xFF3A3A37.toInt(), 0xFF232321.toInt(), 0xFFF1EFE9.toInt()),
        function = KeyPalette(0xFF2B2B29.toInt(), 0xFF161615.toInt(), 0xFFE4E1D9.toInt()),
        accent = KeyPalette(0xFFC2410C.toInt(), 0xFF7C2D12.toInt(), 0xFFFFFFFF.toInt()),
        hint = 0xFFC4C0B6.toInt(), stripText = 0xFFF1EFE9.toInt(),
        popup = 0xFF4A4A46.toInt(), popupText = 0xFFFFFFFF.toInt(),
    )

    val CARBON = KeyboardTheme(
        id = "carbon", name = "Carbon", dark = true,
        deck = 0xFF000000.toInt(),
        letter = KeyPalette(0xFF1C1C1C.toInt(), 0xFF0A0A0A.toInt(), 0xFFF5F5F5.toInt()),
        function = KeyPalette(0xFF141414.toInt(), 0xFF050505.toInt(), 0xFFD8D8D8.toInt()),
        accent = KeyPalette(0xFF1D4ED8.toInt(), 0xFF1E3A8A.toInt(), 0xFFFFFFFF.toInt()),
        hint = 0xFFA3A3A3.toInt(), stripText = 0xFFF5F5F5.toInt(),
        popup = 0xFF2A2A2A.toInt(), popupText = 0xFFFFFFFF.toInt(),
    )

    val SAGE = KeyboardTheme(
        id = "sage", name = "Sage", dark = false,
        deck = 0xFFDCE3DA.toInt(),
        letter = KeyPalette(0xFFF6F8F4.toInt(), 0xFFB8C4B4.toInt(), 0xFF1E2A1F.toInt()),
        function = KeyPalette(0xFFC4D0C0.toInt(), 0xFF9AAA95.toInt(), 0xFF1E2A1F.toInt()),
        accent = KeyPalette(0xFF2F6B3A.toInt(), 0xFF1F4A28.toInt(), 0xFFFFFFFF.toInt()),
        hint = 0xFF56655A.toInt(), stripText = 0xFF1E2A1F.toInt(),
        popup = 0xFFFFFFFF.toInt(), popupText = 0xFF1E2A1F.toInt(),
    )

    val OCEAN = KeyboardTheme(
        id = "ocean", name = "Ocean", dark = true,
        deck = 0xFF0F1B2A.toInt(),
        letter = KeyPalette(0xFF22344A.toInt(), 0xFF121F2E.toInt(), 0xFFEAF2FB.toInt()),
        function = KeyPalette(0xFF1A2A3D.toInt(), 0xFF0C1724.toInt(), 0xFFCFE0F2.toInt()),
        accent = KeyPalette(0xFF38BDF8.toInt(), 0xFF0369A1.toInt(), 0xFF062033.toInt()),
        hint = 0xFFA9C0D6.toInt(), stripText = 0xFFEAF2FB.toInt(),
        popup = 0xFF2C4560.toInt(), popupText = 0xFFFFFFFF.toInt(),
    )

    val RETRO = KeyboardTheme(
        id = "retro", name = "Retro", dark = false,
        deck = 0xFFCFC6B4.toInt(),
        letter = KeyPalette(0xFFEDE6D6.toInt(), 0xFFB8AD97.toInt(), 0xFF2B2620.toInt()),
        function = KeyPalette(0xFF6F695D.toInt(), 0xFF4E493F.toInt(), 0xFFF4EFE4.toInt()),
        accent = KeyPalette(0xFFB23A2E.toInt(), 0xFF7E271F.toInt(), 0xFFFFFFFF.toInt()),
        hint = 0xFF645B4C.toInt(), stripText = 0xFF2B2620.toInt(),
        popup = 0xFFF7F2E7.toInt(), popupText = 0xFF2B2620.toInt(),
    )

    val ALL: List<KeyboardTheme> = listOf(PAPER, GRAPHITE, CARBON, SAGE, OCEAN, RETRO)

    fun byId(id: String?): KeyboardTheme = ALL.firstOrNull { it.id == id } ?: GRAPHITE
}
