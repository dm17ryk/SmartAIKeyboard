package com.github.dm17ryk.smartaikeyboard.ui.theme

/**
 * The metal of the rim and wall of a rimmed keycap (see [KeyShape.rimmed]): a highlight, the body
 * color and the shadow side, as ARGB.
 */
enum class Metal(val light: Int, val mid: Int, val dark: Int) {
    CHROME(0xFFF5F7F9.toInt(), 0xFFB4BAC1.toInt(), 0xFF555B62.toInt()),
    GOLD(0xFFFFF0B5.toInt(), 0xFFCFA63A.toInt(), 0xFF6E5210.toInt()),
    ROSE_GOLD(0xFFFBE1D8.toInt(), 0xFFCF9580.toInt(), 0xFF74433A.toInt()),
    COPPER(0xFFF7CBA6.toInt(), 0xFFB5683A.toInt(), 0xFF582C13.toInt()),
    BRASS(0xFFF2E2A6.toInt(), 0xFFB0903C.toInt(), 0xFF5A4616.toInt()),
}

/**
 * The key shape, legend font and case a theme is designed for. Choosing the theme in the gallery
 * picks them too (see [KeyboardStyle.withTheme]); each can still be changed on its own afterwards.
 */
data class Skin(val shape: KeyShape, val font: LegendFont, val case: KeyboardCase)
