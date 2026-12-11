package com.github.dm17ryk.smartaikeyboard.debug

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

/** Debug-mode settings, kept apart from the keyboard style. */
class DebugPrefs(context: Context) {
    private val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Debug mode: log keys, corrections and engine decisions, and send them to the debug repository. */
    var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, false)
        set(v) = prefs.edit().putBoolean(KEY_ENABLED, v).apply()

    private val tokenStore = TokenStore(PrefsSlots(prefs), KeystoreCipher())

    /** GitHub token with access to the debug repository only (logs up, new builds down); kept encrypted. */
    val token: String get() = tokenStore.read()

    /** Whether a token is saved; does not decrypt it, so it is cheap on the main thread. */
    val hasToken: Boolean get() = tokenStore.isSaved()

    /** Saves the token encrypted, or deletes it when blank; false if it could not be encrypted or stored. Off the main thread only. */
    fun saveToken(value: String): Boolean = tokenStore.write(value)

    var lastUploadAt: Long
        get() = prefs.getLong(KEY_LAST_UPLOAD, 0L)
        set(v) = prefs.edit().putLong(KEY_LAST_UPLOAD, v).apply()

    var lastUpdateCheckAt: Long
        get() = prefs.getLong(KEY_LAST_CHECK, 0L)
        set(v) = prefs.edit().putLong(KEY_LAST_CHECK, v).apply()

    /** Human-readable result of the last upload or update check, shown in settings. */
    var status: String
        get() = prefs.getString(KEY_STATUS, "").orEmpty()
        set(v) = prefs.edit().putString(KEY_STATUS, v).apply()

    companion object {
        /** Shared-preferences file name; holds the token, so it is excluded from backup (backup_rules.xml, data_extraction_rules.xml). */
        const val FILE = "debug"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_LAST_UPLOAD = "last_upload"
        private const val KEY_LAST_CHECK = "last_check"
        private const val KEY_STATUS = "status"
    }
}

private class PrefsSlots(private val prefs: SharedPreferences) : SecretSlots {
    override fun get(key: String): String? = prefs.getString(key, null)

    /** commit(), not apply(): old token keys are deleted right after, so the new value must be on disk first. Never on the main thread. */
    override fun put(values: Map<String, String?>): Boolean {
        val editor = prefs.edit()
        values.forEach { (key, value) -> if (value == null) editor.remove(key) else editor.putString(key, value) }
        return editor.commit()
    }
}

/**
 * The debug log: one JSON object per line in files/debug/pending, written off the main thread.
 * Nothing is written unless debug mode is on, and nothing while [paused] (password and private
 * fields). [DebugSync] sends the finished files to the debug repository and deletes them.
 */
object DebugLog {
    private const val TAG = "DebugLog"
    /** Folder under filesDir for the logs; excluded from backup (backup_rules.xml, data_extraction_rules.xml). */
    const val DIR = "debug"
    /** A file is closed and queued for upload once it grows past this size. */
    private const val MAX_FILE_BYTES = 256 * 1024
    /** Events kept in memory for a crash report: the last moments before it. */
    const val RECENT_EVENTS = 200

    private val writer = Executors.newSingleThreadExecutor { r -> Thread(r, "debug-log") }
    @Volatile private var dir: File? = null
    @Volatile var enabled: Boolean = false
        private set
    /** True in fields whose text must never be recorded. */
    @Volatile var paused: Boolean = false
    private var current: File? = null // touched only on the writer thread

    fun init(context: Context) {
        dir = File(File(context.filesDir, DIR), "pending").apply { mkdirs() }
        enabled = DebugPrefs(context).enabled
    }

    /** Finds the log directory when nothing in this process has called [init] yet (e.g. Settings alone). */
    fun ensureInit(context: Context) {
        if (dir == null) init(context)
    }

    fun setEnabled(context: Context, on: Boolean) {
        DebugPrefs(context).enabled = on
        if (dir == null) init(context)
        enabled = on
        if (!on) recent.clear()
    }

    /** Records one event: [type] plus its fields (strings, numbers, booleans, lists, maps). */
    fun event(type: String, vararg fields: Pair<String, Any?>) {
        if (!enabled || paused) return
        val line = JSONObject().apply {
            put("t", System.currentTimeMillis())
            put("e", type)
            fields.forEach { (k, v) -> put(k, toJson(v)) }
        }.toString()
        recent.add(line)
        writer.execute { append(line) }
    }

    /** The last events logged in this process, oldest first, as their JSON lines; for a crash report (#241). */
    private val recent = RecentLines(RECENT_EVENTS)

    /** The last events logged, oldest first; empty while Debug mode is off. Kept in memory only. */
    fun recentEvents(): List<String> = if (enabled) recent.snapshot() else emptyList()

    private fun append(line: String) {
        val d = dir ?: return
        try {
            val file = current ?: File(d, "${STAMP.get()!!.format(Date())}.jsonl.part").also { current = it }
            file.appendText(line + "\n", Charsets.UTF_8)
            if (file.length() > MAX_FILE_BYTES) current = null
        } catch (e: java.io.IOException) {
            Log.w(TAG, "cannot write the debug log", e)
        }
    }

    /**
     * Closes the file being written and returns every finished file, oldest first. Blocks until the
     * events logged so far are on disk; call it off the main thread.
     */
    fun closeAndList(): List<File> = writer.submit<List<File>> {
        current = null
        val d = dir ?: return@submit emptyList()
        d.listFiles().orEmpty().filter { it.name.endsWith(".part") }.forEach { part ->
            part.renameTo(File(d, part.name.removeSuffix(".part")))
        }
        d.listFiles().orEmpty().filter { it.name.endsWith(".jsonl") }.sortedBy { it.name }
    }.get()

    private fun toJson(v: Any?): Any = when (v) {
        null -> JSONObject.NULL
        is Map<*, *> -> JSONObject().apply { v.forEach { (k, x) -> put(k.toString(), toJson(x)) } }
        is Iterable<*> -> JSONArray().apply { v.forEach { put(toJson(it)) } }
        is Double -> if (v.isFinite()) Math.round(v * 100) / 100.0 else v.toString()
        is Number, is Boolean, is String -> v
        else -> v.toString()
    }

    private val STAMP: ThreadLocal<SimpleDateFormat> =
        ThreadLocal.withInitial { SimpleDateFormat("yyyyMMdd-HHmmss-SSS", Locale.US) }
}
