package com.github.dm17ryk.smartaikeyboard.debug

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts short secrets for storage. Both calls return null when they cannot (no key, damaged data). */
interface SecretCipher {
    fun encrypt(plain: String): String?
    fun decrypt(sealed: String): String?
}

/** Where [TokenStore] keeps its values: the debug preferences on the phone, a map in tests. */
interface SecretSlots {
    fun get(key: String): String?

    /** Writes all [values] together; a null value removes its key. */
    fun put(values: Map<String, String?>)
}

/**
 * The debug GitHub token, kept encrypted (#104).
 *
 * A plain token saved by an older build is encrypted on first read, and the plain copy is removed.
 * If the key is gone (factory reset, restore to another phone) or the data is damaged, the token
 * reads as empty and Settings asks for it again.
 */
class TokenStore(private val slots: SecretSlots, private val cipher: SecretCipher) {

    /** Whether a token is saved, without decrypting it (cheap enough for the main thread). */
    fun isSaved(): Boolean = slots.get(KEY_SEALED) != null || !slots.get(KEY_PLAIN).isNullOrBlank()

    fun read(): String {
        slots.get(KEY_SEALED)?.let { return cipher.decrypt(it).orEmpty() }
        val plain = slots.get(KEY_PLAIN)?.trim().orEmpty()
        if (plain.isEmpty()) return ""
        // If encryption fails now, the plain copy stays usable and the next read tries again.
        cipher.encrypt(plain)?.let { slots.put(mapOf(KEY_SEALED to it, KEY_PLAIN to null)) }
        return plain
    }

    /** Saves [token] encrypted, or removes it when blank. False if it could not be encrypted; nothing is saved then. */
    fun write(token: String): Boolean {
        val value = token.trim()
        if (value.isEmpty()) {
            slots.put(mapOf(KEY_SEALED to null, KEY_PLAIN to null))
            return true
        }
        val sealed = cipher.encrypt(value) ?: return false
        slots.put(mapOf(KEY_SEALED to sealed, KEY_PLAIN to null))
        return true
    }

    companion object {
        /** Where older builds kept the token as plain text. */
        const val KEY_PLAIN = "token"
        const val KEY_SEALED = "token_sealed"
        private const val SHOWN = 4
        private const val MIN_TO_SHOW = 12

        /** The token for display: dots and its last 4 characters; only dots for a short one. */
        fun masked(token: String): String =
            "••••" + if (token.length >= MIN_TO_SHOW) token.takeLast(SHOWN) else ""
    }
}

/**
 * AES-GCM with a key in the Android Keystore that cannot be exported (hardware-backed where the
 * phone has it). Stored form: `v1:<iv>:<ciphertext>`, both Base64.
 */
class KeystoreCipher(private val alias: String = ALIAS) : SecretCipher {

    override fun encrypt(plain: String): String? = attempt("encrypt") {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        PREFIX + encode(cipher.iv) + SEPARATOR + encode(data)
    }

    override fun decrypt(sealed: String): String? = attempt("decrypt") {
        val parts = sealed.removePrefix(PREFIX).split(SEPARATOR)
        val key = key(create = false)
        if (!sealed.startsWith(PREFIX) || parts.size != 2 || key == null) {
            null
        } else {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, decode(parts[0])))
            String(cipher.doFinal(decode(parts[1])), Charsets.UTF_8)
        }
    }

    /** One lock for all instances, so two threads never create two keys under the same alias. */
    private fun key(create: Boolean): SecretKey? = synchronized(LOCK) {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(alias, null) as? SecretKey) ?: if (!create) null else {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
        }
    }

    /**
     * Keystore failures vary by phone (checked security exceptions, ProviderException, bad Base64),
     * so any failure means "no value". Only the exception type is logged, never data.
     */
    private inline fun attempt(what: String, block: () -> String?): String? =
        try {
            block()
        } catch (e: Exception) {
            Log.w(TAG, "Token $what failed: ${e.javaClass.simpleName}")
            null
        }

    private fun encode(bytes: ByteArray) = Base64.encodeToString(bytes, Base64.NO_WRAP)
    private fun decode(text: String) = Base64.decode(text, Base64.NO_WRAP)

    private companion object {
        val LOCK = Any()
        const val ALIAS = "debug_token"
        const val PROVIDER = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val KEY_BITS = 256
        const val TAG_BITS = 128
        const val PREFIX = "v1:"
        const val SEPARATOR = ":"
        const val TAG = "TokenStore"
    }
}
