package com.github.dm17ryk.smartaikeyboard

import android.app.Application
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.feedback.CrashRelay

/**
 * Starts first in every process (the keyboard and settings, and the model's `:llm`): keeps crashes
 * for a report, and, with automatic crash reports on, sends the ones kept so far (#248; only in the
 * keyboard and settings process, off the main thread).
 */
class TypegrainApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashCatcher.install(this)
        CrashRelay.sendAtStart(this)
    }
}
