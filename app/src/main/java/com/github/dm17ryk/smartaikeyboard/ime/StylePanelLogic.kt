package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.llm.Style
import java.util.Locale

/** The pure parts of the Translate & style panel (#133): its target languages, budgets and labels. */
object StylePanelLogic {
    /**
     * A language to translate into: [label] in that language for the chip, [language] in English for the
     * prompt, [code] the language code ("ru"); [language] and [code] are null for Same language.
     */
    data class Target(val label: String, val language: String?, val code: String? = null)

    val SAME_LANGUAGE = Target("Same language", null)

    /** Languages offered after the keyboard's own, the most used ones first. */
    val COMMON = listOf("en", "es", "fr", "de", "it", "pt", "ru", "uk", "he", "ar", "tr", "pl", "hi", "zh", "ja", "ko")

    /** Same language first, then the keyboard's languages, then [COMMON]; each language once. */
    fun targets(keyboardCodes: List<String>): List<Target> {
        val codes = (keyboardCodes.map { it.lowercase(Locale.ROOT) } + COMMON).distinct()
        return listOf(SAME_LANGUAGE) + codes.map { code ->
            val locale = Locale.forLanguageTag(code)
            Target(
                locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) },
                locale.getDisplayLanguage(Locale.ENGLISH),
                code,
            )
        }
    }

    // ------------------------------------------------------------------ the style row (#150)

    /** The mark of a playful style or slang on its chip: a small model may get it wrong. */
    const val FUN_MARK = "✨"

    fun chipLabel(style: Style) = if (style.forFun) "${style.label} $FUN_MARK" else style.label

    /**
     * The style row for a text in [textLanguage] (see [guessLanguage]; null: not known) and a [targetCode]
     * (null: Same language). Every style without a base language shows. A slang shows only when it can
     * rewrite the text in its own way of speaking: the text is in its base language and the answer stays
     * in it (Same language, or a translation into that same language).
     */
    fun styles(textLanguage: String?, targetCode: String?): List<Style> = Style.entries.filter { style ->
        val base = style.base ?: return@filter true
        base == textLanguage && (targetCode == null || targetCode == base)
    }

    /**
     * The text's language for the slangs, from its letters alone. This panel does not use ML Kit's language
     * identification: ML Kit starts only from Translate (see MlKitStart and the privacy policy), and the
     * three slang languages have their own scripts or, for English, plain ASCII words.
     * - Mostly Hebrew letters: "he".
     * - Mostly Cyrillic letters: "ru", unless a letter only Ukrainian or Belarusian uses is there.
     * - Only plain Latin letters (no accents) with at least one common English word: "en".
     * - Anything else, or a text with no letters: null, and no slang shows.
     */
    fun guessLanguage(text: String?): String? {
        if (text.isNullOrBlank()) return null
        var latin = 0
        var cyrillic = 0
        var hebrew = 0
        var other = 0
        for (c in text) {
            if (!c.isLetter()) continue
            when (Character.UnicodeScript.of(c.code)) {
                Character.UnicodeScript.LATIN -> latin++
                Character.UnicodeScript.CYRILLIC -> cyrillic++
                Character.UnicodeScript.HEBREW -> hebrew++
                else -> other++
            }
        }
        val letters = latin + cyrillic + hebrew + other
        if (letters == 0) return null
        return when {
            hebrew * 2 > letters -> "he"
            cyrillic * 2 > letters -> if (text.lowercase(Locale.ROOT).any { it in NOT_RUSSIAN }) null else "ru"
            latin * 2 > letters && isEnglish(text) -> "en"
            else -> null
        }
    }

    /** No accented Latin letter (é, ñ, ü: French, Spanish, German…), and at least one common English word. */
    private fun isEnglish(text: String): Boolean {
        val accented = text.any { it.code > ASCII_END && Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }
        if (accented) return false
        return text.lowercase(Locale.ROOT).split(NOT_LETTER).any { it in ENGLISH_WORDS }
    }

    private const val ASCII_END = 0x7F

    /** Letters of Ukrainian and Belarusian that Russian does not have. */
    private const val NOT_RUSSIAN = "іїєґў"

    private val NOT_LETTER = Regex("[^\\p{L}']+")

    /** Short words nearly every English sentence has; a text with none is not taken for English. */
    private val ENGLISH_WORDS = setOf(
        "the", "a", "an", "and", "or", "but", "i", "you", "he", "she", "it", "we", "they", "me", "my", "your",
        "is", "are", "was", "were", "be", "have", "has", "had", "do", "does", "did", "not", "no", "yes",
        "to", "of", "in", "on", "at", "for", "with", "this", "that", "what", "so", "just", "can", "will",
        "i'm", "it's", "don't", "can't", "let's", "hi", "hello", "thanks", "please", "ok", "okay",
    )

    // ------------------------------------------------------------------ the model

    /** The answer may run a little longer than the text (translation, a fuller style); the context caps it. */
    fun maxTokens(text: String) = (MIN_TOKENS + text.length * 2 / 3).coerceAtMost(MAX_TOKENS)

    /** "NPU", "GPU" or "CPU" from the backend the model loaded on ("HTP0", "GPUOpenCL", "CPU"). */
    fun engineName(device: String) = when {
        device.isEmpty() -> ""
        device.startsWith("HTP") || device.contains("NPU", ignoreCase = true) -> "NPU"
        device.contains("CPU", ignoreCase = true) -> "CPU"
        else -> "GPU"
    }

    private const val MIN_TOKENS = 96
    /**
     * The most any answer asks for. The engine (native-llm 3) gives the answer only the room the prompt
     * leaves in the 2048-token context, so a token-dense script shortens the answer instead of failing.
     */
    private const val MAX_TOKENS = 1024
}
