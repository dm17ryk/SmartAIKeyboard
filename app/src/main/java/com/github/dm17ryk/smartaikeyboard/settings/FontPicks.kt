package com.github.dm17ryk.smartaikeyboard.settings

import androidx.annotation.MainThread
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight

/**
 * The user's font picks in the gallery (#162). A pick that needs a download applies only when the
 * download ends, and only if the user has not changed their mind meanwhile: no newer pick, and the
 * keys still have the font and weight they had when it was tapped (a theme may bring its own).
 * Otherwise the downloaded files are simply kept for later. Main thread only.
 */
internal class FontPicks {
    /** One pick: [font] in [weight], made while the keys had [fromFont] in [fromWeight]. */
    class Ticket internal constructor(
        val id: Int,
        val font: LegendFont,
        val weight: LegendWeight,
        val fromFont: LegendFont,
        val fromWeight: LegendWeight,
    )

    private var latest = 0

    /** A new pick; every earlier one is no longer wanted. */
    @MainThread
    fun pick(font: LegendFont, weight: LegendWeight, current: KeyboardStyle): Ticket =
        Ticket(++latest, font, weight, current.font, current.legendWeight)

    /** Whether [ticket] should still be applied to [current]. */
    @MainThread
    fun stillWanted(ticket: Ticket, current: KeyboardStyle): Boolean =
        ticket.id == latest && current.font == ticket.fromFont && current.legendWeight == ticket.fromWeight
}
