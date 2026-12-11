package com.github.dm17ryk.smartaikeyboard.about

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

/**
 * The change notes of this build (asset changes/changes.json, see CollectChangeNotes) and what this
 * phone knows of each (#223): when it arrived, its events' counts then, and a hand-set Done.
 */
object ChangeLog {
    private const val TAG = "ChangeLog"
    const val ASSET = "changes/changes.json"
    /** Shared-preferences file: seen.<id> (ms), base.<id> (TestGuide.encodeCounts), done.<id>. */
    private const val FILE = "change_notes"
    private const val SEEN = "seen."
    private const val BASE = "base."
    private const val DONE = "done."

    /** The notes in this build, newest merge first. A note that cannot be read is left out (a unit test catches it first). */
    fun load(context: Context): List<DatedNote> {
        val text = try {
            context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        } catch (e: IOException) {
            Log.w(TAG, "no change notes in this build", e)
            return emptyList()
        }
        val notes = try {
            JSONObject(text).getJSONArray("notes")
        } catch (e: JSONException) {
            Log.w(TAG, "cannot read the change notes", e)
            return emptyList()
        }
        return (0 until notes.length()).mapNotNull { i ->
            val item = notes.optJSONObject(i) ?: return@mapNotNull null
            val parsed = ChangeNotes.parse(item.optString("id"), item.optString("text"))
            if (parsed.note == null) Log.w(TAG, "note ${item.optString("id")}: ${parsed.errors}")
            parsed.note?.let { DatedNote(it, item.optLong("time")) }
        }.sortedByDescending { it.mergedAt }
    }

    /** When this build was installed or updated to: the moment the notes new in it arrived. */
    fun installedAt(context: Context): Long {
        val now = System.currentTimeMillis()
        return try {
            context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime.coerceAtMost(now)
        } catch (e: Exception) {
            now
        }
    }

    /**
     * Notes seen for the first time arrived with the installed build: they keep its install time and
     * their events' counts now. Reads the asset; the keyboard calls it off the main thread at start.
     */
    fun register(context: Context, notes: List<DatedNote> = load(context)) {
        FeatureUse.init(context)
        val prefs = prefs(context)
        val fresh = notes.filterNot { prefs.contains(SEEN + it.note.id) }
        if (fresh.isEmpty()) return
        val arrived = installedAt(context)
        val uses = FeatureUse.snapshot()
        val editor = prefs.edit()
        for (dated in fresh) {
            editor.putLong(SEEN + dated.note.id, arrived)
            editor.putString(BASE + dated.note.id, TestGuide.encodeCounts(TestGuide.baseline(dated.note.events, uses)))
        }
        editor.apply()
    }

    /** What this phone knows of the note [id]; one not registered yet counts as arrived at [installed]. */
    fun state(context: Context, id: String, installed: Long = installedAt(context)): NoteState {
        val prefs = prefs(context)
        return NoteState(
            prefs.getLong(SEEN + id, installed),
            TestGuide.decodeCounts(prefs.getString(BASE + id, null)),
            prefs.getBoolean(DONE + id, false),
        )
    }

    fun setDone(context: Context, id: String, done: Boolean) {
        prefs(context).edit().putBoolean(DONE + id, done).apply()
    }

    /** The test guide of this build: every note, untried first (see [TestGuide]). */
    fun guide(context: Context, notes: List<DatedNote> = load(context)): List<GuideEntry> {
        register(context, notes)
        val uses = FeatureUse.snapshot()
        val installed = installedAt(context)
        return TestGuide.order(notes.map { TestGuide.entry(it, state(context, it.note.id, installed), uses) })
    }

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
}
