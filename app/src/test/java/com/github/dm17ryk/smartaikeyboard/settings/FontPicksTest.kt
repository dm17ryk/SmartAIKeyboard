package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import com.github.dm17ryk.smartaikeyboard.ui.theme.Themes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A font that finishes downloading applies only if the user still wants it (#162). */
class FontPicksTest {
    private val start = KeyboardStyle(font = LegendFont.SANS, legendWeight = LegendWeight.MEDIUM)

    @Test
    fun `a download applies when nothing changed while it ran`() {
        val picks = FontPicks()
        val nunito = picks.pick(LegendFont.NUNITO, LegendWeight.MEDIUM, start)
        assertTrue(picks.stillWanted(nunito, start))
        // Other settings changing meanwhile do not matter.
        assertTrue(picks.stillWanted(nunito, start.copy(heightPct = 120, theme = Themes.SAGE)))
    }

    @Test
    fun `a newer pick wins over an older download`() {
        val picks = FontPicks()
        val nunito = picks.pick(LegendFont.NUNITO, LegendWeight.MEDIUM, start)
        val serif = picks.pick(LegendFont.SERIF, LegendWeight.MEDIUM, start)
        val after = start.copy(font = LegendFont.SERIF)
        assertFalse(picks.stillWanted(nunito, after))
        assertFalse(picks.stillWanted(nunito, start))
        assertTrue(picks.stillWanted(serif, start))
    }

    @Test
    fun `a font or weight changed elsewhere meanwhile keeps the download from applying`() {
        val picks = FontPicks()
        val rubik = picks.pick(LegendFont.RUBIK, LegendWeight.BOLD, start)
        // A theme with a skin brings its own font.
        val skinned = start.withTheme(Themes.byId("walnut_brass"))
        assertFalse(picks.stillWanted(rubik, skinned))
        assertFalse(picks.stillWanted(rubik, start.copy(legendWeight = LegendWeight.REGULAR)))
    }
}
