package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.graphics.Rect
import android.view.WindowInsets
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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
import org.robolectric.shadows.ShadowLooper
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

    @Test
    fun aSettingsPageWithNoNavigationBarUnderItFramesTheKeysWithTheDisplaysBar() {
        applyScreen(Device.PHONE, Look.LIGHT)
        val style = KeyboardStyle()
        StylePrefs.save(ApplicationProvider.getApplicationContext(), style)
        KeyboardHarness(Look.LIGHT).use { keyboard ->
            keyboard.start(language = "en")
            val keys = keyboard.keysContainer
            val density = keys.resources.displayMetrics.density
            val nav = (NAV_BAR_DP * density).toInt()
            // The keyboard sits at the display's bottom, over the navigation bar: it keeps room for it.
            ViewCompat.dispatchApplyWindowInsets(
                keys,
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, nav)).build(),
            )
            keys.requestLayout()
            ShadowLooper.idleMainLooper()
            assertEquals(nav + KeyboardSize.caseFramePx(style, density), keys.paddingBottom)

            // The display, as the settings page's largest window reports it: the bar at its bottom.
            val own = KeyboardWindow.area(keyboard.service)
            val display = KeyboardWindow.fromLargestWindow(
                Rect(0, 0, own.widthPx, own.heightPx + nav),
                WindowInsets.Builder()
                    .setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), android.graphics.Insets.of(0, 0, 0, nav))
                    .build(),
            )
            assertEquals(KeyboardWindow.Area(own.widthPx, own.heightPx, nav), display)

            // A page in the top half of a split screen has no bar under it: its own bottom inset is 0.
            val pageNav = 0
            assertEquals(keys.height, KeyboardSize.backdropHeightPx(style, density, display, pageNav))
            assertEquals(keys.width / keys.height.toFloat(), KeyboardSize.backdropAspect(style, display, density, pageNav), 0.0001f)
            // With the page's own inset, as before (the display's bar unknown), the frame would be the bar's height too low.
            assertEquals(keys.height - nav, KeyboardSize.backdropHeightPx(style, density, display.copy(navBottomPx = null), pageNav))
        }
    }

    private companion object {
        /** A navigation bar with buttons. */
        const val NAV_BAR_DP = 48

        /** About half of a 891dp phone, less the split's divider. */
        const val SPLIT_HALF_DP = 445
    }
}
