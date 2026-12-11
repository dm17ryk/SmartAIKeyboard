package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InstallIdTest {
    private class MemorySlot(var value: String? = null) : IdSlot {
        var writes = 0
        override fun get(): String? = value
        override fun set(value: String) {
            this.value = value
            writes++
        }
    }

    private val ids = ArrayDeque(listOf(
        "11111111-2222-4333-8444-555555555555",
        "aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee",
    ))
    private val slot = MemorySlot()
    private val installId = InstallId(slot) { ids.removeFirst() }

    @Test
    fun `there is no id until debug mode first asks for one`() {
        assertNull(installId.current())
        assertEquals(0, slot.writes)
    }

    @Test
    fun `the id is made once and then kept`() {
        val first = installId.getOrCreate()
        assertEquals("11111111-2222-4333-8444-555555555555", first)
        assertEquals(first, installId.getOrCreate())
        assertEquals(first, installId.current())
        assertEquals(1, slot.writes)
    }

    @Test
    fun `a new install id replaces the old one`() {
        val old = installId.getOrCreate()
        val renewed = installId.renew()
        assertEquals("aaaaaaaa-bbbb-4ccc-8ddd-eeeeeeeeeeee", renewed)
        assertNotEquals(old, renewed)
        assertEquals(renewed, installId.current())
    }

    @Test
    fun `a new install id is not made when there was none`() {
        assertNull(installId.renew())
        assertNull(installId.current())
        assertEquals(0, slot.writes)
    }

    @Test
    fun `a damaged stored id is replaced`() {
        slot.value = "not an id/../x"
        assertNull(installId.current())
        assertEquals("11111111-2222-4333-8444-555555555555", installId.getOrCreate())
    }

    @Test
    fun `real ids are random lowercase UUIDs`() {
        val real = InstallId(MemorySlot())
        val a = real.getOrCreate()
        assertTrue(InstallId.isValid(a))
        assertNotEquals(a, InstallId(MemorySlot()).getOrCreate())
        assertFalse(InstallId.isValid("ABCDEF01-2345-4789-8BCD-EF0123456789"))
        assertFalse(InstallId.isValid(""))
    }
}
