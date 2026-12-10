package com.github.dm17ryk.smartaikeyboard.sound

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.github.dm17ryk.smartaikeyboard.settings.SoundPrefs
import java.io.File
import java.io.IOException
import java.util.concurrent.Executors
import kotlin.random.Random

/**
 * Plays the key sounds (#20), one player for the whole app (the keyboard and the settings preview).
 *
 * The chosen profile's sounds are made once by [SoundSynth] on a background thread, kept as small WAV
 * files in the cache, and preloaded into a [SoundPool], so a key sounds within milliseconds of the touch
 * and the main thread never waits. Each press plays one of several takes at a slightly different pitch
 * and loudness. The settings are followed as they change; all state lives on the main thread.
 */
class KeySoundPlayer private constructor(context: Context) {

    private val app = context.applicationContext
    private val prefs = SoundPrefs(app)
    private val audio: AudioManager? = app.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    private val worker = Executors.newSingleThreadExecutor { r ->
        Thread(r, "key-sounds").apply { isDaemon = true; priority = Thread.MIN_PRIORITY }
    }
    private val random = Random.Default

    /** The chosen sound profile. */
    var profile = prefs.profile
        private set
    private var volumePct = prefs.volumePct
    private var muteWhenSilent = prefs.muteWhenSilent

    private var pool: SoundPool? = null
    /** The profile whose sounds are in [pool] or on their way there. */
    private var loadedProfile: SoundProfile? = null
    /** Bumped on each profile change, so a late load of an older profile is dropped. */
    private var generation = 0
    /** Sound ids of the loaded profile, by kind: one per take. */
    private var ids: Map<KeySound, IntArray> = emptyMap()
    private val ready = HashSet<Int>()
    private val lastTake = IntArray(KeySound.entries.size) { -1 }
    /** A sound the settings asked to hear before it was loaded: played as soon as it is. */
    private var pending: KeySound? = null

    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> reload() }

    init {
        prefs.listen(listener)
        prepare()
    }

    /** A [kind] key went [down] or came back up. */
    fun key(kind: KeySound, down: Boolean) {
        SoundRules.soundFor(profile, kind, down)?.let { play(it) }
    }

    /** Plays [kind] at [gain] of the volume, if the settings and the phone's ringer allow. */
    fun play(kind: KeySound, gain: Float = 1f) {
        if (!SoundRules.mayPlay(profile, volumePct, muteWhenSilent, muteWhenSilent && phoneSilent())) return
        val volume = SoundRules.volume(volumePct) * gain
        if (profile == SoundProfile.SYSTEM) {
            audio?.playSoundEffect(systemEffect(kind), volume)
            return
        }
        val takes = ids[kind] ?: return
        val take = SoundRules.variant(random, takes.size, lastTake[kind.ordinal])
        lastTake[kind.ordinal] = take
        val id = takes[take]
        if (id !in ready) return
        val v = volume * SoundRules.gain(random)
        pool?.play(id, v, v, 1, 0, SoundRules.rate(random))
    }

    /** For the settings: plays [kind] of the chosen profile, waiting for it to load if it is new. */
    fun preview(kind: KeySound) {
        reload()
        val takes = ids[kind]
        if (profile.synthesized && (takes == null || takes.any { it !in ready })) pending = kind else play(kind)
    }

    /** Why a key would make no sound now, in the settings' words; null when it would sound. */
    fun quietReason(): String? = when {
        profile == SoundProfile.NONE -> "Choose a sound above."
        volumePct == 0 -> "The volume is at 0%."
        muteWhenSilent && phoneSilent() -> "The phone is on silent or vibrate, so the keys are quiet."
        else -> null
    }

    private fun phoneSilent(): Boolean = audio?.ringerMode?.let { it != AudioManager.RINGER_MODE_NORMAL } ?: false

    private fun reload() {
        profile = prefs.profile
        volumePct = prefs.volumePct
        muteWhenSilent = prefs.muteWhenSilent
        prepare()
    }

    /** Makes and loads the chosen profile's sounds if they are not loaded yet; frees them when none are needed. */
    private fun prepare() {
        val wanted = profile.takeIf { it.synthesized }
        if (wanted == loadedProfile) return
        generation++
        unloadAll()
        loadedProfile = wanted
        if (wanted == null) {
            pool?.release()
            pool = null
            return
        }
        val gen = generation
        worker.execute {
            val files = writeFiles(wanted)
            main.post { if (gen == generation) load(files) }
        }
    }

    private fun unloadAll() {
        pool?.let { p -> ids.values.forEach { takes -> takes.forEach { p.unload(it) } } }
        ids = emptyMap()
        ready.clear()
        lastTake.fill(-1)
    }

    private fun load(files: Map<KeySound, List<File>>) {
        val p = pool ?: newPool().also { pool = it }
        ids = files.mapValues { (_, list) -> IntArray(list.size) { p.load(list[it].path, 1) } }
    }

    private fun newPool(): SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build(),
        )
        .build()
        .apply {
            // Made on the main thread, so this is called there too.
            setOnLoadCompleteListener { _, id, status ->
                if (status != 0) {
                    Log.w(TAG, "key sound $id did not load ($status)")
                    return@setOnLoadCompleteListener
                }
                ready += id
                val wanted = pending
                if (wanted != null && ids[wanted]?.all { it in ready } == true) {
                    pending = null
                    play(wanted)
                }
            }
        }

    /** Makes the WAV files of [p] that are not in the cache yet (on the worker thread). */
    private fun writeFiles(p: SoundProfile): Map<KeySound, List<File>> {
        val root = File(app.cacheDir, CACHE_DIR)
        val dir = File(root, "v$SYNTH_VERSION/${p.name.lowercase()}")
        val out = mutableMapOf<KeySound, List<File>>()
        try {
            // Sounds of an older version of the code are made again: drop them.
            root.listFiles()?.filter { it.name != "v$SYNTH_VERSION" }?.forEach { it.deleteRecursively() }
            dir.mkdirs()
            for (kind in KeySound.entries) {
                val takes = (0 until SoundRules.VARIANTS).mapNotNull { v ->
                    val file = File(dir, "${kind.name.lowercase()}_$v.wav")
                    if (file.length() > 0) return@mapNotNull file
                    val samples = SoundSynth.render(p, kind, v) ?: return@mapNotNull null
                    val tmp = File(dir, file.name + ".tmp")
                    tmp.writeBytes(Wav.encode(samples))
                    if (tmp.renameTo(file)) file else null
                }
                if (takes.isNotEmpty()) out[kind] = takes
            }
        } catch (e: IOException) {
            Log.w(TAG, "key sounds of $p not written", e)
        }
        return out
    }

    companion object {
        private const val TAG = "KeySounds"
        private const val MAX_STREAMS = 8
        private const val CACHE_DIR = "key_sounds"
        /** Raise when [SoundSynth] changes, so the cached files are made again. */
        private const val SYNTH_VERSION = 1

        @SuppressLint("StaticFieldLeak") // the application context only
        @Volatile private var instance: KeySoundPlayer? = null

        /** The app's player; call it on the main thread. */
        fun get(context: Context): KeySoundPlayer =
            instance ?: synchronized(this) { instance ?: KeySoundPlayer(context).also { instance = it } }

        /** The phone's own click for [kind] (the "Phone click" profile). */
        fun systemEffect(kind: KeySound): Int = when (kind) {
            KeySound.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeySound.DELETE -> AudioManager.FX_KEYPRESS_DELETE
            KeySound.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
    }
}
