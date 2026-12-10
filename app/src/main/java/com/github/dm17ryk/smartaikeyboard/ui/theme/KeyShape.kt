package com.github.dm17ryk.smartaikeyboard.ui.theme

/** How the top surface of a keycap is shaded. */
enum class Surface {
    /** Even color. */
    FLAT,
    /** Dished along one axis: darker toward the top edge, like a cylindrical keycap. */
    CYLINDRICAL,
    /** Dished in the middle: a soft darker center, like a spherical keycap. */
    SPHERICAL,
    /** Domed: lighter at the top, darker at the bottom. */
    CONVEX,
    /** Glossy: a bright highlight over the upper half. */
    GLOSS,
    /** A glass dome over the legend: a curved reflection near the top and a darker edge all round. */
    GLASS,
}

/**
 * Geometry of a keycap. Sizes are in dp; [cornerRatio] is a share of the shorter key side
 * (0.5 gives a pill). Named after the common keycap profiles they resemble; the drawing is ours.
 */
enum class KeyShape(
    val title: String,
    val cornerRatio: Float,
    /** Height of the side visible under the top surface. */
    val depthDp: Float,
    /** How far the top surface is inset from the left and right edges of the key. */
    val insetDp: Float,
    val surface: Surface,
    /**
     * A typewriter key: a round cap (a pill on wide keys) in a metal rim, standing on a metal wall
     * [depthDp] high, with the key light glowing on the plate around it. The metal is the theme's.
     */
    val rimmed: Boolean = false,
) {
    FLAT("Flat", 0.16f, 0f, 0f, Surface.FLAT),
    CHICLET("Chiclet", 0.12f, 2f, 0f, Surface.FLAT),
    CYLINDRICAL("Cylindrical", 0.18f, 4f, 2f, Surface.CYLINDRICAL),
    SA("SA", 0.24f, 5f, 3.5f, Surface.SPHERICAL),
    DSA("DSA", 0.2f, 3f, 3f, Surface.SPHERICAL),
    XDA("XDA", 0.22f, 3f, 1.5f, Surface.SPHERICAL),
    PILL("Pill", 0.5f, 3f, 0f, Surface.CONVEX),
    GLOSS("Gloss", 0.2f, 4f, 1.5f, Surface.GLOSS),
    MT3("MT3", 0.22f, 6f, 4f, Surface.SPHERICAL),
    OEM("OEM", 0.14f, 4.5f, 2.5f, Surface.CYLINDRICAL),
    KAT("KAT", 0.2f, 5f, 3f, Surface.SPHERICAL),
    RETRO("Retro", 0.08f, 6f, 3f, Surface.CYLINDRICAL),
    ROUND("Round", 0.5f, 4f, 2.5f, Surface.SPHERICAL),
    LOW("Low profile", 0.14f, 1.5f, 0.5f, Surface.CONVEX),
    STUDIO("Studio", 0.3f, 3.5f, 2f, Surface.CONVEX),
    TYPEWRITER("Typewriter", 0.5f, 6f, 0f, Surface.CONVEX, rimmed = true),
    ANTIQUE("Antique", 0.5f, 5f, 0f, Surface.GLASS, rimmed = true);

    /**
     * Fully rounded ends (Pill, Round): no corner has room for a hint next to the letter,
     * so the hint sits at the top, in the middle.
     */
    val hintOnTop: Boolean get() = !rimmed && cornerRatio >= ROUND_ENOUGH

    companion object {
        /** A corner share from which the ends count as fully rounded (see [hintOnTop]). */
        const val ROUND_ENOUGH = 0.4f

        fun byName(name: String?): KeyShape = entries.firstOrNull { it.name == name } ?: CYLINDRICAL
    }
}
