package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.content.Context
import android.os.Build
import androidx.annotation.RequiresApi

/** Material You: a theme built from the device's wallpaper colors (Android 12+), light or dark with the system. */
object DynamicTheme {
    const val ID = "material_you"

    val isAvailable get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    /**
     * The theme for the current system colors, or null before Android 12: dark if [night], which is
     * the phone's dark mode unless the keyboard's [ThemeMode] says otherwise (#46).
     */
    fun build(context: Context, night: Boolean = StylePrefs.systemNight(context)): KeyboardTheme? =
        if (isAvailable) create(context, night) else null

    @RequiresApi(Build.VERSION_CODES.S)
    private fun create(context: Context, night: Boolean): KeyboardTheme {
        fun c(id: Int) = context.getColor(id)
        val deck: Int; val letter: KeyPalette; val function: KeyPalette; val accent: KeyPalette
        if (night) {
            deck = c(android.R.color.system_neutral1_900)
            letter = ThemeColors.key(c(android.R.color.system_neutral2_700))
            function = ThemeColors.key(c(android.R.color.system_accent2_800))
            accent = ThemeColors.key(c(android.R.color.system_accent1_200))
        } else {
            deck = c(android.R.color.system_neutral2_100)
            letter = ThemeColors.key(c(android.R.color.system_neutral1_10), sideDarken = 0.15f)
            function = ThemeColors.key(c(android.R.color.system_accent2_200), sideDarken = 0.18f)
            accent = ThemeColors.key(c(android.R.color.system_accent1_600))
        }
        val popup = if (night) ThemeColors.lighten(letter.top, 0.12f) else ThemeColors.lighten(letter.top, 0.7f)
        return KeyboardTheme(
            id = ID, name = "Material You", dark = night, deck = deck,
            letter = letter, function = function, accent = accent,
            hint = ThemeColors.hintOn(letter.top, letter.legend),
            stripText = ThemeColors.legendOn(deck),
            popup = popup, popupText = ThemeColors.legendOn(popup),
            collection = "Material You",
        )
    }
}
