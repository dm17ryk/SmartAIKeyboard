package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenStoreTest {

    /** Stands in for the Keystore cipher; [broken] makes every call fail, like a lost key. */
    private class FakeCipher(var broken: Boolean = false) : SecretCipher {
        override fun encrypt(plain: String) = if (broken) null else "sealed:" + plain.reversed()
        override fun decrypt(sealed: String) =
            if (broken || !sealed.startsWith("sealed:")) null else sealed.removePrefix("sealed:").reversed()
    }

    private class MapSlots(val map: MutableMap<String, String> = HashMap()) : SecretSlots {
        override fun get(key: String) = map[key]
        override fun put(values: Map<String, String?>) =
            values.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
    }

    private val slots = MapSlots()
    private val cipher = FakeCipher()
    private val store = TokenStore(slots, cipher)

    @Test
    fun savedTokenReadsBackAndIsNotStoredInPlainText() {
        assertTrue(store.write("  ghp_secret123456  "))
        assertEquals("ghp_secret123456", store.read())
        assertTrue(store.isSaved())
        assertFalse(slots.map.values.any { it.contains("ghp_secret123456") })
        assertNull(slots.map[TokenStore.KEY_PLAIN])
    }

    @Test
    fun plainTokenFromAnOlderBuildIsEncryptedOnFirstRead() {
        slots.map[TokenStore.KEY_PLAIN] = "ghp_legacy123456"
        assertEquals("ghp_legacy123456", store.read())
        assertNull(slots.map[TokenStore.KEY_PLAIN])
        assertEquals("sealed:" + "ghp_legacy123456".reversed(), slots.map[TokenStore.KEY_SEALED])
        assertEquals("ghp_legacy123456", store.read())
    }

    @Test
    fun plainTokenStaysUsableWhenItCannotBeEncryptedYet() {
        slots.map[TokenStore.KEY_PLAIN] = "ghp_legacy123456"
        cipher.broken = true
        assertEquals("ghp_legacy123456", store.read())
        assertEquals("ghp_legacy123456", slots.map[TokenStore.KEY_PLAIN])
        cipher.broken = false
        assertEquals("ghp_legacy123456", store.read())
        assertNull(slots.map[TokenStore.KEY_PLAIN])
    }

    @Test
    fun lostKeyReadsAsEmpty() {
        store.write("ghp_secret123456")
        cipher.broken = true
        assertEquals("", store.read())
    }

    @Test
    fun failedEncryptionSavesNothing() {
        cipher.broken = true
        assertFalse(store.write("ghp_secret123456"))
        assertTrue(slots.map.isEmpty())
        assertFalse(store.isSaved())
    }

    @Test
    fun blankTokenDeletesBothCopies() {
        slots.map[TokenStore.KEY_PLAIN] = "old"
        store.write("ghp_secret123456")
        slots.map[TokenStore.KEY_PLAIN] = "old"
        assertTrue(store.write("   "))
        assertTrue(slots.map.isEmpty())
        assertEquals("", store.read())
        assertFalse(store.isSaved())
    }

    @Test
    fun maskShowsOnlyTheLastFourCharactersOfALongToken() {
        assertEquals("••••3456", TokenStore.masked("ghp_secret123456"))
        assertEquals("••••", TokenStore.masked("short"))
    }
}
