package com.github.dm17ryk.smartaikeyboard.debug

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore
import javax.crypto.KeyGenerator

/** The real Android Keystore cipher, under its own alias so the app's token keys are not touched. */
@RunWith(AndroidJUnit4::class)
class KeystoreCipherTest {
    private val cipher = KeystoreCipher(ALIAS)
    private val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    private fun testKeys() = store.aliases().toList().filter { it.startsWith("$ALIAS.") }.sorted()

    @After
    fun dropKeys() = testKeys().forEach { store.deleteEntry(it) }

    @Test
    fun roundTripWithAFreshIvEachTime() {
        val first = cipher.encrypt(TOKEN)!!
        val second = cipher.encrypt(TOKEN)!!
        assertNotEquals(first, second)
        assertFalse(first.contains(TOKEN))
        assertEquals(TOKEN, cipher.decrypt(first))
        assertEquals(TOKEN, cipher.decrypt(second))
        assertEquals(listOf("$ALIAS.0"), testKeys())
    }

    @Test
    fun damagedOrForeignDataDecryptsToNull() {
        val (generation, iv, data) = KeystoreCipher.parse(cipher.encrypt(TOKEN)!!)!!
        listOf("garbage", "v1:$generation:$iv:", "v1:$generation:$iv:${data.reversed()}", "v1:$generation:!!:$data", "v1:7:$iv:$data")
            .forEach { assertNull(it, cipher.decrypt(it)) }
    }

    @Test
    fun lostKeyDecryptsToNullAndTheNextSaveMakesANewOne() {
        val sealed = cipher.encrypt(TOKEN)!!
        dropKeys()
        assertNull(cipher.decrypt(sealed))
        val resealed = cipher.encrypt(TOKEN)!!
        assertEquals(TOKEN, cipher.decrypt(resealed))
    }

    @Test
    fun unusableKeyIsReplacedByTheNextGenerationAfterASuccessfulSeal() {
        // An AES key that does not allow GCM: Cipher.init rejects it with InvalidKeyException.
        KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("$ALIAS.0", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_CBC)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_PKCS7)
                    .build(),
            )
        }.generateKey()
        val sealed = cipher.encrypt(TOKEN)!!
        assertEquals(1, KeystoreCipher.parse(sealed)!!.generation)
        assertEquals(TOKEN, cipher.decrypt(sealed))
        assertEquals(listOf("$ALIAS.1"), testKeys())
        assertTrue(cipher.encrypt(TOKEN)!!.startsWith("v1:1:"))
    }

    private companion object {
        const val ALIAS = "debug_token_test"
        const val TOKEN = "ghp_testTokenValue0123456789"
    }
}
