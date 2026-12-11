package com.github.dm17ryk.smartaikeyboard.screenshots

import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ime.Tool
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** What the keyboard shows in an image, and in which layout language. */
enum class KeyboardScreen(val id: String, val language: String = "en", val keys: Boolean = true) {
    LETTERS_EN("letters_en"),
    LETTERS_HE("letters_he", language = "he"),
    LETTERS_RU("letters_ru", language = "ru"),
    DIGITS("digits"),
    SYMBOLS("symbols"),
    ONE_HANDED("one_handed"),
    EMOJI("emoji", keys = false),
    /** Every tool as a tile: the toolbar's grid button. */
    TOOLS("tools", keys = false),
    /** The open tool row above the keys: X, the pinned tools (#289's defaults), More, Hide. */
    TOOL_ROW("tool_row"),
    /** One tool's panel in place of the keys: the editing panel. */
    EDIT_PANEL("edit_panel", keys = false),
}

data class KeyboardCase(val screen: KeyboardScreen, val device: Device, val look: Look) {
    /** The image, under app/src/test/screenshots. */
    val image: String get() = "keyboard/${screen.id}/${device.id}_${look.id}"

    override fun toString() = image
}

/**
 * The keyboard as it looks on phones and tablets, upright and turned, in split screen, light and
 * dark, in Hebrew (right to left) and with a large font (#261). See docs/screenshot-tests.md.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class KeyboardScreenshotTest(private val case: KeyboardCase) {

    @get:Rule
    val relay = RelayShown()

    @Test
    fun keyboard() {
        applyScreen(case.device, case.look)
        // Closed after the image, also when it or a check fails: the service's threads stop.
        KeyboardHarness(case.look).use { draw(it) }
    }

    private fun draw(keyboard: KeyboardHarness) {
        keyboard.start(
            language = case.screen.language,
            oneHanded = if (case.screen == KeyboardScreen.ONE_HANDED) OneHandedMode.RIGHT else OneHandedMode.OFF,
        )
        when (case.screen) {
            KeyboardScreen.DIGITS -> keyboard.showDigits()
            KeyboardScreen.SYMBOLS -> keyboard.showSymbols()
            KeyboardScreen.EMOJI -> keyboard.openEmoji()
            KeyboardScreen.TOOLS -> keyboard.openTools()
            KeyboardScreen.TOOL_ROW -> keyboard.openToolRow()
            KeyboardScreen.EDIT_PANEL -> keyboard.useTool(Tool.EDIT)
            else -> Unit
        }
        val density = keyboard.input.resources.displayMetrics.density
        val window = keyboard.input.parent as android.view.View
        println(
            "keyboard-share ${case.image}: ${(keyboard.input.height / density).toInt()}dp of " +
                "${(window.height / density).toInt()}dp (${100 * keyboard.input.height / window.height}%)",
        )
        val problems = LayoutChecks.fitsWindow(keyboard.input) +
            if (case.screen.keys) LayoutChecks.keys(keyboard.keysContainer, density)
            else LayoutChecks.clipped(keyboard.keysContainer) + LayoutChecks.texts(keyboard.keysContainer)

        capture(keyboard.window, case.image)
        assertEquals("layout problems in ${case.image}", emptyList<String>(), problems)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<KeyboardCase> {
            // The letters in full: every device, light, dark and a large font; Hebrew right to left.
            val letters = Device.ALL.flatMap { d ->
                listOf(Look.LIGHT, Look.DARK, Look.LARGE_FONT).map { KeyboardCase(KeyboardScreen.LETTERS_EN, d, it) } +
                    KeyboardCase(KeyboardScreen.LETTERS_HE, d, Look.RTL)
            }
            // The rest on fewer devices, light and dark, so the images stay reviewable.
            val rest = KeyboardScreen.entries.filter { it != KeyboardScreen.LETTERS_EN && it != KeyboardScreen.LETTERS_HE }
                .flatMap { s -> Device.FEW.flatMap { d -> Look.LIGHT_DARK.map { KeyboardCase(s, d, it) } } }
            // The tools in Hebrew too, right to left, with their translated labels (#289).
            val toolsRtl = listOf(KeyboardScreen.TOOLS, KeyboardScreen.TOOL_ROW).map { KeyboardCase(it, Device.PHONE, Look.RTL) }
            return letters + rest + toolsRtl
        }
    }
}
