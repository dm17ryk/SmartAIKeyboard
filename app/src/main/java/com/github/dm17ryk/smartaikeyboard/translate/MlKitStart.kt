package com.github.dm17ryk.smartaikeyboard.translate

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.google.mlkit.common.MlKit

/**
 * Starts Google ML Kit by hand (#149). Its automatic start at app launch (MlKitInitProvider) is removed
 * in the manifest, so ML Kit, and the metrics it sends Google, starts only when the Translate panel first
 * opens. Call [ensure] before any other ML Kit call.
 */
object MlKitStart {
    private const val PREFS = TranslatePrefs.NAME
    /** Whether ML Kit was ever started; Restore defaults keeps it (see [everStarted]). */
    const val KEY_EVER = "mlkit_started"

    private val once = StartOnce<Context> { context -> MlKit.initialize(context.applicationContext) }

    /** Starts ML Kit in this process unless it already runs, and notes that the user has used Translate. */
    fun ensure(context: Context) {
        if (!once.ensure(context)) return
        DebugLog.event("mlkit_start")
        prefs(context).edit().putBoolean(KEY_EVER, true).apply()
    }

    /**
     * Whether ML Kit was ever started on this phone (the Translate panel was opened). Until then there
     * are no language packs, and the settings list does not start ML Kit just to find none.
     */
    fun everStarted(context: Context) = prefs(context).getBoolean(KEY_EVER, false)

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
}
