package com.github.dm17ryk.smartaikeyboard.translate

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.TranslateRemoteModel
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.TranslatorOptions

/**
 * Google ML Kit's on-device translation (#149). The text is translated on the phone; each language needs
 * a pack (about 30 MB) that ML Kit downloads from Google, and this class downloads one only when the
 * user taps Download ([download]). Never call [translate] before [missing] says nothing is missing.
 */
class MlKitTranslator : Translator {
    private val manager by lazy { RemoteModelManager.getInstance() }
    private var client: com.google.mlkit.nl.translate.Translator? = null
    private var clientPair: Pair<String, String>? = null
    /** Bumped for every run and cancel, so an older run's result is dropped. */
    private var generation = 0

    override fun translate(from: String?, to: String, text: String, listener: Translator.Listener) {
        val source = from?.let { TranslateLanguage.fromLanguageTag(it) }
        val target = TranslateLanguage.fromLanguageTag(to)
        if (source == null || target == null) {
            listener.onError("This pair has no language pack.")
            return
        }
        val run = ++generation
        clientFor(source, target).translate(text)
            .addOnSuccessListener { answer -> if (run == generation) listener.onDone(answer, ATTRIBUTION) }
            .addOnFailureListener { e ->
                if (run == generation) listener.onError("Could not translate: ${e.message ?: "unknown error"}")
            }
    }

    override fun cancel() {
        generation++
    }

    override fun close() {
        cancel()
        client?.close()
        client = null
        clientPair = null
    }

    /** One client per pair: a new pair closes the old one. */
    private fun clientFor(source: String, target: String): com.google.mlkit.nl.translate.Translator {
        val pair = source to target
        client?.takeIf { clientPair == pair }?.let { return it }
        client?.close()
        val options = TranslatorOptions.Builder().setSourceLanguage(source).setTargetLanguage(target).build()
        return Translation.getClient(options).also { client = it; clientPair = pair }
    }

    /**
     * Which of [codes] have no pack on the phone yet; [done] gets them in order (empty: ready). English is
     * built in, so it is never checked or missing.
     */
    fun missing(codes: List<String>, done: (List<String>) -> Unit) {
        val wanted = TranslateLogic.remotePacks(codes)
        if (wanted.isEmpty()) return done(emptyList())
        val have = BooleanArray(wanted.size)
        var left = wanted.size
        wanted.forEachIndexed { i, code ->
            manager.isModelDownloaded(model(code))
                .addOnSuccessListener { have[i] = it }
                .addOnCompleteListener {
                    if (--left == 0) done(wanted.filterIndexed { j, _ -> !have[j] })
                }
        }
    }

    /**
     * Downloads the packs for [codes] from Google: only on the user's tap. [wifiOnly] waits for Wi-Fi.
     * [done] gets null when all of them are on the phone, or what went wrong.
     */
    fun download(codes: List<String>, wifiOnly: Boolean, done: (String?) -> Unit) {
        val packs = TranslateLogic.remotePacks(codes)
        if (packs.isEmpty()) return done(null)
        val conditions = DownloadConditions.Builder().apply { if (wifiOnly) requireWifi() }.build()
        var left = packs.size
        var error: String? = null
        for (code in packs) {
            manager.download(model(code), conditions)
                .addOnFailureListener { e -> error = e.message ?: "the download failed" }
                .addOnCompleteListener { if (--left == 0) done(error) }
        }
    }

    companion object {
        /** What the status line shows next to an ML Kit answer, as Google's attribution rules ask. */
        const val ATTRIBUTION = "Powered by Google Translate · on this phone"

        /** The languages ML Kit has packs for, as lower-case codes. */
        fun languages(): Set<String> = TranslateLanguage.getAllLanguages().map { it.lowercase() }.toSet()

        /**
         * The packs on the phone; [done] gets their language codes, or null when the list cannot be read.
         * ML Kit lists built-in English too; it is left out, since it cannot be deleted.
         */
        fun downloaded(done: (List<String>?) -> Unit) {
            RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
                .addOnSuccessListener { models -> done(TranslateLogic.remotePacks(models.map { it.language }).sorted()) }
                .addOnFailureListener { done(null) }
        }

        /** Deletes the pack for [code]; [done] gets null, or what went wrong. */
        fun delete(code: String, done: (String?) -> Unit) {
            RemoteModelManager.getInstance().deleteDownloadedModel(model(code))
                .addOnSuccessListener { done(null) }
                .addOnFailureListener { e -> done(e.message ?: "could not delete it") }
        }

        /** Never for English ([TranslateLogic.BUILT_IN_PACK]): ML Kit's reference says not to make one. */
        private fun model(code: String) = TranslateRemoteModel.Builder(code).build()
    }
}
