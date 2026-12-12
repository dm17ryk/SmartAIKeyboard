package com.github.dm17ryk.smartaikeyboard.ui.theme

import com.github.dm17ryk.smartaikeyboard.ui.theme.ThemeCatalog.tops
import com.github.dm17ryk.smartaikeyboard.ui.theme.ThemeColors.key
import com.github.dm17ryk.smartaikeyboard.ui.theme.ThemeColors.rgb

/**
 * The light and the dark side of every gallery theme (#311), so each one follows the [ThemeMode].
 *
 * Paired themes are two gallery themes (see [ThemeModes.PAIRS]). Every other theme gets a designed
 * other side, [COUNTERPARTS]: the same id, name, collection, key metal and skin, the same accent color
 * and character, in the other brightness. Its colors are anchors; sides, legends, hints, the strip and
 * the popup are derived as in [ThemeCatalog], so every text keeps 4.5:1 (KeyboardThemeTest checks
 * [EVERY_SIDE]). The gallery and storage only ever see the gallery theme: the id does not change.
 */
object ThemeSides {

    /** The other side of every gallery theme that is not one side of a pair. */
    val COUNTERPARTS: List<KeyboardTheme> by lazy { DESIGNED + ThemeCatalog.GENERATED_SIDES }

    /** Every side of every gallery theme. */
    val EVERY_SIDE: List<KeyboardTheme> by lazy { Themes.ALL + COUNTERPARTS }

    /** Light and dark side of a gallery theme, by the id of either side. */
    private val BY_ID: Map<String, Pair<KeyboardTheme, KeyboardTheme>> by lazy {
        val other = COUNTERPARTS.associateBy { it.id }
        val sides = mutableMapOf<String, Pair<KeyboardTheme, KeyboardTheme>>()
        for ((light, dark) in ThemeModes.PAIRS) {
            val both = Themes.ALL.single { it.id == light } to Themes.ALL.single { it.id == dark }
            sides[light] = both
            sides[dark] = both
        }
        for (t in Themes.ALL) if (t.id !in sides) {
            val o = other[t.id] ?: continue
            sides[t.id] = if (t.dark) o to t else t to o
        }
        sides
    }

    /** The light and the dark side of [theme], or null for a theme that is not in the gallery. */
    fun of(theme: KeyboardTheme): Pair<KeyboardTheme, KeyboardTheme>? = BY_ID[theme.id]

    /**
     * The other side of the gallery theme [id], built like [ThemeCatalog]'s themes from anchor colors;
     * everything that is not a color comes from the theme. [letters] defaults to the theme's own.
     */
    private fun side(
        id: String, deck: Long, letter: Long, function: Long, accent: Long,
        letterLegend: Long? = null, functionLegend: Long? = null, accentLegend: Long? = null,
        letters: List<KeyPalette>? = null,
    ): KeyboardTheme {
        val base = Themes.ALL.single { it.id == id }
        return ThemeCatalog.theme(
            base.id, base.name, base.collection, deck, letter, function, accent,
            letterLegend, functionLegend, accentLegend,
            letters = letters ?: base.letters, spread = base.spread, morph = base.morph,
            metal = base.metal, skin = base.skin,
        )
    }

