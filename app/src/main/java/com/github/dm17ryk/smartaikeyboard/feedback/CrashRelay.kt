package com.github.dm17ryk.smartaikeyboard.feedback

import android.content.Context
import android.util.Log
import com.github.dm17ryk.smartaikeyboard.BuildConfig
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.debug.InstallId
import java.util.concurrent.Executors

/**
 * Crash reports without a GitHub account (#248): the crash card's Report, and the automatic send
 * at a start, go to the developer's crash relay (server/crash-relay). Its address comes from the
 * build (-PcrashRelayUrl); without one, [available] is false and nothing here runs: the card offers
 * GitHub's form only, as before.
 *
 * Sending happens only in the keyboard and settings process, off the main thread, one report at a
 * time, and never from a process that is crashing: the crash handler only writes the crash down.
 */
object CrashRelay {
    private const val TAG = "CrashRelay"

    /** The relay's address from the build; empty when this build has none. */
    val url: String get() = BuildConfig.CRASH_RELAY_URL

    /** Whether this build can send through the relay at all. */
    val available: Boolean get() = url.isNotEmpty()

    /** One report at a time, in the order asked. */
    private val work = Executors.newSingleThreadExecutor { r -> Thread(r, "crash-relay").apply { isDaemon = true } }

    fun queue(context: Context) = RelayQueue(CrashCatcher.store(context), RelayCrashSender(url))

    /**
     * The install id (#231), only while Debug mode is on: it exists only after the user agreed to
     * Debug mode's consent, which names it. It is never made here; without it, reports go without one.
     */
    fun installId(context: Context): String? =
        if (DebugPrefs(context).enabled) InstallId.of(context).current() else null

    /**
     * Sends [crash] now (the card's Report, after the consent) and calls [done] with the result on
     * the sending thread.
     */
    fun send(context: Context, crash: SavedCrash, done: (SendResult) -> Unit) {
        val app = context.applicationContext
        work.execute {
            val result = try {
                queue(app).send(crash, installId(app))
            } catch (e: RuntimeException) {
                Log.w(TAG, "crash report not sent", e)
                SendResult.Failed(e.message ?: e.javaClass.simpleName)
            }
            done(result)
        }
    }

    /**
     * At a start of the app or the keyboard: with "Send crash reports automatically" on, sends the
     * crashes kept since it was turned on, once each. Engine crashes are read from the system's
     * records first. A rate limit or a failure leaves the rest for the next start.
     */
    fun sendAtStart(context: Context) {
        if (!available) return
        val app = context.applicationContext
        work.execute {
            try {
                if (!CrashCatcher.isMainProcess(app)) return@execute
                val prefs = CrashPrefs(app)
                if (!prefs.autoSend || !prefs.relayConsent) return@execute
                CrashCatcher.collectExits(app)
                val sent = queue(app).sendNew(prefs.autoSendSince, installId(app))
                if (sent > 0) Log.i(TAG, "sent $sent crash reports")
            } catch (e: RuntimeException) {
                Log.w(TAG, "crash reports not sent at start", e)
            }
        }
    }
}
