package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.content.Context

/** Stores the [KeyboardStyle] in SharedPreferences, shared by the settings screen and the keyboard service. */
object StylePrefs {
    private const val FILE = "keyboard_style"

    fun load(context: Context): KeyboardStyle {
        val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        return KeyboardStyle.fromMap(prefs.all.mapValues { it.value?.toString() })
    }

    fun save(context: Context, style: KeyboardStyle) {
        val editor = context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
        style.toMap().forEach { (k, v) -> editor.putString(k, v) }
        editor.apply()
    }
}
