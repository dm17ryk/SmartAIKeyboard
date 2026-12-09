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
 */
class LlmService : Service() {
    private val worker = HandlerThread("llm-worker").apply { start() }
    private val work = Handler(worker.looper)
    private val incoming = Messenger(Handler(Looper.getMainLooper()) { onMessage(it); true })

    @Volatile private var handle = 0L
    private var loadedKey: String? = null
    private var loadedDevice = ""
    private val release = Runnable { releaseModel() }

    override fun onBind(intent: Intent?): IBinder = incoming.binder

    override fun onDestroy() {
        work.post { releaseModel() }
        worker.quitSafely()
        super.onDestroy()
    }

    private fun onMessage(msg: Message) {
        val replyTo = msg.replyTo ?: return
        val data = Bundle(msg.data)
        when (msg.what) {
            LlmProtocol.STATUS -> work.post { replyStatus(replyTo, msg.arg1) }
            LlmProtocol.GENERATE -> work.post { generate(replyTo, msg.arg1, data) }
            LlmProtocol.CANCEL -> handle.takeIf { it != 0L }?.let { NativeLlm.nativeCancel(it) }
            LlmProtocol.UNLOAD -> work.post { releaseModel() }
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
            if (!ensureModel(to, id, path, device)) return
            val stats = run(to, id, data)
            if (stats != null) send(to, LlmProtocol.DONE, id, Bundle().apply { putString(LlmProtocol.KEY_STATS, stats) })
        } finally {
            work.postDelayed(release, IDLE_MS)
        }
    }

    /** Loads the model unless it is already loaded the same way. False after reporting the error. */
    private fun ensureModel(to: Messenger, id: Int, path: String, device: Int): Boolean {
        val key = "$path#$device"
        if (handle != 0L && key == loadedKey) return true
        releaseModel()
        send(to, LlmProtocol.LOADING, id, Bundle())
        val start = SystemClock.elapsedRealtime()
        val h = NativeLlm.nativeLoad(path, device, N_CTX, N_THREADS)
        if (h == 0L) {
            error(to, id, "The model did not load. ${NativeLlm.nativeLastError()}".trim())
            return false
        }
        handle = h
        loadedKey = key
        loadedDevice = NativeLlm.nativeUsedDevice(h)
        Log.i(TAG, "Loaded $path on $loadedDevice in ${SystemClock.elapsedRealtime() - start} ms")
        send(to, LlmProtocol.LOADED, id, Bundle().apply {
            putString(LlmProtocol.KEY_DEVICE, loadedDevice)
            putLong(LlmProtocol.KEY_MILLIS, SystemClock.elapsedRealtime() - start)
        })
        return true
    }

    /** Streams one answer to the client; the stats line, or null after reporting an error. */
    private fun run(to: Messenger, id: Int, data: Bundle): String? {
        val prompt = data.getString(LlmProtocol.KEY_PROMPT).orEmpty().toByteArray(Charsets.UTF_8)
        val result = NativeLlm.nativeGenerate(
            handle, prompt,
            data.getInt(LlmProtocol.KEY_MAX_TOKENS, 256),
            data.getFloat(LlmProtocol.KEY_TEMPERATURE, 0.7f),
            0.95f,
            SystemClock.elapsedRealtime().toInt(),
        ) { utf8 ->
            // A client that went away stops the answer.
            send(to, LlmProtocol.PIECE, id, Bundle().apply { putString(LlmProtocol.KEY_TEXT, String(utf8, Charsets.UTF_8)) })
        }
        if (result == null) error(to, id, NativeLlm.nativeLastError())
        return result
    }

    private fun releaseModel() {
        val h = handle
        if (h == 0L) return
        handle = 0L
        loadedKey = null
        loadedDevice = ""
        NativeLlm.nativeRelease(h)
        Log.i(TAG, "Released the model")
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

    private companion object {
        const val TAG = "TypegrainLlm"
        const val N_CTX = 2048
        const val N_THREADS = 4
        /** Keep the model warm for the next rewrite, but give the memory back after a few idle minutes. */
        const val IDLE_MS = 5 * 60_000L
    }
}
