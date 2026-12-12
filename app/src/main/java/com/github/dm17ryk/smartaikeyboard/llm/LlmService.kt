package com.github.dm17ryk.smartaikeyboard.llm

import android.app.Service
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.RemoteException
import android.os.SystemClock
import android.util.Log

/**
 * Runs the model in its own process (":llm", see the manifest): the model takes gigabytes and a GPU
 * or NPU driver fault kills the process it runs in, which must never be the keyboard's.
 *
 * Clients talk to it through LlmClient with the messages in LlmProtocol. One request runs at a time on
 * the worker thread; a cancel is handled at once on the main thread. The model stays loaded between
 * requests and is released after IDLE_MS without one.
 *
 * The phone's temperature (#148, ThermalPolicy) sets each run's threads and answer limit; when the phone is
 * too hot, no run starts and a running one stops with ThermalPolicy.HOT_MESSAGE. Clients ask for the answer
 * length they want and this service alone applies the limits, read when the model has loaded; a DONE says
 * whether they slowed the run (LlmProtocol.KEY_SLOWED).
 */
class LlmService : Service() {
    private val worker = HandlerThread("llm-worker").apply { start() }
    private val work = Handler(worker.looper)
    private val incoming = Messenger(Handler(Looper.getMainLooper()) { onMessage(it); true })

    /**
     * Guards [handle] and the start of a request: a cancel or a heat stop on the main thread sets the
     * native engine's stop flag only while holding it, and only while a request runs; a request start
     * clears that flag while holding it. releaseModel() clears the handle while holding it before freeing
     * the engine, so a cancel never touches a freed engine. The end of a request does not take it: it is
     * atomic on its own (see RunningRequest).
     */
    private val lock = Any()
    private var handle = 0L
    /** The request in the engine and whether the heat stopped it; started and ended in generate(). */
    private val running = RunningRequest()
    /**
     * The requests received and not yet ended, and which of them the client cancelled: a cancel can come
     * while a request waits or loads. A cancel for one that has already ended is dropped (#186).
     */
    private val requests = OpenRequests()
    private var loadedKey: String? = null
    private var loadedDevice = ""
    private val release = Runnable { releaseModel() }
    private lateinit var thermal: ThermalWatch

    override fun onCreate() {
        super.onCreate()
        thermal = ThermalWatch.create(this).also { it.start(::onThermal) }
    }

    override fun onBind(intent: Intent?): IBinder = incoming.binder

    override fun onDestroy() {
        thermal.stop()
        work.post { releaseModel() }
        worker.quitSafely()
        super.onDestroy()
    }

    private fun onMessage(msg: Message) {
        val replyTo = msg.replyTo ?: return
        // The message is recycled once this returns, so everything the worker needs is copied now.
        val id = msg.arg1
        val data = Bundle(msg.data)
        when (msg.what) {
            LlmProtocol.STATUS -> work.post { replyStatus(replyTo, id) }
            LlmProtocol.GENERATE -> {
                requests.open(replyTo.binder, id)
                work.post { generate(replyTo, id, data) }
            }
            LlmProtocol.CANCEL -> cancel(replyTo, id)
            LlmProtocol.UNLOAD -> work.post { releaseModel() }
        }
    }

    /** Stops [to]'s request [id] while it is open; a cancel that crossed its DONE in flight is dropped. */
    private fun cancel(to: Messenger, id: Int) {
        if (!requests.cancel(to.binder, id)) return
        synchronized(lock) {
            if (running.isRunning(id) && handle != 0L) NativeLlm.nativeCancel(handle)
        }
    }

    /**
     * The phone got too hot: the running answer stops cleanly (what is written so far stays with the
     * client). Only a request still in the engine is marked: one whose engine call has returned is not.
     */
    private fun onThermal(status: Int) {
        if (!ThermalPolicy.tooHot(status)) return
        synchronized(lock) {
            if (handle == 0L) return
            val id = running.overheat() ?: return
            Log.i(TAG, "Stopping request $id: thermal status ${ThermalPolicy.name(status)}")
            NativeLlm.nativeCancel(handle)
        }
    }

    private fun replyStatus(to: Messenger, id: Int) {
        val available = NativeLlm.ensureLoaded(this)
        send(to, LlmProtocol.STATUS_REPLY, id, Bundle().apply {
            putBoolean(LlmProtocol.KEY_AVAILABLE, available)
            putString(LlmProtocol.KEY_DEVICES, if (available) NativeLlm.nativeDevices() else "")
            putString(LlmProtocol.KEY_DEVICE, loadedDevice)
        })
    }

