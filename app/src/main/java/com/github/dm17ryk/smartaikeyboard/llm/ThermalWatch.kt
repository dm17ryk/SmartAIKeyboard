package com.github.dm17ryk.smartaikeyboard.llm

import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.annotation.RequiresApi

/**
 * The phone's thermal status (#148), as a ThermalPolicy value. Android 10 and newer report it; on older
 * phones it is always ThermalPolicy.NONE, so the model runs as before.
 *
 * Get one with [create]. The Android 10 code is in its own class, which is loaded only on Android 10 and
 * newer: a class that names an Android 10 type (such as PowerManager.OnThermalStatusChangedListener) in a
 * field or method can fail verification on an older phone even when that code never runs.
 */
interface ThermalWatch {
    /** The status now. */
    fun status(): Int

    /** Calls [onChange] on the main thread each time the status changes, until [stop]. */
    fun start(onChange: (Int) -> Unit)

    fun stop()

    companion object {
        fun create(context: Context): ThermalWatch =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) PowerThermalWatch(context) else NoThermalWatch
    }
}

/** Before Android 10: no thermal status, so the phone always counts as cool. */
private object NoThermalWatch : ThermalWatch {
    override fun status() = ThermalPolicy.NONE
    override fun start(onChange: (Int) -> Unit) = Unit
    override fun stop() = Unit
}

/** Android 10 and newer: the status PowerManager reports. */
@RequiresApi(Build.VERSION_CODES.Q)
private class PowerThermalWatch(context: Context) : ThermalWatch {
    private val app = context.applicationContext
    private val power = app.getSystemService(PowerManager::class.java)
    private var listener: PowerManager.OnThermalStatusChangedListener? = null

    override fun status(): Int = power?.currentThermalStatus ?: ThermalPolicy.NONE

    override fun start(onChange: (Int) -> Unit) {
        if (power == null || listener != null) return
        val l = PowerManager.OnThermalStatusChangedListener { onChange(it) }
        power.addThermalStatusListener(app.mainExecutor, l)
        listener = l
    }

    override fun stop() {
        val l = listener ?: return
        listener = null
        power?.removeThermalStatusListener(l)
    }
}
