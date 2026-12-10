package com.github.dm17ryk.smartaikeyboard.translate

import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentifier

/**
 * Detect for the Translate panel's From (#149): ML Kit language identification. Its model is part of
 * the app (the bundled library), so nothing is downloaded and the text stays on the phone.
 */
class LanguageDetector {
    private var client: LanguageIdentifier? = null
    private var generation = 0

    /** [done] gets the language of [text] as a panel code ("he"), or null when ML Kit is not sure. */
    fun detect(text: String, done: (String?) -> Unit) {
        val run = ++generation
        val c = client ?: LanguageIdentification.getClient().also { client = it }
        c.identifyLanguage(text)
            .addOnSuccessListener { tag -> if (run == generation) done(TranslateLogic.normalize(tag)) }
            .addOnFailureListener { if (run == generation) done(null) }
    }

    fun cancel() {
        generation++
    }

    fun close() {
        cancel()
        client?.close()
        client = null
    }
}
