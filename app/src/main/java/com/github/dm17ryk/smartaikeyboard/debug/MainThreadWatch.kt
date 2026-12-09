package com.github.dm17ryk.smartaikeyboard.debug

import android.os.Looper
import android.os.SystemClock
import android.util.Printer

/**
 * Debug mode: notes every main-thread message that ran long enough to hold up the next touch
 * (a "stall"), with what ran. Touches themselves are timed by the keyboard service ("slow_key").
 * On only while the keyboard is shown and debug mode is on: the looper's printer costs a little
 * on every message.
 */
object MainThreadWatch {
    /** A message that runs this long delays a key press by a noticeable amount. */
    const val STALL_MS = 100L

    private var installed = false
    private var startedAt = 0L

    private val printer = Printer { line ->
        when {
            line.startsWith(">>>>> Dispatching") -> startedAt = SystemClock.uptimeMillis()
            line.startsWith("<<<<< Finished") && startedAt != 0L -> {
                val ms = SystemClock.uptimeMillis() - startedAt
                startedAt = 0L
                if (ms >= STALL_MS) DebugLog.event("stall", "ms" to ms, "what" to line.substringAfter("to ").take(160))
            }
        }
    }

    /** Turns the watch on or off; call on the main thread. */
    fun update(on: Boolean) {
        if (on == installed) return
        Looper.getMainLooper().setMessageLogging(if (on) printer else null)
        installed = on
        startedAt = 0L
    }
}
