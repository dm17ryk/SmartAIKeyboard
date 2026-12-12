package com.github.dm17ryk.smartaikeyboard.screenshots

import com.github.dm17ryk.smartaikeyboard.engine.Emoticons
import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ime.Tool
import com.github.dm17ryk.smartaikeyboard.ui.ToolsGridView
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
    /** The strip offering the text forms of 🙂 on the Hebrew keys: ":)" reads left to right (#288). */
    EMOTICON_OFFER_HE("emoticon_offer_he", language = "he"),
    /** The Fix & style panel with "Your own" chosen (#328): the field and the recent instructions. */
    STYLE_OWN("style_own", keys = false),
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
            KeyboardScreen.EMOTICON_OFFER_HE ->
                keyboard.showSwapOffer(Emoticons.offerFor("🙂", fieldStart = true, emojiJustPut = true)!!)
            KeyboardScreen.STYLE_OWN -> keyboard.openStyleOwn(
                if (case.look == Look.RTL) listOf("תקצר ותהיה מנומס", "turn into a haiku", "explain like to a child")
                else listOf("make it shorter and polite", "turn into a haiku", "explain like to a child", "write a reply that says no"),
            )
            else -> Unit
        }
        val density = keyboard.input.resources.displayMetrics.density
        val window = keyboard.input.parent as android.view.View
        println(
            "keyboard-share ${case.image}: ${(keyboard.input.height / density).toInt()}dp of " +
                "${(window.height / density).toInt()}dp (${100 * keyboard.input.height / window.height}%)",
        )
        val problems = LayoutChecks.fitsWindow(keyboard.input) +
            (if (case.screen.keys) LayoutChecks.keys(keyboard.keysContainer, density)
            else LayoutChecks.clipped(keyboard.keysContainer) + LayoutChecks.texts(keyboard.keysContainer)) +
            if (case.screen == KeyboardScreen.TOOLS) toolTiles(keyboard, density) else emptyList()

        capture(keyboard.window, case.image)
        assertEquals("layout problems in ${case.image}", emptyList<String>(), problems)
    }

    /** Every tool has a tile, whole on screen or once scrolled to (#267); the grid's layout is printed. */
    private fun toolTiles(keyboard: KeyboardHarness, density: Float): List<String> {
        val grid = descendants(keyboard.keysContainer).filterIsInstance<ToolsGridView>().firstOrNull()
        val scroll = grid?.parent as? android.view.View
        if (grid != null && scroll != null) {
            val layout = grid.grid
            println(
                "tools-grid ${case.image}: ${layout.columns} columns x ${layout.rows} rows, tiles " +
                    "${(layout.tileHeight / density).toInt()}dp tall in ${(scroll.height / density).toInt()}dp" +
                    (if (layout.height + grid.paddingTop + grid.paddingBottom > scroll.height) ", scrolls" else ""),
            )
        }
        // Each tile is read as its tool's description, translated for the tools that have one (#289).
        val context = keyboard.keysContainer.context
        return LayoutChecks.toolTiles(keyboard.keysContainer, Tool.entries.map { it.description(context) }, density)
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
            val own = setOf(KeyboardScreen.LETTERS_EN, KeyboardScreen.LETTERS_HE, KeyboardScreen.EMOTICON_OFFER_HE, KeyboardScreen.STYLE_OWN)
            val rest = KeyboardScreen.entries.filter { it !in own }
                .flatMap { s -> Device.FEW.flatMap { d -> Look.LIGHT_DARK.map { KeyboardCase(s, d, it) } } }
            // The tools grid follows the window (#267): also the shortest window, right to left, and a
            // large font, whose rows do not all fit and scroll. The tool row in Hebrew too, right to left,
            // with its translated labels and the one-tap tools (#289).
            val tools = listOf(
                KeyboardCase(KeyboardScreen.TOOLS, Device.SPLIT, Look.LIGHT),
                KeyboardCase(KeyboardScreen.TOOLS, Device.PHONE, Look.RTL),
                KeyboardCase(KeyboardScreen.TOOLS, Device.PHONE, Look.LARGE_FONT),
                KeyboardCase(KeyboardScreen.TOOL_ROW, Device.PHONE, Look.RTL),
            )
            // The strip's emoticon offer, where it could turn around: Hebrew, right to left.
            val emoticonOffer = KeyboardCase(KeyboardScreen.EMOTICON_OFFER_HE, Device.PHONE, Look.RTL)
            // The Fix & style panel's own instruction (#328): light, dark and Hebrew, right to left.
            val styleOwn = listOf(Look.LIGHT, Look.DARK, Look.RTL).map { KeyboardCase(KeyboardScreen.STYLE_OWN, Device.PHONE, it) }
            return letters + rest + tools + emoticonOffer + styleOwn
        }
    }
}
