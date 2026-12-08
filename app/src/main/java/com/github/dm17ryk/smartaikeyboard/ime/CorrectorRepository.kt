package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.github.dm17ryk.smartaikeyboard.engine.BigramModel
import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.Languages
import com.github.dm17ryk.smartaikeyboard.engine.Lexicon
import com.github.dm17ryk.smartaikeyboard.engine.PersonalModel
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Loads the corrector of the active language in the background (dictionary and word pairs from
 * assets/dict, letter model trained on the dictionary). Only one language is kept in memory at a time.
 * The user's own words are saved per language in files/userdict/<lang>.txt (one word per line) and
 * loaded with the language, so they survive restarts and updates.
 */
class CorrectorRepository(private val context: Context) {

    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "corrector-loader") }
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var loadedLang: String? = null
    @Volatile private var corrector: Corrector? = null
    @Volatile private var requestedLang: String? = null
    private val dictDir = File(context.filesDir, "userdict")
    /** What was learned about the user per language (see [PersonalModel]). */
    private val personalDir = File(context.filesDir, "personal")

    /** Called on the main thread when a language finished loading (or failed: corrector null). */
    var onLoaded: (lang: String, corrector: Corrector?) -> Unit = { _, _ -> }

    /** The corrector for [lang] if it is ready, otherwise null (the keyboard then types plainly). */
    fun get(lang: String): Corrector? = if (loadedLang == lang) corrector else null

    fun isLoading(lang: String): Boolean = requestedLang == lang && loadedLang != lang

    fun request(lang: String, letterRows: List<List<String>>) {
        if (requestedLang == lang) return
        requestedLang = lang
        worker.execute {
            if (requestedLang != lang) return@execute // a newer request superseded this one
            val result = runCatching { load(lang, letterRows) }
                .onFailure { Log.e(TAG, "cannot load corrector for $lang", it) }
                .getOrNull()
            if (requestedLang != lang) return@execute
            corrector = result
            loadedLang = lang
            main.post { onLoaded(lang, result) }
        }
    }

    private fun load(lang: String, letterRows: List<List<String>>): Corrector? {
        val path = "dict/$lang.txt"
        val files = context.assets.list("dict").orEmpty()
        if ("$lang.txt" !in files) return null
        val started = System.currentTimeMillis()
        corrector = null // let the previous language be collected before building the next one
        val lexicon = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { Lexicon.load(it) }
        val bigrams = "$lang.bigrams.txt".takeIf { it in files }?.let { name ->
            context.assets.open("dict/$name").bufferedReader(Charsets.UTF_8).use { BigramModel.load(it, lexicon) }
        }
        val built = Languages.buildCorrector(lang, lexicon, letterRows, bigrams = bigrams)
        val saved = userDictFile(lang)
        if (saved.isFile) saved.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }.forEach(built::addUserWord)
        // Set after loading: only new words are appended.
        built.onWordLearned = { word -> worker.execute { appendWord(lang, word) } }
        built.personal = loadPersonal(lang)
        Log.i(TAG, "corrector $lang: ${lexicon.size} words, context ${bigrams != null}, in ${System.currentTimeMillis() - started} ms")
        return built
    }

    private fun userDictFile(lang: String) = File(dictDir, "$lang.txt")

    private fun personalFile(lang: String) = File(personalDir, "$lang.txt")

    /**
     * One model per language for the life of the keyboard: words typed before a language switch
     * may still be learned into it after switching back, so it must not be replaced by a new copy.
     */
    private val personalModels = java.util.concurrent.ConcurrentHashMap<String, PersonalModel>()

    private fun loadPersonal(lang: String): PersonalModel = personalModels.getOrPut(lang) { readPersonal(lang) }

    private fun readPersonal(lang: String): PersonalModel {
        val file = personalFile(lang)
        if (!file.isFile) return PersonalModel(lang)
        return try {
            file.bufferedReader(Charsets.UTF_8).use { PersonalModel.load(lang, it) }
        } catch (e: java.io.IOException) {
            Log.w(TAG, "cannot read what was learned for $lang", e)
            PersonalModel(lang)
        }
    }

    /** Writes [model] in the background; a half-written file never replaces the saved one. */
    fun savePersonal(model: PersonalModel) {
        worker.execute {
            try {
                personalDir.mkdirs()
                val tmp = File(personalDir, "${model.lang}.tmp")
                tmp.bufferedWriter(Charsets.UTF_8).use { model.save(it) }
                if (!tmp.renameTo(personalFile(model.lang))) Log.w(TAG, "cannot replace the saved model of ${model.lang}")
            } catch (e: java.io.IOException) {
                Log.w(TAG, "cannot save what was learned", e)
            }
        }
    }

    private fun appendWord(lang: String, word: String) {
        try {
            dictDir.mkdirs()
            userDictFile(lang).appendText(word + "\n", Charsets.UTF_8)
        } catch (e: java.io.IOException) {
            Log.w(TAG, "cannot save the word to the user dictionary", e)
        }
    }

    fun shutdown() = worker.shutdownNow()

    private companion object { const val TAG = "CorrectorRepository" }
}
