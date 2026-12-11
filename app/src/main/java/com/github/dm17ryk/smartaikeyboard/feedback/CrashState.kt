package com.github.dm17ryk.smartaikeyboard.feedback

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.llm.ThermalPolicy
import com.github.dm17ryk.smartaikeyboard.settings.TypingPrefs
import java.io.IOException

/**
 * What the keyboard is doing, for a crash dump (#241): set by the keyboard as it goes, read only
 * when the app crashes. Names only, never text.
 */
object CrashState {
    /** The keyboard's language code, e.g. "en"; null outside the keyboard's process. */
    @Volatile var language: String? = null
    /** The last tool used from the toolbar or the tools panel, e.g. "TRANSLATE". */
    @Volatile var lastTool: String? = null
}

/** Gathers a crash dump ([CrashDump]) on the phone. Every step is guarded: a dump never stops a crash being kept. */
internal object DumpCollector {
    /** How long the crash handler waits for the app's log. */
    private const val LOG_TIMEOUT_MS = 1_500L

    /**
     * The dump for a crash in this process, written from the crash handler: the phone's state, the
     * last debug events and, in Debug mode outside private fields and incognito, the app's own log.
     * The events and log lines are kept without their words ([DumpScrubber]).
     */
    fun forCrash(context: Context, processName: String?): String {
        val debug = guarded(false) { DebugPrefs(context).enabled }
        val incognito = guarded(false) { TypingPrefs(context).incognito }
        val state = state(context, processName, debug, incognito)
        val events = guarded(emptyList()) { DumpScrubber.events(DebugLog.recentEvents()) }
        val logAllowed = debug && !DebugLog.paused && !incognito
        val log = if (logAllowed) guarded(emptyList()) { DumpScrubber.log(LogcatTail.read(Process.myPid(), LOG_TIMEOUT_MS)) } else emptyList()
        return CrashDump.format(state, events, log)
    }

    /**
     * The dump for a native crash or freeze read from the system's exit record at a later start:
     * only what the record says about the process when it died.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    fun forExit(exit: ApplicationExitInfo): String = CrashDump.format(
        listOf(
            "seen" to "at a later start, from Android's record of the exit",
            "process" to exit.processName.orEmpty(),
            "memory at exit" to "${CrashDump.size(exit.pss * KB)} PSS, ${CrashDump.size(exit.rss * KB)} RSS",
            "importance" to "${exit.importance}",
        ),
        events = null,
        log = null,
    )

    private fun state(context: Context, processName: String?, debug: Boolean, incognito: Boolean): List<Pair<String, String>> {
        val now = SystemClock.elapsedRealtime()
        val runtime = Runtime.getRuntime()
        return listOf(
            "process" to processName.orEmpty(),
            "uptime" to "phone ${CrashDump.duration(now)}, app process ${CrashDump.duration(now - Process.getStartElapsedRealtime())}",
            "phone memory" to guarded("unknown") { phoneMemory(context) },
            "app memory" to "${CrashDump.size(runtime.totalMemory() - runtime.freeMemory())} heap used of ${CrashDump.size(runtime.maxMemory())}",
            "thermal" to guarded("unknown") { thermal(context) },
            "keyboard language" to (CrashState.language ?: "unknown"),
            "last tool" to (CrashState.lastTool ?: "none"),
            "debug mode" to onOff(debug),
            "incognito" to onOff(incognito),
        )
    }

    private fun phoneMemory(context: Context): String {
        val am = context.getSystemService(ActivityManager::class.java) ?: return "unknown"
        val info = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return "${CrashDump.size(info.availMem)} free of ${CrashDump.size(info.totalMem)}" + if (info.lowMemory) ", low" else ""
    }

    private fun thermal(context: Context): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return "unknown (Android 10+)"
        val pm = context.getSystemService(PowerManager::class.java) ?: return "unknown"
        return ThermalPolicy.name(pm.currentThermalStatus)
    }

    private fun onOff(on: Boolean) = if (on) "on" else "off"

    /** [block]'s value, or [fallback] when it fails in any way: the crash itself must still be kept. */
    private inline fun <T> guarded(fallback: T, block: () -> T): T = try {
        block()
    } catch (t: Throwable) {
        fallback
    }

    private const val KB = 1024L
}

/**
 * The newest lines of this app's own log (`logcat --pid`): an app may read its own process's
 * lines without any permission. Waits at most a set time, and keeps at most
 * [CrashDump.MAX_LOG_LINES] lines.
 */
internal object LogcatTail {
    fun read(pid: Int, timeoutMs: Long): List<String> {
        val process = ProcessBuilder("logcat", "-d", "-t", "${CrashDump.MAX_LOG_LINES}", "--pid=$pid")
            .redirectErrorStream(true)
            .start()
        val lines = ArrayDeque<String>()
        val reader = Thread({
            try {
                process.inputStream.bufferedReader().useLines { all ->
                    all.forEach { line ->
                        synchronized(lines) {
                            if (lines.size == CrashDump.MAX_LOG_LINES) lines.removeFirst()
                            lines.addLast(line)
                        }
                    }
                }
            } catch (e: IOException) {
                // the process was stopped at the time limit; keep what was read
            }
        }, "crash-logcat").apply { isDaemon = true }
        reader.start()
        reader.join(timeoutMs)
        process.destroy()
        return synchronized(lines) { lines.toList() }
    }
}
