package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.ime.OneHanded
import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle

/**
 * The size of the keys and of the area behind them, from the style, as [DynamicKeyboardView] lays
 * them out. The settings use it to frame the part of a photo the keyboard shows (#163) without a
 * keyboard on screen.
 */
object KeyboardSize {
    /** The keyboard's padding at each side (`ime_root` in ime_keyboard.xml). */
    const val SIDE_PADDING_DP = 6

    private fun px(dp: Int, density: Float) = (density * dp).toInt()

    /** The gap above a row of keys. */
    fun rowGapPx(style: KeyboardStyle, density: Float): Int = px(style.gapDp + 2, density)

    /** A row of digit or letter keys. */
    fun keyRowPx(style: KeyboardStyle, density: Float): Int = px(48 * style.heightPct / 100, density)

    /** The bottom row (space bar), a little taller. */
    fun bottomRowPx(style: KeyboardStyle, density: Float): Int = px(50 * style.heightPct / 100, density)

    /** A page of keys: a digit row, three letter rows and the bottom row, with a gap above all but the first. */
    fun pageHeightPx(style: KeyboardStyle, density: Float): Int =
        4 * keyRowPx(style, density) + bottomRowPx(style, density) + 4 * rowGapPx(style, density)

    /** The side padding in px, rounded as Android rounds a layout's dp padding. */
    private fun sidePaddingPx(density: Float) = (SIDE_PADDING_DP * density + 0.5f).toInt()

    /**
     * Width of the area behind the keys on a screen [screenWidthPx] wide: the row inside the side
     * padding, or in one-handed mode (#30) the share of it the side strip leaves the keys, as
     * [com.github.dm17ryk.smartaikeyboard.ime.OneHandedController] lays it out.
     */
    fun backdropWidthPx(screenWidthPx: Int, density: Float, oneHanded: OneHandedMode = OneHandedMode.OFF): Int =
        OneHanded.split(oneHanded, screenWidthPx - 2 * sidePaddingPx(density), density).keysPx

    /**
     * Height of the area behind the keys (the suggestion strip above it is not part of it): the page,
     * the case frame above and below, and the room kept for a navigation bar [bottomInsetPx] high.
     */
    fun backdropHeightPx(style: KeyboardStyle, density: Float, bottomInsetPx: Int): Int =
        pageHeightPx(style, density) + 2 * px(style.case.frameDp, density) + bottomInsetPx

    /** The share of the screen's height the whole keyboard takes while the art panel is taller (#236). */
    const val TALLER_SCREEN_SHARE = 0.7f

    /**
     * The height of the area under the toolbar while the art panel is taller (#236): the whole keyboard,
     * that is the area and [aroundPx] (the toolbar, the paddings, the case frame and the navigation bar's
     * room), takes [TALLER_SCREEN_SHARE] of a screen [screenPx] high. Never lower than the keys' own
     * [normalPx], so a keyboard already that tall stays as it is.
     */
    fun tallerAreaPx(normalPx: Int, screenPx: Int, aroundPx: Int): Int =
        maxOf(normalPx, (screenPx * TALLER_SCREEN_SHARE).toInt() - aroundPx)

    /** Width over height of the area behind the keys. */
    fun backdropAspect(
        style: KeyboardStyle,
        screenWidthPx: Int,
        density: Float,
        bottomInsetPx: Int,
        oneHanded: OneHandedMode = OneHandedMode.OFF,
    ): Float = backdropWidthPx(screenWidthPx, density, oneHanded) / backdropHeightPx(style, density, bottomInsetPx).toFloat()
}
