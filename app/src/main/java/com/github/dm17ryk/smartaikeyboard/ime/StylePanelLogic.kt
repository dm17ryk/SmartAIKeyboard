package com.github.dm17ryk.smartaikeyboard.ime

import java.util.Locale

/** The pure parts of the Translate & style panel (#133): its target languages, budgets and labels. */
object StylePanelLogic {
    /** A language to translate into: [label] in that language for the chip, [language] in English for the prompt. */
    data class Target(val label: String, val language: String?)

    val SAME_LANGUAGE = Target("Same language", null)

    /** Languages offered after the keyboard's own, the most used ones first. */
    val COMMON = listOf("en", "es", "fr", "de", "it", "pt", "ru", "uk", "he", "ar", "tr", "pl", "hi", "zh", "ja", "ko")

    /** Same language first, then the keyboard's languages, then [COMMON]; each language once. */
    fun targets(keyboardCodes: List<String>): List<Target> {
        val codes = (keyboardCodes.map { it.lowercase(Locale.ROOT) } + COMMON).distinct()
        return listOf(SAME_LANGUAGE) + codes.map { code ->
            val locale = Locale.forLanguageTag(code)
            Target(locale.getDisplayLanguage(locale).replaceFirstChar { it.titlecase(locale) }, locale.getDisplayLanguage(Locale.ENGLISH))
        }
    }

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
