package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.content.Context
import android.hardware.display.DisplayManager
import android.view.Display
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.dm17ryk.smartaikeyboard.ui.KeyboardWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [KeyboardWindow] before Android 11 (#263), where no largest window is known: the keyboard's area and
 * the navigation bar under it come from the display, also for a settings page in split screen.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [29])
class KeyboardWindowOldAndroidTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val display: Display get() = app.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)

    @Test
    @Config(qualifiers = "w411dp-h891dp-port-xxhdpi")
    fun aPageInTheTopHalfOfASplitGetsTheDisplaysAreaAndBar() {
        val nav = 48 * 3
        val real = 891 * 3
        shadowOf(display).setRealHeight(real)
        shadowOf(display).setHeight(real - nav)

        // The settings page in the top half of a split screen: its own metrics are its half.
        val page = Robolectric.buildActivity(Activity::class.java).setup().get()
        page.resources.displayMetrics.heightPixels = 445 * 3

        val area = KeyboardWindow.area(page)
        assertEquals(real - nav, area.heightPx)
        assertEquals(nav, area.navBottomPx)
        // The keyboard's side (not an activity) gets the same.
        assertEquals(area, KeyboardWindow.area(app))
    }

    @Test
    @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun aTurnedPhonesBarAtTheSideIsNotUnderTheKeys() {
        val height = 411 * 3
        shadowOf(display).setRealHeight(height)
        shadowOf(display).setHeight(height)
        val page = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertEquals(0, KeyboardWindow.area(page).navBottomPx)
    }

    @Test
    @Config(sdk = [28], qualifiers = "w411dp-h891dp-port-xxhdpi")
    fun onAndroid9ANotchTheKeyboardCannotSeeIsNotCountedAsBar() {
        // The system's own navigation bar height, as the framework sizes it.
        val res = android.content.res.Resources.getSystem()
        val systemBar = res.getDimensionPixelSize(res.getIdentifier("navigation_bar_height", "dimen", "android"))
        assertTrue(systemBar > 0)
        // A notched phone: the apps' area leaves out the bar and an 80 px notch.
        val real = 891 * 3
        shadowOf(display).setRealHeight(real)
        shadowOf(display).setHeight(real - systemBar - 80)

        // The keyboard's side has no activity, so no insets with the cutout: the bar is the system's
        // height, not the bar and the notch together.
        assertEquals(systemBar, KeyboardWindow.area(app).navBottomPx)
    }
}
