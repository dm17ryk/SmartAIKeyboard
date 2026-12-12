package com.github.dm17ryk.smartaikeyboard.llm.catalog

import android.content.Context
import android.content.SharedPreferences
import com.github.dm17ryk.smartaikeyboard.debug.KeystoreCipher
import com.github.dm17ryk.smartaikeyboard.debug.SecretSlots
import com.github.dm17ryk.smartaikeyboard.debug.TokenStore
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore

/**
 * The optional Hugging Face token (#327), for gated models only: kept encrypted like the debug token
 * ([TokenStore], its own Keystore key), with the models' prefs (out of backup). It is sent only to
 * huggingface.co ([Https.authorization]) and never logged or shown whole.
 */
class HfToken(context: Context) {
    private val store = TokenStore(
        PrefixedSlots(context.applicationContext.getSharedPreferences(ModelStore.PREFS, Context.MODE_PRIVATE)),
        KeystoreCipher(ALIAS),
    )

    fun isSaved(): Boolean = store.isSaved()

    /** The token, or null when none is saved (or it cannot be read: then it is asked for again). */
    fun read(): String? = store.read().ifBlank { null }

    /** Saves [token], or deletes it when blank. False when it could not be stored. */
    fun write(token: String): Boolean = store.write(token)

    /** The token's keys in the models' prefs, apart from the others there. */
    private class PrefixedSlots(private val prefs: SharedPreferences) : SecretSlots {
        override fun get(key: String): String? = prefs.getString(PREFIX + key, null)

        override fun put(values: Map<String, String?>): Boolean {
            val edit = prefs.edit()
            values.forEach { (k, v) -> if (v == null) edit.remove(PREFIX + k) else edit.putString(PREFIX + k, v) }
            return edit.commit()
        }
    }

    private companion object {
        const val ALIAS = "hf_token"
        const val PREFIX = "hf_"
    }
}
