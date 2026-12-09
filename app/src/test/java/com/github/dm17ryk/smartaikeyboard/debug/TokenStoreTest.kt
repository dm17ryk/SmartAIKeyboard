package com.github.dm17ryk.smartaikeyboard.debug

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TokenStoreTest {

    /** Stands in for the Keystore cipher; [broken] makes every call fail, like a lost key or a passing error. */
    private class FakeCipher(var broken: Boolean = false) : SecretCipher {
        /** Runs inside [encrypt], to change things while an encryption is under way. */
        var duringEncrypt: () -> Unit = {}
        override fun encrypt(plain: String): String? {
            duringEncrypt()
            return if (broken) null else "sealed:" + plain.reversed()
        }
        override fun decrypt(sealed: String) =
            if (broken || !sealed.startsWith("sealed:")) null else sealed.removePrefix("sealed:").reversed()

        /** Each [keepOnly] call, in order. */
        val kept = ArrayList<String?>()
        override fun keepOnly(sealed: String?) { kept += sealed }
    }

    /** [failing] makes writes fail, like a full disk. */
    private class MapSlots(val map: MutableMap<String, String> = HashMap(), var failing: Boolean = false) : SecretSlots {
        override fun get(key: String) = map[key]
        override fun put(values: Map<String, String?>): Boolean {
            if (failing) return false
            values.forEach { (k, v) -> if (v == null) map.remove(k) else map[k] = v }
            return true
        }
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
    fun undecryptableTokenReadsAsEmptyButIsKept() {
        store.write("ghp_secret123456")
        cipher.broken = true
        assertEquals("", store.read())
        assertTrue(store.isSaved())
        cipher.broken = false // a passing error: the token is still there
        assertEquals("ghp_secret123456", store.read())
    }

    @Test
    fun failedSaveKeepsTheSavedToken() {
        store.write("ghp_secret123456")
        cipher.broken = true
        assertFalse(store.write("ghp_new987654321"))
        cipher.broken = false
        assertEquals("ghp_secret123456", store.read())
    }

    @Test
    fun oldKeysGoOnlyAfterTheNewValueIsStored() {
        store.write("ghp_secret123456")
        assertEquals(listOf(slots.map[TokenStore.KEY_SEALED]), cipher.kept)
        store.write("")
        assertEquals(null, cipher.kept.last())
        slots.failing = true
        assertFalse(store.write("ghp_new987654321"))
        assertEquals(2, cipher.kept.size) // nothing stored, so no key is dropped
    }

    @Test
    fun migrationDropsOldKeysOnlyOnceStored() {
        slots.map[TokenStore.KEY_PLAIN] = "ghp_legacy123456"
        slots.failing = true
        assertEquals("ghp_legacy123456", store.read())
        assertTrue(cipher.kept.isEmpty())
        slots.failing = false
        store.read()
        assertEquals(listOf(slots.map[TokenStore.KEY_SEALED]), cipher.kept)
    }

    @Test
    fun damagedDataReadsAsEmpty() {
        slots.map[TokenStore.KEY_SEALED] = "garbage"
        assertEquals("", store.read())
    }

    @Test
    fun saveDuringMigrationIsNotOverwrittenByTheOldToken() {
        slots.map[TokenStore.KEY_PLAIN] = "ghp_legacy123456"
        val saver = Thread { TokenStore(slots, FakeCipher()).write("ghp_new987654321") }
        cipher.duringEncrypt = {
            cipher.duringEncrypt = {}
            saver.start()
            // With the lock, the save blocks until this migration is done; without it, it finishes first.
            val deadline = System.nanoTime() + WAIT_NS
            while (saver.state != Thread.State.BLOCKED && saver.state != Thread.State.TERMINATED &&
                System.nanoTime() < deadline
            ) Thread.yield()
        }
        store.read()
        saver.join(JOIN_MS)
        assertFalse("the save never finished", saver.isAlive)
        assertEquals("ghp_new987654321", store.read())
    }

    @Test
    fun storedFormIsParsedOnlyWhenWellFormed() {
        assertEquals(KeystoreCipher.Sealed(2, "aXY=", "ZGF0YQ=="), KeystoreCipher.parse("v1:2:aXY=:ZGF0YQ=="))
        listOf(
            "", "v1:", "v1:0:aXY=", "v1:0:aXY=:", "v1:0::ZGF0YQ==", "v2:0:aXY=:ZGF0YQ==", "v1:0:a:b:c",
            "v1:aXY=:ZGF0YQ==", "v1:-1:aXY=:ZGF0YQ==", "v1:x:aXY=:ZGF0YQ==",
        ).forEach {
            assertNull(it, KeystoreCipher.parse(it))
        }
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

    private companion object {
        const val WAIT_NS = 5_000_000_000L
        const val JOIN_MS = 5_000L
    }
}
