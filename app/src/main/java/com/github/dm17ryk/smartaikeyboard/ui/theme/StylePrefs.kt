package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.content.Context

/** Stores the [KeyboardStyle] in SharedPreferences, shared by the settings screen and the keyboard service. */
object StylePrefs {
    /** The SharedPreferences file of the style; Restore defaults clears it (see SettingsReset). */
    const val FILE = "keyboard_style"

    fun load(context: Context): KeyboardStyle {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val map = prefs.all.mapValues { it.value?.toString() }
        val style = KeyboardStyle.fromMap(map)
        // Material You is built from the system colors, so only a Context can resolve it.
        val dynamic = if (map[KeyboardStyle.THEME] == DynamicTheme.ID) DynamicTheme.build(context) else null
        return if (dynamic != null) style.copy(theme = dynamic) else style
    }

    fun save(context: Context, style: KeyboardStyle) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        style.toMap().forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()
    }
}
