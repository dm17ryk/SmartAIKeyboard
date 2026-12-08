package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context

/** How boldly the keyboard replaces what was typed. */
enum class AutocorrectStrength(val title: String, val description: String) {
    OFF("Off", "Nothing is replaced. Suggestions still show above the keys."),
    GENTLE("Gentle", "Fixes only clear typos, such as a letter next to the one you meant."),
    NORMAL("Normal", "Fixes common typos and missing or swapped letters."),
    STRONG("Strong", "Also fixes words that are far off, using the words around them. Expect more replacements.");

    companion object {
        val DEFAULT = NORMAL

        /** Unknown or missing values fall back to [DEFAULT]. */
        fun byName(name: String?): AutocorrectStrength = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * Typing-engine settings, shared by the settings screen and the keyboard service. Stored in the
 * "typing" SharedPreferences file, apart from the look ([com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs]).
 */
class TypingPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var autocorrect: AutocorrectStrength
        get() = AutocorrectStrength.byName(prefs.getString(KEY_AUTOCORRECT, null))
        set(v) = prefs.edit().putString(KEY_AUTOCORRECT, v.name).apply()

    /** Learn the user's words, phrases, typos and touch positions, on the phone only. */
    var learnFromTyping: Boolean
        get() = prefs.getBoolean(KEY_LEARN, true)
        set(v) = prefs.edit().putBoolean(KEY_LEARN, v).apply()

    /** Suggest from what was learned, not only from the built-in dictionary. */
    var personalSuggestions: Boolean
        get() = prefs.getBoolean(KEY_PERSONAL, true)
        set(v) = prefs.edit().putBoolean(KEY_PERSONAL, v).apply()

    /**
     * When the user last asked to forget everything learned (epoch ms, 0 = never). The keyboard
     * drops what it holds in memory and reloads when this is newer than its last load.
     */
    var resetRequestedAt: Long
        get() = prefs.getLong(KEY_RESET_AT, 0L)
        set(v) = prefs.edit().putLong(KEY_RESET_AT, v).apply()

    companion object {
        const val FILE = "typing"
        const val KEY_AUTOCORRECT = "autocorrect"
        const val KEY_LEARN = "learn_from_typing"
        const val KEY_PERSONAL = "personal_suggestions"
        const val KEY_RESET_AT = "reset_requested_at"
    }
}
