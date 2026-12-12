package com.github.dm17ryk.smartaikeyboard.llm

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The space and memory check before a model is added or run (#327). */
class ModelLimitsTest {
    private val gb = 1_000_000_000L

    @Test
    fun `a model fits when it leaves a gigabyte free`() {
        assertNull(ModelLimits.spaceProblem(2 * gb, 4 * gb))
        val message = ModelLimits.spaceProblem(2 * gb, 2 * gb + 100)
        assertNotNull(message)
        assertTrue(message!!, message.startsWith("Not enough space") && message.contains("2.0 GB"))
    }

    @Test
    fun `a model too big for the phone's memory is refused`() {
        // The default (4.8 GB) on an 8 GB phone, which Android reports as about 7.5 GB: allowed.
        assertNull(ModelLimits.memoryProblem(LlmModel.GEMMA4_E4B.sizeBytes, 7_500_000_000L))
        val message = ModelLimits.memoryProblem(7 * gb, 7_500_000_000L)
        assertNotNull(message)
        assertTrue(message!!, message.startsWith("Too big for this phone's memory"))
        // Unknown memory: not refused for it.
        assertNull(ModelLimits.memoryProblem(7 * gb, 0))
    }

    @Test
    fun `a stored model is checked for memory only`() {
        assertNull(ModelLimits.problem(2 * gb, freeBytes = 0, totalRamBytes = 8 * gb, stored = true))
        assertNotNull(ModelLimits.problem(2 * gb, freeBytes = 0, totalRamBytes = 8 * gb))
        assertNotNull(ModelLimits.problem(7 * gb, freeBytes = 100 * gb, totalRamBytes = 8 * gb))
    }
}
