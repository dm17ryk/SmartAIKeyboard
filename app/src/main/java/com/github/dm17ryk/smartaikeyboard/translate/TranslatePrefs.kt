package com.github.dm17ryk.smartaikeyboard.translate

import android.content.Context

/** The Translate settings that the panel and Settings share (#149, #199). */
object TranslatePrefs {
    const val NAME = "translate_panel"
    const val KEY_WIFI_ONLY = "wifi_only"

    /** Download language packs only on Wi-Fi: on by default. */
    fun wifiOnly(context: Context) = prefs(context).getBoolean(KEY_WIFI_ONLY, true)

    fun setWifiOnly(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_WIFI_ONLY, on).apply()

    private fun prefs(context: Context) = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
}
