package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.roundToInt

/** The photo frame's touch rules (#163). */
class FrameGestureTest {

    @Test
    fun `after a pinch the drag goes on from the finger that stays down`() {
        assertEquals(1, FrameGesture.keptPointer(liftedIndex = 0))
        assertEquals(0, FrameGesture.keptPointer(liftedIndex = 1))
        assertEquals(0, FrameGesture.keptPointer(liftedIndex = 2))
    }

    @Test
    fun `dragging past the edge is dropped, so dragging back moves the frame at once`() {
        // Half the frame is 20% of the photo: the centre can go from 20% to 80%.
        var pos = 75f
        repeat(10) { pos = FrameGesture.pan(pos, 10f, half = 20f) } // the finger keeps going far past the edge
        assertEquals(80f, pos, 0f)
        pos = FrameGesture.pan(pos, -1f, half = 20f)
        assertEquals(79f, pos, 0.0001f)
    }

    @Test
    fun `slow drags add up in fractions of a percent`() {
        var pos = 50f
        repeat(3) { pos = FrameGesture.pan(pos, 0.3f, half = 20f) }
        assertEquals(51, pos.roundToInt())
        repeat(3) { pos = FrameGesture.pan(pos, -0.3f, half = 20f) }
        assertEquals(50f, pos, 0.0001f)
    }

    @Test
    fun `a frame as big as the photo stays in the middle`() {
        assertEquals(50f, FrameGesture.pan(10f, 25f, half = 60f), 0f)
        assertEquals(50f, FrameGesture.pan(50f, -5f, half = 50f), 0f)
    }

    @Test
    fun `lifting the first finger of a pinch does not make the frame jump`() {
        // Two fingers, 300 px apart; the first one (index 0) lifts and the other keeps still.
        val xs = floatArrayOf(100f, 400f)
        val anchor = xs[FrameGesture.keptPointer(liftedIndex = 0)]
        // The next one-finger move reports the finger left down, now at index 0, where it was.
        val nextMove = xs[1]
        assertEquals(0f, nextMove - anchor, 0f)
    }
}
