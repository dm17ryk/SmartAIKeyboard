package com.github.dm17ryk.smartaikeyboard.llm

import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * The phone's thermal status (#148), as a ThermalPolicy value. Android 10 and newer report it; on older
 * phones it is always ThermalPolicy.NONE, so the model runs as before.
 */
class ThermalWatch(context: Context) {
    private val app = context.applicationContext
    private val power = app.getSystemService(PowerManager::class.java)
    /**
     * Android 10+ only. Every use is inside an SDK check. The field's type is resolved only when it is
     * used, so the class still loads on older phones.
     */
    private var listener: PowerManager.OnThermalStatusChangedListener? = null

    /** The status now. */
    fun status(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) power?.currentThermalStatus ?: ThermalPolicy.NONE
        else ThermalPolicy.NONE

    /** Calls [onChange] on the main thread each time the status changes, until [stop]. */
    fun start(onChange: (Int) -> Unit) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || power == null || listener != null) return
        val l = PowerManager.OnThermalStatusChangedListener { onChange(it) }
        power.addThermalStatusListener(app.mainExecutor, l)
        listener = l
    }

    fun stop() {
        val l = listener ?: return
        listener = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            power?.removeThermalStatusListener(l)
        }
    }
}
