package com.github.dm17ryk.smartaikeyboard.llm

import android.os.PowerManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThermalPolicyTest {
    private val asked = 600

    @Test
    fun `the levels are the values PowerManager reports`() {
        assertEquals(PowerManager.THERMAL_STATUS_NONE, ThermalPolicy.NONE)
        assertEquals(PowerManager.THERMAL_STATUS_LIGHT, ThermalPolicy.LIGHT)
        assertEquals(PowerManager.THERMAL_STATUS_MODERATE, ThermalPolicy.MODERATE)
        assertEquals(PowerManager.THERMAL_STATUS_SEVERE, ThermalPolicy.SEVERE)
        assertEquals(PowerManager.THERMAL_STATUS_CRITICAL, ThermalPolicy.CRITICAL)
        assertEquals(PowerManager.THERMAL_STATUS_EMERGENCY, ThermalPolicy.EMERGENCY)
        assertEquals(PowerManager.THERMAL_STATUS_SHUTDOWN, ThermalPolicy.SHUTDOWN)
    }

    @Test
    fun `a cool phone runs at full speed with the answer it asked for`() {
        for (status in listOf(ThermalPolicy.NONE, ThermalPolicy.LIGHT)) {
            val limits = ThermalPolicy.limits(status, asked)
            assertEquals(ThermalPolicy.Limits(true, ThermalPolicy.FULL_THREADS, asked), limits)
            assertFalse(limits.slowed)
            assertFalse(ThermalPolicy.tooHot(status))
            assertFalse(ThermalPolicy.unloadWhenHidden(status))
        }
    }

    @Test
    fun `a warm phone runs with fewer threads and a shorter answer`() {
        val limits = ThermalPolicy.limits(ThermalPolicy.MODERATE, asked)
        assertTrue(limits.allowed)
        assertTrue(limits.slowed)
        assertTrue(limits.threads < ThermalPolicy.FULL_THREADS)
        assertEquals(ThermalPolicy.WARM_MAX_TOKENS, limits.maxTokens)
        assertTrue(limits.maxTokens < asked)
        assertFalse(ThermalPolicy.tooHot(ThermalPolicy.MODERATE))
        assertTrue(ThermalPolicy.unloadWhenHidden(ThermalPolicy.MODERATE))
    }

    @Test
    fun `a warm phone keeps an answer that is already short`() {
        assertEquals(100, ThermalPolicy.limits(ThermalPolicy.MODERATE, 100).maxTokens)
    }

    @Test
    fun `a hot phone runs nothing and stops a running answer`() {
        for (status in ThermalPolicy.SEVERE..ThermalPolicy.SHUTDOWN) {
            val limits = ThermalPolicy.limits(status, asked)
            assertFalse(limits.allowed)
            assertFalse(limits.slowed)
            assertEquals(0, limits.maxTokens)
            assertTrue(ThermalPolicy.tooHot(status))
            assertTrue(ThermalPolicy.unloadWhenHidden(status))
        }
    }

    @Test
    fun `heating up and cooling down goes back to full speed with no restart`() {
        val walk = listOf(
            ThermalPolicy.NONE, ThermalPolicy.LIGHT, ThermalPolicy.MODERATE, ThermalPolicy.SEVERE,
            ThermalPolicy.CRITICAL, ThermalPolicy.MODERATE, ThermalPolicy.LIGHT, ThermalPolicy.NONE,
        )
        val seen = walk.map { ThermalPolicy.limits(it, asked) }
        assertEquals(
            listOf(4, 4, 2, 0, 0, 2, 4, 4),
            seen.map { it.threads },
        )
        assertEquals(
            listOf(asked, asked, 256, 0, 0, 256, asked, asked),
            seen.map { it.maxTokens },
        )
        assertEquals(ThermalPolicy.limits(ThermalPolicy.NONE, asked), seen.last())
    }

    @Test
    fun `an unknown status above the scale counts as hot, below it as cool`() {
        assertFalse(ThermalPolicy.limits(7, asked).allowed)
        assertEquals(ThermalPolicy.FULL_THREADS, ThermalPolicy.limits(-1, asked).threads)
    }

    @Test
    fun `the debug log names every level`() {
        assertEquals(
            listOf("none", "light", "moderate", "severe", "critical", "emergency", "shutdown"),
            (ThermalPolicy.NONE..ThermalPolicy.SHUTDOWN).map { ThermalPolicy.name(it) },
        )
        assertEquals("unknown(9)", ThermalPolicy.name(9))
    }

    @Test
    fun `the hot message tells the user to wait`() {
        assertTrue(ThermalPolicy.HOT_MESSAGE.contains("hot"))
        assertTrue(ThermalPolicy.HOT_MESSAGE.contains("minute"))
    }
}
