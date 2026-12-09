package com.github.dm17ryk.smartaikeyboard.debug

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

/** The real Android Keystore cipher, under its own alias so the app's token key is not touched. */
@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val cipher = KeystoreCipher(ALIAS)

    @After
    fun dropKey() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(ALIAS)

    @Test
    fun roundTripWithAFreshIvEachTime() {
        val first = cipher.encrypt(TOKEN)!!
        val second = cipher.encrypt(TOKEN)!!
        assertNotEquals(first, second)
        assertFalse(first.contains(TOKEN))
        assertEquals(TOKEN, cipher.decrypt(first))
        assertEquals(TOKEN, cipher.decrypt(second))
        assertTrue(cipher.hasKey())
    }

    @Test
    fun damagedOrForeignDataDecryptsToNull() {
        val (iv, data) = KeystoreCipher.parse(cipher.encrypt(TOKEN)!!)!!
        listOf("garbage", "v1:$iv:", "v1:$iv:${data.reversed()}", "v1:!!:$data").forEach {
            assertNull(it, cipher.decrypt(it))
        }
    }

    @Test
    fun lostKeyDecryptsToNullAndIsReported() {
        val sealed = cipher.encrypt(TOKEN)!!
        dropKey()
        assertFalse(cipher.hasKey())
        assertNull(cipher.decrypt(sealed))
        assertNotNull(cipher.encrypt(TOKEN)) // a new key is made for the next save
    }

    private companion object {
        const val ALIAS = "debug_token_test"
        const val TOKEN = "ghp_testTokenValue0123456789"
    }
}
