package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader

/** A letter layout on the keyboard: its language code ([label], "EN"), its name and its layout file. */
data class KeyboardLanguage(val label: String, val name: String, val resId: Int) {
    /** The language code in lower case ("en"), as the dictionaries and settings use it. */
    val code: String get() = label.lowercase()

    fun nameOrLabel(): String = name.ifBlank { label }

    companion object {
        /** Every letter layout in the app (res/xml/layout_*.xml), for the keyboard and the settings. */
        fun all(context: Context): List<KeyboardLanguage> = R.xml::class.java.fields
            .filter { it.name.startsWith("layout_") }
            .map { f ->
                val resId = f.getInt(null)
                val spec = KeyboardLoader.load(context, resId)
                KeyboardLanguage(label = spec.label.ifBlank { f.name.takeLast(2).uppercase() }, name = spec.name, resId = resId)
            }
    }
}