    private fun generate(to: Messenger, id: Int, data: Bundle) {
        work.removeCallbacks(release)
        try {
            if (!NativeLlm.ensureLoaded(this)) {
                error(to, id, "This phone cannot run the on-device model (it needs Android 14 and a 64-bit ARM processor).")
                return
            }
            val path = data.getString(LlmProtocol.KEY_MODEL_PATH).orEmpty()
            val device = data.getInt(LlmProtocol.KEY_DEVICE_CHOICE)
            val nCtx = contextFor(data.getInt(LlmProtocol.KEY_N_CTX, 0))
            if (requests.isCancelled(to.binder, id)) return done(to, id, NOTHING_DONE)
            // The limits are read again after loading, which takes seconds (the phone may have warmed up).
            // They are the same for every model (#327): the heat, the answer length and the idle release.
            val limits = ThermalPolicy.prepare(thermal::status, data.getInt(LlmProtocol.KEY_MAX_TOKENS, 256)) { threads ->
                loadUnlessCancelled(to, id, path, device, threads, nCtx)
            } ?: return
            if (!limits.allowed) return hot(to, id)
            // This is the only place a request starts running, and it starts only if Stop was not pressed
            // (while loading, or just now). The check, the reset of the engine's stop flag and the start are
            // one step under the lock cancel() and onThermal() take to set that flag, so a stop lands either
            // before (nothing starts; a heat change is caught by the check below) or after: then the flag
            // stays set (only the next start clears it) and the engine stops at its next check, also while
            // it reads the prompt.
            val started = synchronized(lock) {
                running.startUnlessCancelled(id, cancelled = { requests.isCancelled(to.binder, it) }, resetEngineStop = { NativeLlm.nativeResetCancel(handle) })
            }
            if (!started) return done(to, id, NOTHING_DONE)
            // After the start on purpose: a change to severe just before the start is seen here, one just
            // after it by onThermal(). Returning here ends the request in finally; a stop flag set
            // meanwhile only stays set until the next start clears it.
            if (ThermalPolicy.tooHot(thermal.status())) return hot(to, id)
            val stats = run(to, id, data, limits.maxTokens)
            // The engine returned: the request ends at once, without waiting for the lock, in one atomic
            // step with onThermal()'s mark (see RunningRequest). A heat stop from here on finds nothing,
            // so it cannot turn a finished answer into a hot one; if it set the engine's stop flag just
            // before, the flag stays set only until the next start clears it.
            val hot = running.finish()
            when {
                hot -> hot(to, id)
                stats == null -> error(to, id, NativeLlm.nativeLastError())
                else -> done(
                    to, id, stats, slowed = limits.slowed,
                    cutOff = NativeLlm.Stats.parse(stats)?.cutOff(limits.maxTokens, nCtx) == true,
                )
            }
        } finally {
            running.finish()
            requests.close(to.binder, id)
            work.postDelayed(release, IDLE_MS)
        }
    }

    /**
     * The run ended; [slowed] when the phone's heat held the run below full speed, [cutOff] when the
     * answer stopped at its length limit rather than at its end (the engine reports both as success).
     */
    private fun done(to: Messenger, id: Int, stats: String, slowed: Boolean = false, cutOff: Boolean = false) {
        send(to, LlmProtocol.DONE, id, Bundle().apply {
            putString(LlmProtocol.KEY_STATS, stats)
            putBoolean(LlmProtocol.KEY_SLOWED, slowed)
            putBoolean(LlmProtocol.KEY_CUT_OFF, cutOff)
        })
    }

    /**
     * One load for ThermalPolicy.prepare(): checked before each one, so a request cancelled during an
     * earlier load (Stop, or the keyboard hid) gets the empty DONE and loads nothing more. False after
     * reporting the DONE or the error, which ends the preparation.
     */
    private fun loadUnlessCancelled(to: Messenger, id: Int, path: String, device: Int, threads: Int, nCtx: Int): Boolean {
        if (requests.isCancelled(to.binder, id)) {
            done(to, id, NOTHING_DONE)
            return false
        }
        return ensureModel(to, id, path, device, threads, nCtx)
    }

