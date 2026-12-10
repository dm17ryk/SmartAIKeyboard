package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context

/** The language the keyboard opens in when a field asks for it (#147). */
enum class StartLanguage(val title: String, val description: String) {
    PER_APP(
        "Each app's own",
        "Opens in the language you last used in that app: Hebrew in one chat, English in another. A new app gets the language you used last.",
    ),
    LAST("Last used", "Opens in the language you used last, in any app."),
    FIXED("Always one", "Opens in the language you pick below. You can still switch while typing.");

    companion object {
        val DEFAULT = PER_APP

        /** Unknown or missing values fall back to [DEFAULT]. */
        fun byName(name: String?): StartLanguage = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Remembers the language last used in each app and anywhere (#147), and picks the one a new field
 * opens in. Only the app's package name and a language code are kept, on the phone only (the file is
 * left out of backup). Nothing is remembered for private fields: the caller does not report them.
 */
class AppLanguages(private val store: Store) {

    /** Where the choices are kept: SharedPreferences in the app, a map in tests. */
    interface Store {
        fun get(key: String): String?
        fun put(key: String, value: String)
    }

    /** [lang] is on screen in [app] (null when the app is unknown): remember it for the app and as the last one. */
    fun remember(app: String?, lang: String) {
        store.put(KEY_LAST, lang)
        if (!app.isNullOrEmpty()) store.put(APP_PREFIX + app, lang)
    }

    /**
     * The language a field of [app] opens in, out of the keyboard's [languages] (codes such as "en"),
     * or null to keep the current one. A remembered or [fixed] language that is no longer on the
     * keyboard falls back to the last used one.
     */
    fun startLanguage(mode: StartLanguage, fixed: String?, app: String?, languages: List<String>): String? {
        val last = store.get(KEY_LAST)?.takeIf { it in languages }
        val pick = when (mode) {
            StartLanguage.FIXED -> fixed
            StartLanguage.PER_APP -> app?.takeIf { it.isNotEmpty() }?.let { store.get(APP_PREFIX + it) }
            StartLanguage.LAST -> last
        }
        return pick?.takeIf { it in languages } ?: last
    }

    companion object {
        /** The SharedPreferences file: excluded from backup and device transfer (BackupRulesTest). */
        const val FILE = "app_languages"
        private const val KEY_LAST = "last"
        private const val APP_PREFIX = "app:"

        fun of(context: Context): AppLanguages {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            return AppLanguages(object : Store {
                override fun get(key: String): String? = prefs.getString(key, null)
                override fun put(key: String, value: String) {
                    if (prefs.getString(key, null) != value) prefs.edit().putString(key, value).apply()
                }
            })
        }
    }
}