    private val DESIGNED: List<KeyboardTheme> by lazy {
        listOf(
            // Essentials.
            side("carbon", 0xE4E5E7, 0xFFFFFF, 0xD2D4D8, 0x1D4ED8, letterLegend = 0x0A0A0A, functionLegend = 0x1C1C1C),
            side("sage", 0x161C17, 0x29332A, 0x1F2820, 0x6FAE7A, letterLegend = 0xE6EEE4, functionLegend = 0xC9D6C5),
            side("ocean", 0xD6E4F0, 0xF4F8FC, 0xC2D5E6, 0x0369A1, letterLegend = 0x0F1B2A, functionLegend = 0x0F1B2A),
            side("retro", 0x221F1A, 0x3E3830, 0x6F695D, 0xB23A2E, letterLegend = 0xEDE6D6, functionLegend = 0xF4EFE4),

            // Signature: the metal or ember accent stays, the calm keys change brightness.
            side("jet_steel", 0xDCE0E5, 0xF5F6F8, 0xC9CFD6, 0x4F6478),
            side("porcelain_cobalt", 0x151A26, 0x252C3C, 0x1C2231, 0x6E8BEA),
            side("ember", 0xEDE8E4, 0xFAF7F5, 0xDCD5D0, 0xF05A1A),
            side("rosewood", 0x221519, 0x3A272C, 0x2E1E22, 0xD9668A),
            side("moss", 0x1A1F16, 0x2C3425, 0x3C4732, 0x8DAE6E),
            side("tide", 0xD5E2EC, 0xF2F7FA, 0xBCCEDC, 0xF06FA4),

            // Multicolor: the same colored keys, on the other deck.
            side("candy", 0x1F1C24, 0x34303D, 0x3A3546, 0x3B6FB6),
            side("fiesta", 0xF1ECE2, 0xFFFFFF, 0xDCD6CA, 0xF4A261),
            side("dusk", 0xF3E6EC, 0xFFF8F4, 0xE5D3DD, 0xFFD166),
            side("reef", 0xD9EEF0, 0xF2FAFA, 0xBFE0E3, 0xF2C14E),
            side("grove", 0xE6EADB, 0xF6F7F0, 0xD0D8C2, 0xD98E3D),
            // Neon's colors light up whole keys on the light side: neon legends on white would not read.
            side("neon", 0xF2F2F7, 0xFFFFFF, 0xDADAE6, 0xFF2BD6,
                letters = tops(0x39FF14, 0x00E5FF, 0xFF2BD6, 0xFFE600)),

            // Gradient: the same three-color sweep, deeper on dark decks and paler on light ones.
            side("daybreak", 0x1E1820, 0x7A4E40, 0x3A2F3D, 0xB39DDB,
                letters = tops(0x7A4E40, 0x7D4560, 0x56478A)),
            side("polar", 0xE3EEF2, 0x8FD9C4, 0xC8D8E2, 0x1F8A6E,
                letters = tops(0x8FD9C4, 0x95BCE6, 0xC2A8E8)),
            side("citrus", 0x2A2112, 0x8A6A12, 0x3D3220, 0xFF8A4C,
                letters = tops(0x8A6A12, 0x8F5214, 0x8E3A16)),
            side("abyss", 0xDDEFF2, 0x7FC8D2, 0xC2DCE4, 0x0E7C86,
                letters = tops(0x7FC8D2, 0x7DB0D6, 0x8E9FD8)),
            side("berry", 0xF6E6EE, 0xF5A3BF, 0xE8D0DD, 0xB0245A,
                letters = tops(0xF5A3BF, 0xDDA0CF, 0xB9A3E0)),
            side("meadow", 0x16201A, 0x3F6B26, 0x26332A, 0x6FCF97,
                letters = tops(0x3F6B26, 0x25694A, 0x245E70)),

            // Morph: the same soft shapes, raised out of a dark deck.
            side("clay", 0x2E2621, 0x2E2621, 0x2E2621, 0xE07A5F),
            side("blush", 0x2E2224, 0x2E2224, 0x2E2224, 0xE07A93),

            // Classics.
            side("typewriter", 0xE8E0D2, 0xF5EFE3, 0xD2C7B5, 0xA8323A, letterLegend = 0x1C1A18),
            side("terminal", 0xE4EEE4, 0xF4FAF4, 0xD3E3D3, 0x0B6B2A, letterLegend = 0x0B6B2A, functionLegend = 0x0B6B2A),
            side("navy", 0xE6E1D3, 0xFBF8F0, 0x2E3D63, 0xC9A227, letterLegend = 0x1F2A44, functionLegend = 0xF4EFE3),
            side("steel", 0xC9CDD2, 0xE6E8EB, 0x9AA0A8, 0x2F3640),
            side("bauhaus", 0x1A1A1A, 0x2B2B2B, 0xF7F3EA, 0xD7263D, letterLegend = 0xF7F3EA,
                letters = tops(0x2B2B2B, 0x2B2B2B, 0xF2C230, 0x2B2B2B)),

            // Vintage: the metal rims and Enter stay, the keys take the other brightness.
            side("mint_rose_gold", 0x1E2B24, 0x2F4237, 0x3A5244, 0xCF9580),
            side("blush_silver", 0x2B1E21, 0x45303A, 0x543A42, 0x8E959E),
            side("lavender_copper", 0x221D2E, 0x3A3150, 0x4A3F63, 0xB5683A),
            side("peach_gold", 0x2E2119, 0x4A3427, 0x5A4030, 0xB08A2E),
            side("olive_copper", 0xDCE0C8, 0xEEF0E0, 0xC4CAA5, 0xB5683A),
            side("noir_chrome", 0xE4E5E8, 0xF7F7F9, 0xD5D7DB, 0x5E656E),
            // Maple under the same cream keys: the wood case lightens, the keys stay as they are.
            side("walnut_brass", 0xD9C3A0, 0xF1E8D4, 0xE3D6BB, 0x8E2B22, letterLegend = 0x1F1A14, functionLegend = 0x1F1A14),
            side("ink_nickel", 0xE9E4D8, 0xF6F1E6, 0xF6F1E6, 0xA8323A, letterLegend = 0x151515, functionLegend = 0x151515),

            // Minimalist.
            side("fog", 0x24272A, 0x33373B, 0x2B2F33, 0x9AA6B2),
            side("stone", 0xDAD5CD, 0xEDE9E3, 0xC9C2B7, 0x7A6A52),

            // Nature.
            side("desert", 0x2A2118, 0x3F3326, 0x5A4632, 0xD06A3A),
            side("autumn", 0xF3E6D6, 0xF7C48F, 0xD9875C, 0x5E7D3A),
            side("tundra", 0x1C2326, 0x2C363B, 0x3A474E, 0x90A4AE),

            // Fruits.
            side("avocado", 0xE4ECCB, 0xF5F8E8, 0xB8CF8E, 0x6B4226, letterLegend = 0x3E2B1E),
            side("watermelon", 0xD8EFD0, 0xF26B7A, 0x2F6B3A, 0x1E1E1E),
            side("lemon", 0x24220F, 0x3A3618, 0xFFE14D, 0x7FB347, letterLegend = 0xFFF2A8),
            side("blueberry", 0xDCDDF0, 0xF3F3FB, 0xA9ABDB, 0x3E4280),

            // Gamer: RGB's colors light up whole keys on the light side, as Neon's do.
            side("rgb", 0xEDEDF2, 0xFFFFFF, 0xDCDCE6, 0x0077CC,
                letters = listOf(0xFF0055L, 0xFFB800L, 0x00FF9CL, 0x00B3FFL, 0xB400FFL).map { key(rgb(it)) }),
            side("stealth", 0xD3D6DA, 0xE4E7EA, 0xC8CCD1, 0xC92A2A, letterLegend = 0x3A424C),

            // Pride: the flag's stripes stay, the deck and the other keys change brightness.
            side("rainbow", 0xEDEDED, 0xFFFFFF, 0xDADADA, 0x1B1B1B),
            side("trans", 0x1C1C22, 0x2C2C34, 0x24242B, 0x5BCEFA),
            side("bi", 0xEEE8F2, 0xFFFFFF, 0xDCD3E4, 0x9B4F96),
            side("pan", 0xF0F0F0, 0xFFFFFF, 0xDADADA, 0xFFD800),
            side("lesbian", 0xF5EBEE, 0xFFFFFF, 0xE6D5DB, 0xD362A4),
        )
    }
}
