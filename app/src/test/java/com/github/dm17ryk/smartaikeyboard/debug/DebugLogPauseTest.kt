package com.github.dm17ryk.smartaikeyboard.debug

import com.github.dm17ryk.smartaikeyboard.about.FeatureUse
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What DebugLog counts for the test guide (#223) while a password or private field keeps it paused. */
class DebugLogPauseTest {

    @After
    fun unpause() {
        DebugLog.paused = false
    }

    private fun uses(name: String): Int? = FeatureUse.snapshot()[name]?.count

    @Test
    fun `a settings page opened while paused still counts as tried`() {
        DebugLog.paused = true
        DebugLog.textFreeEvent("settings_pause_test_themes")
        assertEquals(1, uses("settings_pause_test_themes"))
        assertTrue("the keyboard's pause is left as it was", DebugLog.paused)
    }

    @Test
    fun `a keyboard event while paused is still dropped`() {
        DebugLog.paused = true
        DebugLog.event("pause_test_key", "text" to "secret")
        assertNull(uses("pause_test_key"))
    }

    @Test
    fun `a keyboard event counts once the pause ends`() {
        DebugLog.event("pause_test_unpaused")
        assertEquals(1, uses("pause_test_unpaused"))
    }
}
