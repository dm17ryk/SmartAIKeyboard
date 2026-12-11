package com.github.dm17ryk.smartaikeyboard.ime

import android.os.Looper
import android.view.View
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.screenshots.Device
import com.github.dm17ryk.smartaikeyboard.screenshots.KeyboardHarness
import com.github.dm17ryk.smartaikeyboard.screenshots.Look
import com.github.dm17ryk.smartaikeyboard.screenshots.applyScreen
import com.github.dm17ryk.smartaikeyboard.screenshots.descendants
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.time.Duration

/**
 * A one-tap tool's notice and a word being typed (#289 review). The tap ends the word, so the old
 * word's suggestions leave the bar and the notice that ends the tap shows. A word typed while the notice
 * is up (or while the tool runs) brings the suggestions back next to it: the notice, with its Undo,
 * is never hidden behind them.
 */
@RunWith(RobolectricTestRunner::class)
class QuickFixNoticeTest {

    @Test
    fun noticeStaysOnTheBarWhileAWordIsTyped() {
        applyScreen(Device.PHONE, Look.LIGHT)
        KeyboardHarness(Look.LIGHT).use { keyboard ->
            keyboard.start("en")
            // The dictionary loads off the main thread and then refreshes the bar: let that happen first.
            Thread.sleep(SETTLE_MS)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(SETTLE_S))
            keyboard.showTyping()
            assertNotNull("the strip is not on the bar while typing", keyboard.strip.parent)

            // Tapped mid-word. The harness's field gives no text, so the tap ends at once with "can't
            // read this field".
            keyboard.quickFix(Tool.FIX_ERRORS)
            val expected = keyboard.service.getString(R.string.quick_fix_unreadable)
            assertTrue("the end notice is not on the bar", shows(keyboard, expected))
            assertNull("the old word's suggestions are still on the bar", keyboard.strip.parent)

            // A new word while the notice is up: the suggestions come back, and the notice stays.
            keyboard.showTyping()
            assertTrue("the notice went behind the suggestions", shows(keyboard, expected))
            assertNotNull("the suggestions are not on the bar", keyboard.strip.parent)
        }
    }

    private fun shows(keyboard: KeyboardHarness, text: String): Boolean =
        descendants(keyboard.toolbar).filterIsInstance<TextView>()
            .any { it.text.toString() == text && it.visibility == View.VISIBLE }

    private companion object {
        const val SETTLE_MS = 1000L
        const val SETTLE_S = 5L
    }
}
