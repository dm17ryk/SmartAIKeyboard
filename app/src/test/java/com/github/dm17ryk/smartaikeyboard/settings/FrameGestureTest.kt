package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertEquals
import org.junit.Test

/** The photo frame's touch rules (#163). */
class FrameGestureTest {

    @Test
    fun `after a pinch the drag goes on from the finger that stays down`() {
        assertEquals(1, FrameGesture.keptPointer(liftedIndex = 0))
        assertEquals(0, FrameGesture.keptPointer(liftedIndex = 1))
        assertEquals(0, FrameGesture.keptPointer(liftedIndex = 2))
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
