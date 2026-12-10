package com.github.dm17ryk.smartaikeyboard.feedback

import android.app.ActivityManager
import android.app.Application
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.content.pm.PackageInfoCompat
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import java.io.File
import java.io.IOException
import java.io.InputStream

/** Crash report settings. */
class CrashPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Offer to report a crash on GitHub the next time Settings opens. On by default. */
    var offer: Boolean
        get() = prefs.getBoolean(KEY_OFFER, true)
        set(v) = prefs.edit().putBoolean(KEY_OFFER, v).apply()

    /** Time of the newest process exit already looked at (ApplicationExitInfo); 0 before the first look. */
    var exitsSeenAt: Long
        get() = prefs.getLong(KEY_EXITS_SEEN, 0L)
        set(v) = prefs.edit().putLong(KEY_EXITS_SEEN, v).apply()

    companion object {
        const val FILE = "crash"
        private const val KEY_OFFER = "offer"
        private const val KEY_EXITS_SEEN = "exits_seen"
    }
}

/**
 * Keeps what went wrong when the app stops: an uncaught exception is written down before the app
 * dies (in every process), and on Android 11+ engine crashes and "not responding" closes are read
 * from the system's exit records the next time Settings opens. Nothing is sent from here; Settings
 * offers the report and the user posts it on GitHub.
 */
object CrashCatcher {
    private const val TAG = "CrashCatcher"
    /** Exit records asked for at a time; the system keeps only a few per app anyway. */
    private const val MAX_EXITS = 10
    /** A "not responding" dump is read only this far; the main thread comes first. */
    private const val MAX_DUMP_BYTES = 1 shl 20

    @Volatile private var installed = false

    fun store(context: Context) = CrashStore(File(context.filesDir, CrashStore.DIR))

    /** Crashes are kept when the user wants them offered, or for testers in debug mode (sent with the log). */
    fun shouldRecord(context: Context) = CrashPrefs(context).offer || DebugPrefs(context).enabled

    /** Chains a handler to the existing one that writes the crash down first. Once per process. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                if (shouldRecord(app)) record(app, error)
            } catch (t: Throwable) {
                Log.w(TAG, "crash not recorded", t) // never let the report hide the crash
            }
            if (previous != null) previous.uncaughtException(thread, error)
            else {
                android.os.Process.killProcess(android.os.Process.myPid())
                kotlin.system.exitProcess(10)
            }
        }
    }

    private fun record(context: Context, error: Throwable) {
        store(context).save(
            CrashInfo(
                kind = CrashKind.JAVA,
                time = System.currentTimeMillis(),
                version = version(context),
                device = device(),
                process = CrashReport.processLabel(processName()),
                title = CrashReport.titleOf(error),
                trace = CrashReport.traceOf(error),
            ),
        )
    }

    /**
     * Reads the system's records of engine crashes and "not responding" closes since the last look
     * (Android 11+) and keeps them. The first look only notes the time, so old exits from before
     * this feature are not offered. True when something new was kept. Off the main thread.
     */
    @Synchronized
    fun collectExits(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return false
        return try {
            collectExitsR(context)
        } catch (e: RuntimeException) {
            Log.w(TAG, "exit records not read", e)
            false
        }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun collectExitsR(context: Context): Boolean {
        val prefs = CrashPrefs(context)
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        val exits = am.getHistoricalProcessExitReasons(context.packageName, 0, MAX_EXITS)
        val seen = prefs.exitsSeenAt
        val newest = exits.maxOfOrNull { it.timestamp } ?: 0L
        prefs.exitsSeenAt = maxOf(seen, newest, if (seen == 0L) System.currentTimeMillis() else 0L)
        if (seen == 0L || !shouldRecord(context)) return false
        val fresh = exits.filter { it.timestamp > seen }.mapNotNull { toInfo(context, it) }
        val store = store(context)
        fresh.sortedBy { it.time }.forEach { store.save(it) }
        return fresh.isNotEmpty()
    }

    /** Java crashes are already written by the handler; only native crashes and freezes are new here. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun toInfo(context: Context, exit: ApplicationExitInfo): CrashInfo? {
        val process = CrashReport.processLabel(exit.processName)
        val (kind, title, trace) = when (exit.reason) {
            ApplicationExitInfo.REASON_CRASH_NATIVE ->
                Triple(CrashKind.NATIVE, "signal ${CrashReport.signalTitle(exit.status)}", CrashReport.nativeTrace(exit.status, process))
            ApplicationExitInfo.REASON_ANR -> {
                val dump = readDump(exit)
                Triple(CrashKind.ANR, "$process process", CrashReport.anrTrace(dump).ifEmpty { "No trace from the system" })
            }
            else -> return null
        }
        return CrashInfo(kind, exit.timestamp, version(context), device(), process, title, trace)
    }

    /** The system's "not responding" dump, read up to [MAX_DUMP_BYTES]; empty when there is none. */
    @RequiresApi(Build.VERSION_CODES.R)
    private fun readDump(exit: ApplicationExitInfo): String = try {
        exit.traceInputStream?.use { readCapped(it) }.orEmpty()
    } catch (e: IOException) {
        ""
    }

    private fun readCapped(input: InputStream): String {
        val bytes = ByteArray(MAX_DUMP_BYTES)
        var total = 0
        while (total < bytes.size) {
            val n = input.read(bytes, total, bytes.size - total)
            if (n < 0) break
            total += n
        }
        return String(bytes, 0, total, Charsets.UTF_8)
    }

    /** "1.2.3 (build 10203)". */
    fun version(context: Context): String = try {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (build ${PackageInfoCompat.getLongVersionCode(info)})"
    } catch (e: Exception) {
        "unknown"
    }

    /** "samsung SM-S938B, Android 16 (API 36)". */
    fun device(): String = "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"

    private fun processName(): String? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Application.getProcessName()
        } else {
            try {
                File("/proc/self/cmdline").readText().trimEnd('\u0000')
            } catch (e: IOException) {
                null
            }
        }

    /** After the debug sync sent [file]: kept for the Settings card if crashes are offered, deleted otherwise. */
    fun afterUpload(context: Context, file: File) {
        val store = store(context)
        if (CrashPrefs(context).offer) store.markSent(file) else store.delete(file)
    }

    /** Debug builds only: stops the app with an error, to try the report. */
    fun testCrash(): Nothing = throw IllegalStateException("Test crash from Settings")
}
