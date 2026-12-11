package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.ime.ArtChoices
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import org.junit.Assert.assertEquals
import org.junit.Test

/** The steps of a panel slider (#236): positions to values and back, with the ends clamped. */
class SliderStepsTest {

    private val widths = SliderSteps.of(PictureArt.WIDTHS)

    @Test
    fun `the width slider runs from 12 to 60 columns, one column a step`() {
        assertEquals(12, PictureArt.MIN_WIDTH)
        assertEquals(60, PictureArt.MAX_WIDTH)
        assertEquals(48, widths.lastPosition)
        assertEquals(12, widths.valueAt(0))
        assertEquals(13, widths.valueAt(1))
        assertEquals(60, widths.valueAt(widths.lastPosition))
    }

    @Test
    fun `every width maps to its position and back`() {
        for (width in PictureArt.WIDTHS) assertEquals(width, widths.valueAt(widths.positionOf(width)))
        assertEquals(18, widths.positionOf(PictureArt.DEFAULT_WIDTH))
        assertEquals(12, widths.positionOf(ArtChoices.NARROW_WIDTH))
    }

    @Test
    fun `positions off the ends are clamped`() {
        assertEquals(12, widths.valueAt(-5))
        assertEquals(60, widths.valueAt(500))
    }

    @Test
    fun `a value not offered puts the thumb at the nearest one`() {
        assertEquals(0, widths.positionOf(3))
        assertEquals(widths.lastPosition, widths.positionOf(200))
        val uneven = SliderSteps(listOf(10, 20, 40))
        assertEquals(0, uneven.positionOf(15)) // as near to 10 as to 20: the first
        assertEquals(1, uneven.positionOf(26))
        assertEquals(2, uneven.positionOf(31))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a slider needs a value`() {
        SliderSteps(emptyList())
    }
}
