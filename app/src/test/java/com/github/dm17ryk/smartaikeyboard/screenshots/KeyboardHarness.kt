package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.graphics.Color
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.ime.AppLanguages
import com.github.dm17ryk.smartaikeyboard.ime.LlmKeyboardService
import com.github.dm17ryk.smartaikeyboard.ime.OneHandedMode
import com.github.dm17ryk.smartaikeyboard.ime.Tool
import com.github.dm17ryk.smartaikeyboard.settings.TypingPrefs
import org.robolectric.Robolectric

/**
 * The real keyboard (#261) without a phone: Robolectric starts [LlmKeyboardService], which builds its
 * input view as on a phone, and the view is shown at the bottom of an empty window as wide as the
 * screen, where the input method window puts it. Above it, a plain color stands for the app.
 *
 * Pages and panels open through the service's own private methods (found by name, so a renamed
 * method fails here with its name): a test has no editor connection to send the keys' taps through.
 */
class KeyboardHarness(private val look: Look) {
    lateinit var service: LlmKeyboardService
        private set
    lateinit var window: Activity
        private set
    /** The input view: one-handed strip, toolbar and keys. */
    lateinit var input: View
        private set

    /** Where the keys are built, or a panel shown in their place. */
    val keysContainer: LinearLayout get() = input.findViewById(R.id.keyboard_container)

    /** Starts the keyboard in a text field, in [language] (a layout code such as "en"). */
    fun start(language: String, oneHanded: OneHandedMode = OneHandedMode.OFF) {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        // The language a new field opens in: the one used last (#147).
        AppLanguages.of(app).remember(null, language)
        TypingPrefs(app).oneHanded = oneHanded

        service = Robolectric.buildService(LlmKeyboardService::class.java).create().get()
        input = service.onCreateInputView()
        window = Robolectric.buildActivity(Activity::class.java).setup().get()
        val screen = FrameLayout(window).apply { setBackgroundColor(if (look.dark) APP_DARK else APP_LIGHT) }
        screen.addView(input, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT, Gravity.BOTTOM))
        window.setContentView(screen)
        idle()

        val field = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            imeOptions = EditorInfo.IME_ACTION_SEND
            packageName = "com.example.notes"
        }
        service.onStartInput(field, false)
        service.onStartInputView(field, false)
        idle()
        check(keysContainer.childCount > 0) { "no keys were built" }
    }

    /** The digits page ("123"). */
    fun showDigits() = showMode("NUM")

    /** The symbols page ("{&="). */
    fun showSymbols() = showMode("SYM")

    /** The emoji panel, once the emoji list has loaded (off the main thread). */
    fun openEmoji() {
        idleUntil("the emoji list") { field("emojiGroups") != null }
        call("openEmoji")
        idle()
    }

    /** Every tool as a tile (the toolbar's grid button). */
    fun openTools() {
        call("openTools")
        idle()
    }

    /** A tool, as its tile or toolbar button does it. */
    fun useTool(tool: Tool) {
        call("useTool", tool)
        idle()
    }

    private fun showMode(name: String) {
        val mode = LlmKeyboardService::class.java.getDeclaredField("mode").apply { isAccessible = true }
        val value = mode.type.enumConstants.first { (it as Enum<*>).name == name }
        mode.set(service, value)
        call("rerender")
        idle()
    }

    private fun field(name: String): Any? =
        LlmKeyboardService::class.java.getDeclaredField(name).apply { isAccessible = true }.get(service)

    private fun call(name: String, vararg args: Any) {
        val method = LlmKeyboardService::class.java.declaredMethods
            .firstOrNull { it.name == name && it.parameterCount == args.size }
            ?: error("LlmKeyboardService has no method $name with ${args.size} arguments: update the screenshot harness")
        method.isAccessible = true
        method.invoke(service, *args)
    }

    companion object {
        /** The app behind the keyboard: plain, so the keyboard's own edges show. */
        private val APP_LIGHT = Color.rgb(0xEE, 0xEE, 0xEE)
        private val APP_DARK = Color.rgb(0x20, 0x20, 0x20)
    }
}
