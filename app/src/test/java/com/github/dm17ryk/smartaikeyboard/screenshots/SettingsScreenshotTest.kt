package com.github.dm17ryk.smartaikeyboard.screenshots

import android.content.Context
import android.content.Intent
import android.widget.ScrollView
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.feedback.CrashInfo
import com.github.dm17ryk.smartaikeyboard.feedback.CrashKind
import com.github.dm17ryk.smartaikeyboard.settings.SettingsActivity
import com.github.dm17ryk.smartaikeyboard.settings.SettingsPage
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode

/** A page of Settings in an image; [crash] keeps a crash first, so home shows its card. */
enum class SettingsScreen(val id: String, val page: SettingsPage?, val crash: Boolean = false) {
    HOME("home", null),
    CRASH_CARD("crash_card", null, crash = true),
    HELP("help", SettingsPage.HELP),
    ABOUT("about", SettingsPage.ABOUT),
}

data class SettingsCase(val screen: SettingsScreen, val device: Device, val look: Look) {
    /** The image, under app/src/test/screenshots. */
    val image: String get() = "settings/${screen.id}/${device.id}_${look.id}"

    override fun toString() = image
}

/** Settings on phones and tablets, upright and turned, in split screen, light, dark, Hebrew and a large font (#261). */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SettingsScreenshotTest(private val case: SettingsCase) {

    @Test
    fun settings() {
        applyScreen(case.device, case.look)
        val app = ApplicationProvider.getApplicationContext<Context>()
        if (case.screen.crash) CrashCatcher.store(app).save(CRASH)
        val intent = Intent(app, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, case.screen.page?.name)
        val activity = Robolectric.buildActivity(SettingsActivity::class.java, intent).setup().get()
        idle()
        if (case.screen.crash) {
            // The card is drawn once the kept crashes are read, off the main thread.
            idleUntil("the crash card") {
                descendants(activity.window.decorView).any { it is TextView && it.isShown && it.text.contains("stopped unexpectedly") }
            }
        }
        capture(activity, case.image)

        // After the image: the check scrolls the page.
        val density = activity.resources.displayMetrics.density
        val scroll = descendants(activity.window.decorView).filterIsInstance<ScrollView>().first()
        val problems = LayoutChecks.page(scroll, density)
        assertEquals("layout problems in ${case.image}", emptyList<String>(), problems)
    }

    companion object {
        /** A crash as the card shows it: made up, at a fixed time. */
        private val CRASH = CrashInfo(
            kind = CrashKind.JAVA,
            time = 1_767_268_800_000L, // 2026-01-01 12:00 UTC
            version = "1.0.0 (build 10000)",
            device = "Example phone, Android 15 (API 35)",
            process = "app",
            title = "IllegalStateException",
            trace = "java.lang.IllegalStateException\n\tat com.example.Example.run(Example.kt:1)",
            dump = "memory: 120 MB",
        )

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases(): List<SettingsCase> {
            // Home in full: every device and every look.
            val home = Device.ALL.flatMap { d -> Look.ALL.map { SettingsCase(SettingsScreen.HOME, d, it) } }
            val rest = SettingsScreen.entries.filter { it != SettingsScreen.HOME }
                .flatMap { s -> Device.FEW.flatMap { d -> Look.LIGHT_DARK.map { SettingsCase(s, d, it) } } }
            return home + rest
        }
    }
}
