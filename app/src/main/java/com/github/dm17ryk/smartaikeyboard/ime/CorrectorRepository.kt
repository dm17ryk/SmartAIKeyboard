package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import com.github.dm17ryk.smartaikeyboard.engine.BigramModel
import com.github.dm17ryk.smartaikeyboard.engine.Corrector
import com.github.dm17ryk.smartaikeyboard.engine.Languages
import com.github.dm17ryk.smartaikeyboard.engine.Lexicon
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Loads the corrector of the active language in the background (dictionary and word pairs from
 * assets/dict, letter model trained on the dictionary). Only one language is kept in memory at a time;
 * the words the user insisted on are kept per language and restored when the language is loaded again.
 */
class CorrectorRepository(private val context: Context) {

    private val worker: ExecutorService = Executors.newSingleThreadExecutor { r -> Thread(r, "corrector-loader") }
    private val main = Handler(Looper.getMainLooper())

    @Volatile private var loadedLang: String? = null
    @Volatile private var corrector: Corrector? = null
    @Volatile private var requestedLang: String? = null
    /** Learned words of languages that are not loaded right now (touched only on the worker thread). */
    private val learnedWords = HashMap<String, List<String>>()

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
        val previous = corrector
        val previousLang = loadedLang
        if (previous != null && previousLang != null) learnedWords[previousLang] = previous.learnedWords()
        corrector = null // let the previous language be collected before building the next one
        val lexicon = context.assets.open(path).bufferedReader(Charsets.UTF_8).use { Lexicon.load(it) }
        val bigrams = "$lang.bigrams.txt".takeIf { it in files }?.let { name ->
            context.assets.open("dict/$name").bufferedReader(Charsets.UTF_8).use { BigramModel.load(it, lexicon) }
        }
        val built = Languages.buildCorrector(lang, lexicon, letterRows, bigrams = bigrams)
        learnedWords[lang]?.forEach(built::addUserWord)
        Log.i(TAG, "corrector $lang: ${lexicon.size} words, context ${bigrams != null}, in ${System.currentTimeMillis() - started} ms")
        return built
    }

    fun shutdown() = worker.shutdownNow()

    private companion object { const val TAG = "CorrectorRepository" }
}
