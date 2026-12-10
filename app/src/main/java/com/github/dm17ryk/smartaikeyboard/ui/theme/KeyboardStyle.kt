package com.github.dm17ryk.smartaikeyboard.ui.theme

import kotlin.math.roundToInt

/**
 * Everything the user can set about how the keyboard looks and feels. Pure data: [toMap] and
 * [fromMap] are how it is stored (see StylePrefs), so stored values are checked and clamped here.
 */
data class KeyboardStyle(
    val theme: KeyboardTheme = Themes.GRAPHITE,
    val shape: KeyShape = KeyShape.CYLINDRICAL,
    /** Key height, percent of the default. */
    val heightPct: Int = 100,
    /** Letter size, percent of the default. */
    val legendPct: Int = 100,
    /** How fast a key pops back after release: 0 slow and soft, 100 snappy. */
    val springPct: Int = 70,
    /** Gap between keys, dp. */
    val gapDp: Int = 4,
    /** Key vibration strength; 0 turns it off. */
    val hapticPct: Int = 60,
    /** Vibrate when a key comes back up too, like a switch returning. */
    val releaseHaptic: Boolean = true,
    /** The space bar uses [spaceHapticPct] instead of following [hapticPct]. */
    val spaceHapticOwn: Boolean = false,
    /** Space bar vibration strength when [spaceHapticOwn]; 0 keeps the space bar silent. */
    val spaceHapticPct: Int = 60,
    /** A light tick for each step while sliding the cursor on the space bar. */
    val cursorTicks: Boolean = true,
    /** A light tick for each repeat while holding Delete, and each word while sliding on it. */
    val deleteTicks: Boolean = true,
    val uppercaseLegends: Boolean = false,
    val showHints: Boolean = true,
    val keyPreview: Boolean = true,
    /** Shift and Delete use the accent color, like Enter. */
    val accentKeys: Boolean = false,
    /** Letter legends glow in a spectrum from left to right. */
    val glowLegends: Boolean = false,
    /** Lighting effect under the keys. */
    val lights: LightEffect = LightEffect.NONE,
    /** Brightness of the lights in percent. */
    val lightPct: Int = 80,
    /** Start sentences with a capital letter where the field allows it. */
    val autoCaps: Boolean = true,
    /** Two quick spaces after a word type ". ". */
    val doubleSpacePeriod: Boolean = true,
    /** Hold the space bar and slide to move the cursor. */
    val spaceCursor: Boolean = true,
    /** Keys look and move like real mechanical keycaps (see [KeycapDrawable]). */
    val mechanical: Boolean = false,
    /** The body drawn around the keys. */
    val case: KeyboardCase = KeyboardCase.NONE,
    /** Font of the key legends. */
    val font: LegendFont = LegendFont.SANS,
    /** Weight of the key legends as chosen; drawn as the [font]'s nearest (see [legendWeightShown]). */
    val legendWeight: LegendWeight = LegendWeight.MEDIUM,
    /** Corner rounding, percent of fully round (#138); [OWN] keeps the [shape]'s own. */
    val cornerPct: Int = OWN,
    /** How tall the key's side looks, percent of [MAX_DEPTH_DP] (#138); [OWN] keeps the [shape]'s own. */
    val depthPct: Int = OWN,
    /** How much of its cell a key fills across (#138); the rest is extra space between keys. */
    val widthPct: Int = 100,
    /** The keycaps snap onto bare switches when the keyboard opens (#49). */
    val entrance: Boolean = true,
    /** How the keys are lit besides the effects: the legend backlight and more (#161). */
    val lighting: LightingStyle = LightingStyle(),
) {
    /** Whether the corner and depth settings apply: typewriter keys (rimmed) keep their own round look. */
    val shapeAdjustable: Boolean get() = !shape.rimmed

    /** The corner as a share of the shorter key side (0.5 is fully round), after the user's setting. */
    val cornerRatio: Float
        get() = if (cornerPct == OWN || !shapeAdjustable) shape.cornerRatio else cornerPct * FULL_ROUND / 100f

    /** The height of the key's side in dp, after the user's setting. */
    val depthDp: Float
        get() = if (depthPct == OWN || !shapeAdjustable) shape.depthDp else depthPct * MAX_DEPTH_DP / 100f

    /** The slider positions for [cornerRatio] and [depthDp], also when they follow the shape. */
    val cornerSliderPct: Int get() = (cornerRatio / FULL_ROUND * 100).roundToInt().coerceIn(CORNER_RANGE)
    val depthSliderPct: Int get() = (depthDp / MAX_DEPTH_DP * 100).roundToInt().coerceIn(DEPTH_RANGE)

    /**
     * Fully rounded ends: no corner has room for a hint next to the letter, so the hint sits at the
     * top, in the middle (see [KeyShape.hintOnTop]; this one follows the corner setting too).
     */
    val hintOnTop: Boolean get() = !shape.rimmed && cornerRatio >= KeyShape.ROUND_ENOUGH

    /** The legend weight drawn: the chosen one, or the nearest the [font] has. */
    val legendWeightShown: LegendWeight get() = font.nearest(legendWeight)

    /** This style with another key [shape], drawn as that shape is designed: the corner and depth settings reset. */
    fun withShape(shape: KeyShape) = copy(shape = shape, cornerPct = OWN, depthPct = OWN)

    /** This style with [theme]; a theme with a [KeyboardTheme.skin] also brings its key shape, font and case. */
    fun withTheme(theme: KeyboardTheme): KeyboardStyle {
        val skin = theme.skin ?: return copy(theme = theme)
        return withShape(skin.shape).copy(theme = theme, font = skin.font, legendWeight = skin.font.defaultWeight, case = skin.case)
    }

    fun toMap(): Map<String, String> = mapOf(
        THEME to theme.id,
        SHAPE to shape.name,
        HEIGHT to heightPct.toString(),
        LEGEND to legendPct.toString(),
        SPRING to springPct.toString(),
        GAP to gapDp.toString(),
        HAPTIC to hapticPct.toString(),
        RELEASE_HAPTIC to releaseHaptic.toString(),
        SPACE_HAPTIC_OWN to spaceHapticOwn.toString(),
        SPACE_HAPTIC_PCT to spaceHapticPct.toString(),
        CURSOR_TICKS to cursorTicks.toString(),
        DELETE_TICKS to deleteTicks.toString(),
        UPPERCASE to uppercaseLegends.toString(),
        HINTS to showHints.toString(),
        PREVIEW to keyPreview.toString(),
        ACCENT_KEYS to accentKeys.toString(),
        GLOW to glowLegends.toString(),
        LIGHTS to lights.name,
        LIGHT_PCT to lightPct.toString(),
        AUTO_CAPS to autoCaps.toString(),
        DOUBLE_SPACE to doubleSpacePeriod.toString(),
        SPACE_CURSOR to spaceCursor.toString(),
        MECHANICAL to mechanical.toString(),
        CASE to case.name,
        FONT to font.name,
        WEIGHT to legendWeight.name,
        CORNER to cornerPct.toString(),
        DEPTH to depthPct.toString(),
        WIDTH to widthPct.toString(),
        ENTRANCE to entrance.toString(),
    ) + lighting.toMap()

    /** Vibration strength for a key press: the space bar may have its own. */
    fun keyHapticPct(isSpaceBar: Boolean): Int = if (isSpaceBar && spaceHapticOwn) spaceHapticPct else hapticPct

    /**
     * Whether a space bar gesture may vibrate (hold, language swipe, or a [cursorStep] while sliding the
     * cursor): the space bar's strength is above 0 and, for a cursor step, cursor ticks are on.
     * Whether the keyboard vibrates at all (system switch, main strength) is checked by the caller.
     */
    fun spaceGestureVibrates(cursorStep: Boolean): Boolean =
        keyHapticPct(isSpaceBar = true) > 0 && (!cursorStep || cursorTicks)

    companion object {
        const val THEME = "theme"
        const val SHAPE = "shape"
        const val HEIGHT = "height_pct"
        const val LEGEND = "legend_pct"
        const val SPRING = "spring_pct"
        const val GAP = "gap_dp"
        const val HAPTIC = "haptic_pct"
        const val RELEASE_HAPTIC = "release_haptic"
        const val SPACE_HAPTIC_OWN = "space_haptic_own"
        const val SPACE_HAPTIC_PCT = "space_haptic_pct"
        const val CURSOR_TICKS = "cursor_ticks"
        const val DELETE_TICKS = "delete_ticks"
        const val UPPERCASE = "uppercase_legends"
        const val HINTS = "show_hints"
        const val PREVIEW = "key_preview"
        const val ACCENT_KEYS = "accent_keys"
        const val GLOW = "glow_legends"
        const val LIGHTS = "lights"
        const val LIGHT_PCT = "light_pct"
        const val AUTO_CAPS = "auto_caps"
        const val DOUBLE_SPACE = "double_space_period"
        const val SPACE_CURSOR = "space_cursor"
        const val MECHANICAL = "mechanical"
        const val CASE = "case"
        const val FONT = "legend_font"
        const val WEIGHT = "legend_weight"
        const val CORNER = "corner_pct"
        const val DEPTH = "depth_pct"
        const val WIDTH = "width_pct"
        const val ENTRANCE = "entrance_animation"

        /** [cornerPct] and [depthPct]: follow the key shape. */
        const val OWN = -1
        const val FULL_ROUND = 0.5f
        const val MAX_DEPTH_DP = 10f

        val HEIGHT_RANGE = 70..140
        val CORNER_RANGE = 0..100
        val DEPTH_RANGE = 0..100
        val WIDTH_RANGE = 60..100
        val LEGEND_RANGE = 70..150
        val SPRING_RANGE = 0..100
        val GAP_RANGE = 0..10
        val HAPTIC_RANGE = 0..100
        val LIGHT_RANGE = 10..100

        /** Missing or broken values fall back to the defaults. */
        fun fromMap(m: Map<String, String?>): KeyboardStyle {
            val d = KeyboardStyle()
            fun int(key: String, range: IntRange, default: Int) =
                m[key]?.toIntOrNull()?.coerceIn(range) ?: default
            fun bool(key: String, default: Boolean) = m[key]?.toBooleanStrictOrNull() ?: default
            /** A setting that may follow the shape: [OWN], or a value in [range]. */
            fun ownOr(key: String, range: IntRange) =
                m[key]?.toIntOrNull()?.let { if (it == OWN) OWN else it.coerceIn(range) } ?: OWN
            val font = LegendFont.byName(m[FONT])
            return KeyboardStyle(
                theme = Themes.byId(m[THEME]),
                shape = KeyShape.byName(m[SHAPE]),
                heightPct = int(HEIGHT, HEIGHT_RANGE, d.heightPct),
                legendPct = int(LEGEND, LEGEND_RANGE, d.legendPct),
                springPct = int(SPRING, SPRING_RANGE, d.springPct),
                gapDp = int(GAP, GAP_RANGE, d.gapDp),
                hapticPct = int(HAPTIC, HAPTIC_RANGE, d.hapticPct),
                releaseHaptic = bool(RELEASE_HAPTIC, d.releaseHaptic),
                spaceHapticOwn = bool(SPACE_HAPTIC_OWN, d.spaceHapticOwn),
                spaceHapticPct = int(SPACE_HAPTIC_PCT, HAPTIC_RANGE, d.spaceHapticPct),
                cursorTicks = bool(CURSOR_TICKS, d.cursorTicks),
                deleteTicks = bool(DELETE_TICKS, d.deleteTicks),
                uppercaseLegends = bool(UPPERCASE, d.uppercaseLegends),
                showHints = bool(HINTS, d.showHints),
                keyPreview = bool(PREVIEW, d.keyPreview),
                accentKeys = bool(ACCENT_KEYS, d.accentKeys),
                glowLegends = bool(GLOW, d.glowLegends),
                lights = LightEffect.byName(m[LIGHTS]),
                lightPct = int(LIGHT_PCT, LIGHT_RANGE, d.lightPct),
                autoCaps = bool(AUTO_CAPS, d.autoCaps),
                doubleSpacePeriod = bool(DOUBLE_SPACE, d.doubleSpacePeriod),
                spaceCursor = bool(SPACE_CURSOR, d.spaceCursor),
                mechanical = bool(MECHANICAL, d.mechanical),
                case = KeyboardCase.byName(m[CASE]),
                font = font,
                // Saved before weights existed: the font's own weight, so the keys look as they did.
                legendWeight = LegendWeight.byName(m[WEIGHT]) ?: font.defaultWeight,
                cornerPct = ownOr(CORNER, CORNER_RANGE),
                depthPct = ownOr(DEPTH, DEPTH_RANGE),
                widthPct = int(WIDTH, WIDTH_RANGE, d.widthPct),
                entrance = bool(ENTRANCE, d.entrance),
                lighting = LightingStyle.fromMap(m),
            )
        }

        /** Release animation length for [springPct]: 260 ms at 0, 60 ms at 100. */
        fun releaseMs(springPct: Int): Long = (260 - 2 * springPct.coerceIn(SPRING_RANGE)).toLong()
    }
}
