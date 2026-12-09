package com.github.dm17ryk.smartaikeyboard.debug

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Encrypts short secrets for storage. [encrypt] and [decrypt] return null when they cannot. */
interface SecretCipher {
    fun encrypt(plain: String): String?
    fun decrypt(sealed: String): String?

    /** False only when the key is verifiably gone (not on a passing Keystore error). */
    fun hasKey(): Boolean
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
 * If the key is gone (factory reset, restore to another phone), the sealed token is dropped and
 * reads as empty, so Settings asks for it again. Damaged data also reads as empty.
 */
class TokenStore(private val slots: SecretSlots, private val cipher: SecretCipher) {

    /** Whether a token is saved, without decrypting it (cheap enough for the main thread). */
    fun isSaved(): Boolean = slots.get(KEY_SEALED) != null || !slots.get(KEY_PLAIN).isNullOrBlank()

    /**
     * Reading may migrate or drop the stored value, so it shares one lock with [write]: a save
     * made while an old plain token is being encrypted is never overwritten by that old token.
     */
    fun read(): String = synchronized(LOCK) {
        val sealed = slots.get(KEY_SEALED)
        if (sealed != null) {
            cipher.decrypt(sealed) ?: run {
                if (!cipher.hasKey()) slots.put(mapOf(KEY_SEALED to null))
                ""
            }
        } else {
            val plain = slots.get(KEY_PLAIN)?.trim().orEmpty()
            // If encryption fails now, the plain copy stays usable and the next read tries again.
            if (plain.isNotEmpty()) cipher.encrypt(plain)?.let { slots.put(mapOf(KEY_SEALED to it, KEY_PLAIN to null)) }
            plain
        }
    }

    /** Saves [token] encrypted, or removes it when blank. False if it could not be encrypted; nothing is saved then. */
    fun write(token: String): Boolean = synchronized(LOCK) {
        val value = token.trim()
        val sealed = if (value.isEmpty()) null else cipher.encrypt(value) ?: return@synchronized false
        slots.put(mapOf(KEY_SEALED to sealed, KEY_PLAIN to null))
        true
    }

    companion object {
        /** Where older builds kept the token as plain text. */
        const val KEY_PLAIN = "token"
        const val KEY_SEALED = "token_sealed"
        private const val SHOWN = 4
        private const val MIN_TO_SHOW = 12

        /** Every [TokenStore] writes the same preferences, so they share one lock. */
        private val LOCK = Any()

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

    /**
     * A key that exists but cannot be used (damaged, invalidated, left half-restored) is replaced
     * once. Any other failure may pass, so the key, and the token sealed with it, are kept.
     */
    override fun encrypt(plain: String): String? = attempt("encrypt") {
        try {
            seal(plain)
        } catch (e: InvalidKeyException) {
            replaceKeyAndSeal(plain, e)
        } catch (e: UnrecoverableKeyException) {
            replaceKeyAndSeal(plain, e)
        }
    }

    private fun replaceKeyAndSeal(plain: String, cause: Exception): String {
        Log.w(TAG, "Token key unusable, replacing it: ${cause.javaClass.simpleName}")
        deleteKey()
        return seal(plain)
    }

    override fun decrypt(sealed: String): String? = attempt("decrypt") {
        val (iv, data) = parse(sealed) ?: return@attempt null
        val key = key(create = false) ?: return@attempt null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, decode(iv)))
        String(cipher.doFinal(decode(data)), Charsets.UTF_8)
    }

    override fun hasKey(): Boolean =
        try {
            synchronized(LOCK) { keyStore().containsAlias(alias) }
        } catch (e: Exception) {
            Log.w(TAG, "Token key check failed: ${e.javaClass.simpleName}")
            true // unknown: keep the saved token
        }

    private fun seal(plain: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + encode(cipher.iv) + SEPARATOR + encode(data)
    }

    /** One lock for all instances, so two threads never create two keys under the same alias. */
    private fun key(create: Boolean): SecretKey? = synchronized(LOCK) {
        (keyStore().getKey(alias, null) as? SecretKey) ?: if (!create) null else {
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build()
            KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
        }
    }

    private fun deleteKey() = synchronized(LOCK) { keyStore().deleteEntry(alias) }

    private fun keyStore() = KeyStore.getInstance(PROVIDER).apply { load(null) }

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

    companion object {
        private val LOCK = Any()
        private const val ALIAS = "debug_token"
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val PREFIX = "v1:"
        private const val SEPARATOR = ":"
        private const val TAG = "TokenStore"

        /** Splits a stored value into its Base64 IV and ciphertext; null if it is not in the `v1` form. */
        internal fun parse(sealed: String): Pair<String, String>? {
            if (!sealed.startsWith(PREFIX)) return null
            val parts = sealed.removePrefix(PREFIX).split(SEPARATOR)
            return if (parts.size == 2 && parts.all { it.isNotEmpty() }) parts[0] to parts[1] else null
        }
    }
}
