package com.github.dm17ryk.smartaikeyboard

import android.app.Application
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher

/** Starts first in every process (the keyboard and settings, and the model's `:llm`): keeps crashes for a report. */
class TypegrainApp : Application() {
    override fun onCreate() {
        super.onCreate()
        CrashCatcher.install(this)
    }
}
