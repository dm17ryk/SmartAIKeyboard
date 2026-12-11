package com.github.dm17ryk.smartaikeyboard.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsPageTest {

    @Test
    fun `the learned words open from the dictionary page, not from the home list`() {
        assertEquals(SettingsPage.DICTIONARY, SettingsPage.LEARNED_WORDS.parent)
        assertFalse(SettingsPage.LEARNED_WORDS in SettingsPage.home)
        assertTrue(SettingsPage.DICTIONARY in SettingsPage.home)
    }

    @Test
    fun `the home list keeps its order`() {
        assertEquals(SettingsPage.entries.filter { it.parent == null }, SettingsPage.home)
        assertEquals(SettingsPage.THEMES, SettingsPage.home.first())
        assertEquals(SettingsPage.ABOUT, SettingsPage.home.last())
    }
}
