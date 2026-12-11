package com.github.dm17ryk.smartaikeyboard.about

import android.content.Context
import android.content.SharedPreferences
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Which features were used on this phone, for the test guide (#223): per event name of
 * DebugLog.event, how often and when last. Only the names, never fields or text, and no keyboard
 * event while DebugLog is paused (password and private fields; DebugLog checks that before calling
 * [record]). Uses outside any field, such as a Settings page opened, count even then
 * (DebugLog.textFreeEvent).
 * Kept even when debug mode is off; counted in memory and saved a few seconds later.
 */
object FeatureUse {
    /** Shared-preferences file: event name -> "count,last" (TestGuide.encodeUse). */
    const val FILE = "feature_use"
    private const val SAVE_DELAY_SECONDS = 5L

    private val uses = HashMap<String, Use>() // guarded by this
    private var prefs: SharedPreferences? = null // guarded by this
    private var saveQueued = false // guarded by this
    private val saver = Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "feature-use").apply { isDaemon = true } }

    /** Loads the saved counts; uses recorded before this are added to them. Safe to call again. */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        synchronized(this) {
            if (prefs != null) return
            for ((name, value) in p.all) {
                val saved = TestGuide.decodeUse(value as? String) ?: continue
                val now = uses[name]
                uses[name] = if (now == null) saved else Use(saved.count + now.count, maxOf(saved.last, now.last))
            }
            prefs = p
            if (uses.isNotEmpty()) queueSave()
        }
    }

    /** One use of the feature [name] (an event name from the code, never typed text). */
    fun record(name: String, now: Long = System.currentTimeMillis()) {
        synchronized(this) {
            uses[name] = Use((uses[name]?.count ?: 0) + 1, now)
            queueSave()
        }
    }

    /** The counts so far. */
    fun snapshot(): Map<String, Use> = synchronized(this) { HashMap(uses) }

    private fun queueSave() {
        if (saveQueued || prefs == null) return
        saveQueued = true
        saver.schedule(::save, SAVE_DELAY_SECONDS, TimeUnit.SECONDS)
    }

    private fun save() {
        val (p, copy) = synchronized(this) {
            saveQueued = false
            prefs to HashMap(uses)
        }
        val editor = p?.edit() ?: return
        copy.forEach { (name, use) -> editor.putString(name, TestGuide.encodeUse(use)) }
        editor.apply()
    }
}
