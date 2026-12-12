package com.github.dm17ryk.smartaikeyboard.ui

import com.github.dm17ryk.smartaikeyboard.ime.ArtChoices
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The steps of a panel slider (#236): positions to values and back, with the ends clamped. */
class SliderStepsTest {

    private val widths = SliderSteps(PictureArt.WIDTHS)

    @Test
    fun `the width slider runs from 12 to 256 columns (#300)`() {
        assertEquals(12, PictureArt.MIN_WIDTH)
        assertEquals(256, PictureArt.MAX_WIDTH)
        assertEquals(12, widths.valueAt(0))
        assertEquals(13, widths.valueAt(1))
        assertEquals(256, widths.valueAt(widths.lastPosition))
    }

    @Test
    fun `the widths grow with the position, every column up to 40 and coarser above (#300)`() {
        val values = (0..widths.lastPosition).map { widths.valueAt(it) }
        assertTrue(values.zipWithNext().all { (a, b) -> b > a })
        assertEquals((12..40).toList(), values.takeWhile { it <= 40 })
        // Steps grow and never shrink: 1 up to 40, then 4, 8 and 16.
        val gaps = values.zipWithNext { a, b -> b - a }
        assertTrue(gaps.zipWithNext().all { (a, b) -> b >= a })
        assertEquals(listOf(1, 4, 8, 16), gaps.distinct())
    }

    @Test
    fun `the slider has about as many stops as the 12-to-60 one before it`() {
        // 49 stops before #300: as fine a feel at the small widths, where most art is.
        assertEquals(51, widths.values.size)
        assertTrue("the small widths keep more than half of the slider", (12..40).count() * 2 > widths.values.size)
    }

    @Test
    fun `every width offered maps to its position and back`() {
        for (width in PictureArt.WIDTHS) assertEquals(width, widths.valueAt(widths.positionOf(width)))
        for (position in 0..widths.lastPosition) assertEquals(position, widths.positionOf(widths.valueAt(position)))
        assertEquals(18, widths.positionOf(PictureArt.DEFAULT_WIDTH))
        assertEquals(12, widths.positionOf(ArtChoices.NARROW_WIDTH))
    }

    @Test
    fun `the widths of the older fixed list are all offered`() {
        for (width in listOf(20, 24, 30, 40, 60)) assertTrue("$width", width in PictureArt.WIDTHS)
        assertTrue(ArtChoices.NARROW_WIDTH in PictureArt.WIDTHS)
        assertTrue(PictureArt.DEFAULT_WIDTH in PictureArt.WIDTHS)
    }

    @Test
    fun `a width between the stops goes to the nearest one`() {
        assertEquals(44, PictureArt.nearestWidth(45))
        assertEquals(44, PictureArt.nearestWidth(46)) // as near to 44 as to 48: the narrower
        assertEquals(48, PictureArt.nearestWidth(47))
        assertEquals(60, PictureArt.nearestWidth(59))
        assertEquals(256, PictureArt.nearestWidth(1000))
        assertEquals(12, PictureArt.nearestWidth(1))
    }

    @Test
    fun `positions off the ends are clamped`() {
        assertEquals(12, widths.valueAt(-5))
        assertEquals(256, widths.valueAt(500))
    }

    @Test
    fun `a value not offered puts the thumb at the nearest one`() {
        assertEquals(0, widths.positionOf(3))
        assertEquals(widths.lastPosition, widths.positionOf(300))
        val uneven = SliderSteps(listOf(10, 20, 40))
        assertEquals(0, uneven.positionOf(15)) // as near to 10 as to 20: the first
        assertEquals(1, uneven.positionOf(26))
        assertEquals(2, uneven.positionOf(31))
    }

    @Test
    fun `a range gives one value a step`() {
        assertEquals(listOf(1, 2, 3), SliderSteps.of(1..3).values)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a slider needs a value`() {
        SliderSteps(emptyList())
    }
}