    /**
     * Loads the model unless it is already loaded the same way. False after reporting the error. The
     * engine takes its thread count at load, so a change of [threads] (the phone warmed up or cooled
     * down) loads the model again. A model that does not load is reported as failed
     * (LlmProtocol.KEY_MODEL_FAILED), so the client goes back to the default (#327).
     */
    private fun ensureModel(to: Messenger, id: Int, path: String, device: Int, threads: Int, nCtx: Int): Boolean {
        val key = "$path#$device#$threads#$nCtx"
        if (handle != 0L && key == loadedKey) return true
        releaseModel()
        send(to, LlmProtocol.LOADING, id, Bundle())
        val start = SystemClock.elapsedRealtime()
        val h = NativeLlm.nativeLoad(path, device, nCtx, threads)
        if (h == 0L) {
            send(to, LlmProtocol.ERROR, id, Bundle().apply {
                putString(LlmProtocol.KEY_TEXT, "The model did not load. ${NativeLlm.nativeLastError()}".trim())
                putBoolean(LlmProtocol.KEY_MODEL_FAILED, true)
            })
            return false
        }
        synchronized(lock) { handle = h }
        loadedKey = key
        loadedDevice = NativeLlm.nativeUsedDevice(h)
        Log.i(TAG, "Loaded $path on $loadedDevice with $threads threads in ${SystemClock.elapsedRealtime() - start} ms")
        send(to, LlmProtocol.LOADED, id, Bundle().apply {
            putString(LlmProtocol.KEY_DEVICE, loadedDevice)
            putLong(LlmProtocol.KEY_MILLIS, SystemClock.elapsedRealtime() - start)
        })
        return true
    }

    /**
     * Streams one answer of at most [maxTokens] to the client: the stats line, or null when the engine
     * failed or was stopped (generate() reports which). [id] is already running (see generate()).
     */
    private fun run(to: Messenger, id: Int, data: Bundle, maxTokens: Int): String? {
        val prompt = data.getString(LlmProtocol.KEY_PROMPT).orEmpty().toByteArray(Charsets.UTF_8)
        val h = synchronized(lock) { handle }
        return NativeLlm.nativeGenerate(
            h, prompt,
            maxTokens,
            data.getFloat(LlmProtocol.KEY_TEMPERATURE, 0.7f),
            0.95f,
            SystemClock.elapsedRealtime().toInt(),
        ) { utf8 ->
            // The engine's own flag stops it (see generate()); this also stops the stream on a cancel or a
            // heat stop and when the client went away. stoppedByHeat() is a lock-free read (see
            // RunningRequest), so streaming never waits for the lock.
            !requests.isCancelled(to.binder, id) && !running.stoppedByHeat(id) &&
                send(to, LlmProtocol.PIECE, id, Bundle().apply { putString(LlmProtocol.KEY_TEXT, String(utf8, Charsets.UTF_8)) })
        }
    }

    private fun releaseModel() {
        val h = synchronized(lock) { handle.also { handle = 0L } }
        if (h == 0L) return
        loadedKey = null
        loadedDevice = ""
        NativeLlm.nativeRelease(h)
        Log.i(TAG, "Released the model")
    }

    /** The phone is too hot: an ERROR flagged hot, with no text (the client says it; see LlmProtocol.KEY_HOT). */
    private fun hot(to: Messenger, id: Int) {
        send(to, LlmProtocol.ERROR, id, Bundle().apply { putBoolean(LlmProtocol.KEY_HOT, true) })
    }

    private fun error(to: Messenger, id: Int, text: String) {
        send(to, LlmProtocol.ERROR, id, Bundle().apply { putString(LlmProtocol.KEY_TEXT, text) })
    }

    private fun send(to: Messenger, what: Int, id: Int, data: Bundle): Boolean = try {
        to.send(Message.obtain(null, what, id, 0).apply { this.data = data })
        true
    } catch (e: RemoteException) {
        false
    }

    internal companion object {
        const val TAG = "TypegrainLlm"
        /** The context every model runs with; a model trained for less gets its own (#327). */
        const val N_CTX = 2048
        /** The least context a request may ask for: the prompts alone take a few hundred tokens. */
        const val MIN_CTX = 512

        /** The context for a request that asked for [requested] (0: no wish): at most [N_CTX]. */
        fun contextFor(requested: Int) = if (requested <= 0) N_CTX else requested.coerceIn(MIN_CTX, N_CTX)
        /** Keep the model warm for the next rewrite, but give the memory back after a few idle minutes. */
        const val IDLE_MS = 5 * 60_000L
        /** Stats for a request stopped before the model wrote anything (see NativeLlm.Stats.parse). */
        const val NOTHING_DONE = "0 0 0 0"
    }
}
