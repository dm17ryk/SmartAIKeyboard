package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.dm17ryk.smartaikeyboard.ui.KeyboardSize
import com.github.dm17ryk.smartaikeyboard.ui.KeyboardWindow
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode

/**
 * The photo frame (#163) when the settings themselves are in split screen: their page has half of
 * the display, while the keyboard's window spans all of it (#263). The frame must still be as high as
 * the keys the keyboard draws, not as high as keys fitted to the page's half.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BackdropSplitSettingsTest {

    @Test
    fun aSettingsPageInSplitScreenFramesTheKeysOfTheWholeDisplay() {
        // A phone held upright: the keyboard's rows keep their whole height.
        applyScreen(Device.PHONE, Look.LIGHT)
        val style = KeyboardStyle()
        StylePrefs.save(ApplicationProvider.getApplicationContext(), style)
        KeyboardHarness(Look.LIGHT).use { keyboard ->
            keyboard.start(language = "en")
            val keys = keyboard.keysContainer
            val density = keys.resources.displayMetrics.density
            val inset = keys.paddingBottom - KeyboardSize.caseFramePx(style, density)

            // The settings page in the top half of the split: its own metrics are the half's.
            val settings = Robolectric.buildActivity(Activity::class.java).setup().get()
            val half = settings.resources.displayMetrics
            half.heightPixels = (SPLIT_HALF_DP * density).toInt()
            val display = KeyboardWindow.area(keyboard.service)
            assertTrue("the page is shorter than the display", half.heightPixels < display.heightPx)

            // The frame from the page asks for the keyboard's window: the same as the keyboard's own.
            val window = KeyboardWindow.area(settings)
            assertEquals(display, window)
            assertEquals(keys.height, KeyboardSize.backdropHeightPx(style, density, window.heightPx, inset))
            // From the page's own half, the keys would be fitted shorter than the keyboard draws them.
            assertNotEquals(keys.height, KeyboardSize.backdropHeightPx(style, density, half.heightPixels, inset))
            settings.finish()
        }
    }

    private companion object {
        /** About half of a 891dp phone, less the split's divider. */
        const val SPLIT_HALF_DP = 445
    }
}
