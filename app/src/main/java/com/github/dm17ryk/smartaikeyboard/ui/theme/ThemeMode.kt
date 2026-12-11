package com.github.dm17ryk.smartaikeyboard.ui.theme

/**
 * Light or dark look of the keyboard (#46). [SYSTEM] follows the phone's dark mode; [AMOLED] is the
 * dark look with a pure black background, for OLED screens.
 */
enum class ThemeMode(val title: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
    AMOLED("AMOLED");

    /** Whether this mode wants the dark look while the phone's dark mode is [systemNight]. */
    fun night(systemNight: Boolean): Boolean = when (this) {
        SYSTEM -> systemNight
        LIGHT -> false
        DARK, AMOLED -> true
    }

    companion object {
        fun byName(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: SYSTEM
    }
}

/**
 * What the [ThemeMode] does to a theme. Pure: no Android types, so it is tested on the JVM.
 *
 * Most themes are one fixed look and keep it in every mode. The mode switches only:
 * - the themes in [PAIRS], each the light or dark side of one design: the side the mode asks for is shown;
 * - Material You, which [DynamicTheme] builds light or dark for the mode's [ThemeMode.night];
 * - with [ThemeMode.AMOLED], any dark theme (after the switch above): see [amoled].
 */
object ThemeModes {
    /** Light and dark sides of one design, by theme id: light first. */
    val PAIRS: List<Pair<String, String>> = listOf(
        "paper" to "graphite",
        "snow" to "ink",
        "cloud" to "midnight",
        "ivory_brass" to "slate_bronze",
    )

    /** How much darker AMOLED draws a key with a light legend: halfway to black. */
    const val AMOLED_KEY_DARKEN = 0.5f

    private const val BLACK = 0xFF000000.toInt()

    /**
     * The mode for a style saved before modes existed, with theme id [themeId], that draws that theme
     * exactly as before: the dark side of a pair is kept by [ThemeMode.DARK], the light side by
     * [ThemeMode.LIGHT]. Material You already followed the phone and other themes do not change, so
     * they get [ThemeMode.SYSTEM], as does a new install (no saved theme, [themeId] null).
     */
    fun keepingLook(themeId: String?): ThemeMode = when {
        PAIRS.any { it.second == themeId } -> ThemeMode.DARK
        PAIRS.any { it.first == themeId } -> ThemeMode.LIGHT
        else -> ThemeMode.SYSTEM
    }

    /** The theme shown for the chosen [theme] in [mode] while the phone's dark mode is [systemNight]. */
    fun resolve(theme: KeyboardTheme, mode: ThemeMode, systemNight: Boolean): KeyboardTheme {
        val shown = variant(theme, mode.night(systemNight))
        return if (mode == ThemeMode.AMOLED) amoled(shown) else shown
    }

    /** The [night] side of [theme] if it is one side of a pair (see [PAIRS]); otherwise [theme] itself. */
    fun variant(theme: KeyboardTheme, night: Boolean): KeyboardTheme {
        if (theme.dark == night) return theme
        val other = PAIRS.firstNotNullOfOrNull { (light, dark) ->
            when (theme.id) { light -> dark; dark -> light; else -> null }
        } ?: return theme
        return Themes.ALL.firstOrNull { it.id == other } ?: theme
    }

    /**
     * [theme] for an OLED screen: the background pure black, and every letter and function key whose
     * legend is lighter than the key darkened by [AMOLED_KEY_DARKEN], so the legends stand out more,
     * not less. Keys with a dark legend (bright keys), Enter (the theme's accent color) and all legends
     * stay as they are. Light themes are left alone (black behind light keys is not their design), and
     * so are the keys made for a background (#163), which is drawn instead of the black.
     */
    fun amoled(theme: KeyboardTheme): KeyboardTheme {
        if (!theme.dark || theme.id.startsWith(BackdropKeys.PREFIX)) return theme
        return theme.copy(
            deck = BLACK,
            letter = darker(theme.letter),
            function = darker(theme.function),
            letters = theme.letters.map(::darker),
            stripText = ThemeColors.legendOn(BLACK, theme.stripText),
        )
    }

    /** [p] darkened if its legend is the lighter of the two; glass keys are never changed. */
    private fun darker(p: KeyPalette): KeyPalette {
        if (p.glass || ThemeColors.luminance(p.legend) <= ThemeColors.luminance(p.top)) return p
        return p.copy(top = ThemeColors.darken(p.top, AMOLED_KEY_DARKEN), side = ThemeColors.darken(p.side, AMOLED_KEY_DARKEN))
    }
}
