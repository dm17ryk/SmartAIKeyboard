package com.github.dm17ryk.smartaikeyboard.llm

import android.content.Context
import android.os.Build
import android.util.Log

/**
 * The native engine (native/llm: llama.cpp on the Hexagon NPU, OpenCL GPU or CPU). Used only in the
 * ":llm" process (LlmService), so a driver crash or a memory kill never takes the keyboard down.
 */
object NativeLlm {
    /** Order matches tg::Device in native/llm/tg_engine.h. */
    enum class Device { AUTO, NPU, GPU, CPU }

    /** One generation's numbers, for the screen and the logs. */
    data class Stats(val promptTokens: Int, val outputTokens: Int, val promptMs: Long, val outputMs: Long) {
        val outputPerSecond get() = if (outputMs > 0) outputTokens * 1000.0 / outputMs else 0.0

        companion object {
            /** Parses nativeGenerate's "promptTokens outputTokens promptMs outputMs". */
            fun parse(line: String): Stats? {
                val n = line.trim().split(' ').mapNotNull { it.toLongOrNull() }
                return if (n.size == 4) Stats(n[0].toInt(), n[1].toInt(), n[2], n[3]) else null
            }
        }
    }

    /** Receives the answer as it is written; return false to stop. Bytes, because emoji do not survive JNI strings. */
    fun interface PieceCallback {
        fun onPiece(utf8: ByteArray): Boolean
    }

    private const val TAG = "TypegrainLlm"

    @Volatile private var loaded: Boolean? = null

    /**
     * Loads the libraries once. False on phones that cannot run them: not arm64, older than Android 14
     * (the libraries target API 34) or a build without them (an emulator).
     */
    @Synchronized
    fun ensureLoaded(context: Context): Boolean {
        loaded?.let { return it }
        val ok = Build.VERSION.SDK_INT >= 34 && Build.SUPPORTED_64_BIT_ABIS.contains("arm64-v8a") && try {
            System.loadLibrary("typegrain_llm")
            nativeInit(context.applicationInfo.nativeLibraryDir)
            true
        } catch (e: UnsatisfiedLinkError) {
            Log.w(TAG, "The on-device model libraries are not available", e)
            false
        }
        loaded = ok
        return ok
    }

    external fun nativeInit(nativeLibDir: String)
    external fun nativeDevices(): String
    external fun nativeLoad(path: String, device: Int, nCtx: Int, nThreads: Int): Long
    external fun nativeLastError(): String
    external fun nativeUsedDevice(handle: Long): String
    external fun nativeGenerate(
        handle: Long, prompt: ByteArray, maxTokens: Int, temperature: Float, topP: Float, seed: Int, callback: PieceCallback,
    ): String?
    external fun nativeCancel(handle: Long)
    external fun nativeRelease(handle: Long)
}
