package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Opening Settings at a setting and pointing it out (#260). */
class HighlightTest {

    @Test
    fun `the crash highlight lands on the Send crash reports automatically switch`() {
        val landing = Landing.of(pageName = null, highlightKey = "crash_auto_send", relayAvailable = true)
        assertEquals(Landing(SettingsPage.HELP, Highlight.CRASH_AUTO_SEND), landing)
        // The spotlight finds the switch by this label: the one CrashCard gives it.
        assertEquals(R.string.crash_relay_auto_switch, landing.highlight!!.label)
    }

    @Test
    fun `the highlight wins over a page extra`() {
        val landing = Landing.of(pageName = SettingsPage.THEMES.name, highlightKey = Highlight.CRASH_AUTO_SEND.key, relayAvailable = true)
        assertEquals(Landing(SettingsPage.HELP, Highlight.CRASH_AUTO_SEND), landing)
    }

    @Test
    fun `without a crash relay the page opens but nothing is pointed out`() {
        val landing = Landing.of(pageName = null, highlightKey = Highlight.CRASH_AUTO_SEND.key, relayAvailable = false)
        assertEquals(Landing(SettingsPage.HELP, null), landing)
    }

    @Test
    fun `an unknown key is ignored and the page extra decides`() {
        assertEquals(Landing(SettingsPage.AI, null), Landing.of(SettingsPage.AI.name, "no_such_switch", relayAvailable = true))
        assertEquals(Landing(null, null), Landing.of(null, null, relayAvailable = true))
        assertEquals(Landing(null, null), Landing.of("NO_SUCH_PAGE", null, relayAvailable = true))
    }

    @Test
    fun `every key is unique`() {
        assertEquals(Highlight.entries.size, Highlight.entries.map { it.key }.toSet().size)
        Highlight.entries.forEach { assertEquals(it, Highlight.byKey(it.key)) }
        assertNull(Highlight.byKey(null))
    }

    @Test
    fun `the step opens from Help & feedback and is not on the home list`() {
        assertEquals(SettingsPage.HELP, SettingsPage.HELP_US.parent)
        assertEquals(false, SettingsPage.HELP_US in SettingsPage.home)
    }
}
