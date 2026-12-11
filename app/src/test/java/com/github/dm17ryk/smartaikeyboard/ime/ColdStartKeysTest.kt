package com.github.dm17ryk.smartaikeyboard.ime

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import com.github.dm17ryk.smartaikeyboard.screenshots.Device
import com.github.dm17ryk.smartaikeyboard.screenshots.KeyboardHarness
import com.github.dm17ryk.smartaikeyboard.screenshots.Look
import com.github.dm17ryk.smartaikeyboard.screenshots.applyScreen
import com.github.dm17ryk.smartaikeyboard.screenshots.descendants
import com.github.dm17ryk.smartaikeyboard.ui.GapFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * The first keyboard after the keyboard's process starts shows its keys (#286): the service is created
 * fresh and shown once, in the order a phone uses, and the area under the toolbar must hold key rows of
 * a real height, with every key drawn, never left transparent by the entrance (#49).
 */
@RunWith(RobolectricTestRunner::class)
class ColdStartKeysTest {

    @Test
    fun firstShowAfterStartHasItsKeys() = checkFirstShow(loseFirstFrame = false)

    /**
     * The entrance hid the keys when it was asked to play and showed them again only from its first
     * frame. A first show whose first frame never reached it left the toolbar above an empty, dark area
     * until a key or the tools button was touched (#286).
     */
    @Test
    fun firstShowHasItsKeysEvenWhenItsFirstFrameIsLost() = checkFirstShow(loseFirstFrame = true)

    private fun checkFirstShow(loseFirstFrame: Boolean) {
        applyScreen(Device.PHONE, Look.DARK)
        KeyboardHarness(Look.DARK).use { keyboard ->
            keyboard.startCold("en", loseFirstFrame)
            // Long enough for the entrance to have ended, whatever happened to its first frame.
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(SETTLE_S))

            val area = keyboard.keysContainer
            assertTrue("no key rows in the area", area.childCount > 0)
            assertTrue("the area has no height", area.height > 0)
            val keys = keysIn(area)
            assertTrue("no keys in the rows", keys.isNotEmpty())
            val hidden = keys.filter { it.alpha < 1f || it.visibility != View.VISIBLE || it.height == 0 }
            assertEquals("keys not drawn on the first show (of ${keys.size})", 0, hidden.size)
        }
    }

    /** The key views of the rows: each sits in its [GapFrame]. */
    private fun keysIn(area: ViewGroup): List<View> =
        descendants(area).filterIsInstance<GapFrame>().mapNotNull { it.getChildAt(0) }.toList()

    private companion object {
        const val SETTLE_S = 5L
    }
}
