package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme
import com.github.dm17ryk.smartaikeyboard.ui.theme.ThemeMode
import com.github.dm17ryk.smartaikeyboard.ui.theme.Themes
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode

/**
 * Both sides of a gallery theme (#311): the English letters as the keyboard draws them in Light mode,
 * above the same keys in Dark mode, on a phone. One image per theme, in
 * `keyboard/theme_sides/phone_<theme id>.png`, so every side of every theme is seen.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThemeSidesScreenshotTest(private val id: String) {

    private val theme: KeyboardTheme = Themes.ALL.single { it.id == id }

    @get:Rule
    val relay = RelayShown()

    @Test
    fun sides() {
        applyScreen(Device.PHONE, Look.LIGHT)
        Robolectric.buildActivity(Activity::class.java).use { controller ->
            val activity = controller.setup().get()
            // As tall as the two keyboards: the image holds nothing else.
            val sheet = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            activity.setContentView(FrameLayout(activity).apply { addView(sheet, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) })
            val shown = listOf(ThemeMode.LIGHT, ThemeMode.DARK).map { mode ->
                // Picked in the gallery (a skin brings its keys and case), then shown in [mode].
                val style = KeyboardStyle(entrance = false).withTheme(theme).copy(themeMode = mode).shown(systemNight = false)
                sheet.addView(TextView(activity).apply {
                    text = "${theme.name} · ${mode.title}"
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(16, 8, 16, 8)
                })
                val keys = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
                sheet.addView(keys)
                DynamicKeyboardView(activity) { }.apply {
                    this.style = style
                    buildInto(keys, KeyboardLoader.load(activity, R.xml.layout_en_qwerty))
                    pauseLights()
                }
                style.theme
            }
            idle()
            assertEquals("${theme.id}: light, then dark", listOf(false, true), shown.map { it.dark })
            sheet.captureRoboImage("keyboard/theme_sides/phone_${theme.id}.png", screenshotOptions)
        }
        idle()
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<String> = Themes.ALL.map { it.id }
    }
}
