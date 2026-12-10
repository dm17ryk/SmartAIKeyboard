package com.github.dm17ryk.smartaikeyboard.debug

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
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

    /**
     * Called once [sealed] is safely stored (null: the secret was deleted): drops what is no longer
     * needed to read it, such as older keys. Best effort.
     */
    fun keepOnly(sealed: String?)
}

/** Where [TokenStore] keeps its values: the debug preferences on the phone, a map in tests. */
interface SecretSlots {
    fun get(key: String): String?

    /** Writes all [values] together and durably; a null value removes its key. False if the write failed. */
    fun put(values: Map<String, String?>): Boolean
}

/**
 * The debug GitHub token, kept encrypted (#104).
 *
 * A plain token saved by an older build is encrypted on first read, and the plain copy is removed.
 * A token that cannot be decrypted (key gone after a factory reset, damaged data, or a passing
 * Keystore error) reads as empty, so Settings asks for it again. It is never deleted on its own:
 * a passing error looks the same as a lost key, and the next save replaces it anyway.
 */
class TokenStore(private val slots: SecretSlots, private val cipher: SecretCipher) {

    /** Whether a token is saved, without decrypting it (cheap enough for the main thread). */
    fun isSaved(): Boolean = slots.get(KEY_SEALED) != null || !slots.get(KEY_PLAIN).isNullOrBlank()

    /**
     * Reading may migrate the stored value, so it shares one lock with [write]: a save made while
     * an old plain token is being encrypted is never overwritten by that old token.
     */
    fun read(): String = synchronized(LOCK) {
        val sealed = slots.get(KEY_SEALED)
        if (sealed != null) {
            cipher.decrypt(sealed).orEmpty()
        } else {
            val plain = slots.get(KEY_PLAIN)?.trim().orEmpty()
            // If encryption fails now, the plain copy stays usable and the next read tries again.
            if (plain.isNotEmpty()) cipher.encrypt(plain)?.let { store(it) }
            plain
        }
    }

    /** Saves [token] encrypted, or removes it when blank. False if it could not be encrypted or stored. */
    fun write(token: String): Boolean = synchronized(LOCK) {
        val value = token.trim()
        val sealed = if (value.isEmpty()) null else cipher.encrypt(value) ?: return@synchronized false
        store(sealed)
    }

    /** Old keys go only after the new value is on disk, so no crash in between can strand the saved token. */
    private fun store(sealed: String?): Boolean {
        val stored = slots.put(mapOf(KEY_SEALED to sealed, KEY_PLAIN to null))
        if (stored) cipher.keepOnly(sealed)
        return stored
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
 * AES-GCM with keys in the Android Keystore that cannot be exported (hardware-backed where the
 * phone has it). Keys come in generations, `<alias>.<n>`; the stored form names the generation
 * that sealed it: `v1:<n>:<iv>:<ciphertext>`, IV and ciphertext in Base64.
 */
class KeystoreCipher(private val alias: String = ALIAS) : SecretCipher {

    /**
     * Seals with the newest key, made on first use. A key that cannot be used (damaged,
     * invalidated, half-restored, or only failing for a moment: the Keystore reports these the
     * same way) is never deleted here; the next generation seals instead. Older generations go in
     * [keepOnly], once the new value is stored.
     */
    override fun encrypt(plain: String): String? = attempt("encrypt") {
        synchronized(LOCK) {
            val store = keyStore()
            val newest = newestGeneration(store)
            try {
                seal(store, plain, newest)
            } catch (e: GeneralSecurityException) {
                if (e !is InvalidKeyException && e !is UnrecoverableKeyException) throw e
                Log.w(TAG, "Token key not usable (${e.javaClass.simpleName}); sealing with a new key")
                seal(store, plain, newest + 1)
            }
        }
    }

    /** Deletes every key generation except the one [sealed] names; all of them when it is null. */
    override fun keepOnly(sealed: String?) {
        val keep = sealed?.let { parse(it)?.generation ?: return } // unknown form: delete nothing
        try {
            synchronized(LOCK) {
                val store = keyStore()
                generations(store).filter { it != keep }.forEach { store.deleteEntry(aliasOf(it)) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Old token keys not deleted: ${e.javaClass.simpleName}")
        }
    }

    /** Some phones fail to list Keystore entries; generation 0 still works there. */
    private fun newestGeneration(store: KeyStore): Int =
        try {
            generations(store).maxOrNull() ?: 0
        } catch (e: Exception) {
            Log.w(TAG, "Token keys not listed: ${e.javaClass.simpleName}")
            0
        }

    override fun decrypt(sealed: String): String? = attempt("decrypt") {
        val (generation, iv, data) = parse(sealed) ?: return@attempt null
        val key = synchronized(LOCK) { keyStore().getKey(aliasOf(generation), null) as? SecretKey } ?: return@attempt null
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, decode(iv)))
        String(cipher.doFinal(decode(data)), Charsets.UTF_8)
    }

    private fun seal(store: KeyStore, plain: String, generation: Int): String {
        val key = (store.getKey(aliasOf(generation), null) as? SecretKey) ?: newKey(aliasOf(generation))
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val data = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + generation + SEPARATOR + encode(cipher.iv) + SEPARATOR + encode(data)
    }

    private fun newKey(name: String): SecretKey {
        val spec = KeyGenParameterSpec.Builder(name, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(KEY_BITS)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private fun generations(store: KeyStore): List<Int> =
        store.aliases().toList().mapNotNull { name ->
            if (name.startsWith("$alias.")) name.substring(alias.length + 1).toIntOrNull() else null
        }

    private fun aliasOf(generation: Int) = "$alias.$generation"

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

    /** The parts of a stored value: key generation, Base64 IV, Base64 ciphertext. */
    internal data class Sealed(val generation: Int, val iv: String, val data: String)

    companion object {
        /** One lock for all instances, so two threads never make or delete keys at the same time. */
        private val LOCK = Any()
        private const val ALIAS = "debug_token"
        private const val PROVIDER = "AndroidKeyStore"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KEY_BITS = 256
        private const val TAG_BITS = 128
        private const val PREFIX = "v1:"
        private const val SEPARATOR = ":"
        private const val TAG = "TokenStore"

        /** Splits a stored value into its parts; null if it is not in the `v1` form. */
        internal fun parse(sealed: String): Sealed? {
            if (!sealed.startsWith(PREFIX)) return null
            val parts = sealed.removePrefix(PREFIX).split(SEPARATOR)
            val generation = parts.firstOrNull()?.toIntOrNull()
            return if (parts.size == 3 && generation != null && generation >= 0 && parts[1].isNotEmpty() && parts[2].isNotEmpty()) {
                Sealed(generation, parts[1], parts[2])
            } else {
                null
            }
        }
    }
}
