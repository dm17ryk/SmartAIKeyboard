package com.github.dm17ryk.smartaikeyboard.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ime.Tool
import com.github.dm17ryk.smartaikeyboard.ui.KeyboardSize
import com.github.dm17ryk.smartaikeyboard.ui.theme.CaseDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardCase
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** What is shown above the navigation bar: the letters, one-handed, or a panel in their place. */
enum class NavBarScreen(val id: String) { LETTERS("letters"), ONE_HANDED("one_handed"), EDIT_PANEL("edit_panel") }

data class NavBarCase(val case: KeyboardCase, val look: Look, val screen: NavBarScreen = NavBarScreen.LETTERS) {
    /** The image, under app/src/test/screenshots. */
    val image: String get() = "keyboard/case_nav_bar/phone_${screen.id}_${case.name.lowercase()}_${look.id}"

    override fun toString() = image
}

/**
 * A keyboard with a case above a navigation bar (#323): the case closes above the bar, with its whole
 * bottom rim in sight, and the strip behind the bar has the keyboard's deck color. The keys keep the
 * place they have without a bar, one frame above the case's bottom edge.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CaseNavBarScreenshotTest(private val case: NavBarCase) {

    @get:Rule
    val relay = RelayShown()

    @Test
    fun caseClosesAboveTheNavigationBar() {
        applyScreen(Device.PHONE, case.look)
        val style = KeyboardStyle(entrance = false).withCase(case.case)
        StylePrefs.save(ApplicationProvider.getApplicationContext(), style)
        KeyboardHarness(case.look).use { keyboard ->
            keyboard.start(
                language = "en",
                oneHanded = if (case.screen == NavBarScreen.ONE_HANDED) OneHandedMode.RIGHT else OneHandedMode.OFF,
            )
            if (case.screen == NavBarScreen.EDIT_PANEL) keyboard.useTool(Tool.EDIT)
            val keys = keyboard.keysContainer
            val density = keys.resources.displayMetrics.density
            val frame = KeyboardSize.caseFramePx(style, density)
            val firstTop = keys.getChildAt(0).top

            val nav = (NAV_BAR_DP * density).toInt()
            ViewCompat.dispatchApplyWindowInsets(
                keyboard.input,
                WindowInsetsCompat.Builder().setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, nav)).build(),
            )
            keyboard.input.requestLayout()
            idle()

            // The keys keep their place and their room above the bar.
            assertEquals(nav + frame, keys.paddingBottom)
            assertEquals("the first row moved", firstTop, keys.getChildAt(0).top)
            val drawable = keys.background as CaseDrawable
            assertEquals(nav, drawable.bottomInsetPx)

            // The strip behind the bar is the deck; the case's bottom rim is drawn right above it.
            val drawn = Bitmap.createBitmap(keys.width, keys.height, Bitmap.Config.ARGB_8888)
            keys.draw(Canvas(drawn))
            val x = keys.width / 2
            val deck = StylePrefs.loadShown(keys.context).theme.deck
            assertEquals("the strip behind the bar", deck, drawn.getPixel(x, keys.height - nav / 2))
            assertNotEquals("the case's bottom rim", deck, drawn.getPixel(x, keys.height - nav - frame / 2))

            capture(keyboard.window, case.image)
        }
    }

    companion object {
        /** A navigation bar with buttons; a gesture bar is lower, and drawn the same way. */
        const val NAV_BAR_DP = 48

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<NavBarCase> {
            // Every case style, light and dark; one-handed and a panel with the aluminium case.
            val cased = KeyboardCase.entries.filter { it != KeyboardCase.NONE }
            return cased.flatMap { c -> Look.LIGHT_DARK.map { NavBarCase(c, it) } } +
                Look.LIGHT_DARK.flatMap { look ->
                    listOf(NavBarScreen.ONE_HANDED, NavBarScreen.EDIT_PANEL).map { NavBarCase(KeyboardCase.ALUMINIUM, look, it) }
                }
        }
    }
}
