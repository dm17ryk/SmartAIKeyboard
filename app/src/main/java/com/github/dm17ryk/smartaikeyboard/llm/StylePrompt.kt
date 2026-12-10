package com.github.dm17ryk.smartaikeyboard.llm

/**
 * What the panel does to the text (#127, #137): two fixes, then the styles. Each one is a task the model
 * gets in plain English, whatever the text's language. A fix with a target language is a plain,
 * correct translation.
 */
enum class Style(val label: String, private val task: String, val fixes: Boolean = false) {
    FIX(
        "Fix errors",
        "Correct the spelling, grammar and punctuation of this text. Change nothing else: keep the words, " +
            "the style and the language of the text.",
        fixes = true,
    ),
    PUNCTUATION(
        "Punctuation",
        "Correct only the punctuation of this text: commas, periods, question marks, dashes and quotes. " +
            "Keep every word as it is.",
        fixes = true,
    ),
    LITERARY("Literary", "in rich, figurative literary language, as in a novel"),
    CLASSIC("Classic", "in old-fashioned, elegant language, as in a 19th-century letter"),
    MODERN("Modern", "in plain, current everyday language"),
    FORMAL("Formal", "in a formal style for work and official letters"),
    CASUAL("Casual", "in a casual style, the way friends write to each other"),
    SLANG("Slang", "in street slang and informal words"),
    GEN_Z("Gen Z", "in the slang young people write today (Gen Z), with current words of that language, not English slang translated word by word"),
    PLAIN("Plain language", "in plain, neutral words, replacing any slang");

    /**
     * "Rewrite this text in …", "Translate this text into Russian, writing it in …", or a fix. A
     * translation names the text's language when it is known ([sourceLanguage]: "from French into
     * German"), so a word that is spelled the same in two languages is read in the right one; without
     * it, the model finds the language itself.
     */
    fun task(targetLanguage: String?, sourceLanguage: String? = null): String {
        val into = if (sourceLanguage != null) "from $sourceLanguage into $targetLanguage" else "into $targetLanguage"
        return when {
            targetLanguage != null && fixes ->
                "Translate this text $into. Keep the meaning and the tone, and write it correctly."
            targetLanguage != null -> "Translate this text $into, writing it $task. Keep the meaning."
            fixes -> task
            else -> "Rewrite this text $task. Keep the meaning and the language of the text."
        }
    }

    /** The panel's main button: Translate, Fix or Rewrite. */
    fun action(translating: Boolean) = when {
        translating -> "Translate"
        fixes -> "Fix"
        else -> "Rewrite"
    }

    companion object {
        /** What the panel picks before the user has chosen anything. */
        val DEFAULT = FIX
    }
}

/**
 * The words around the user's text. [SYSTEM] is the few-shot prompt that gave the best answers in the
 * #127 bake-off (Gemma 4 E4B on the NPU, same speed as the short prompt): the instructions, a few rules
 * and three worked examples in different languages. Kept word for word as measured (#135).
 */
object StylePrompt {
    const val SYSTEM =
        "You are the rewriting engine of a phone keyboard. Do exactly the task for the user's text. " +
            "Reply with the rewritten text only: no quotes, no explanations, no alternatives." +
            "\n\nRules:\n" +
            "- Slang means the words native speakers of that language really use today, never English slang " +
            "translated word by word.\n" +
            "- Keep the meaning, the person (I/you/he) and the tense. Do not add facts, insults or swearing that " +
            "the text does not have.\n" +
            "- When asked to translate, write natively in the target language and register.\n" +
            "\nExamples:\n" +
            "Task: Rewrite this text in the slang young people write today (Gen Z). Keep the language.\n" +
            "Text: The exam was very hard and I think I failed.\n" +
            "Answer: that exam was brutal ngl, pretty sure I flopped\n" +
            "\nTask: Rewrite this text in modern youth slang. Keep the language.\n" +
            "Text: Мне очень понравился этот фильм, советую посмотреть.\n" +
            "Answer: Фильм просто огонь, зацени обязательно\n" +
            "\nTask: Rewrite this text in a formal register. Keep the language.\n" +
            "Text: יאללה בוא נזוז, מאחרים\n" +
            "Answer: בוא נצא לדרך, אנחנו מאחרים."

    fun user(style: Style, targetLanguage: String?, text: String, sourceLanguage: String? = null) =
        "Task: ${style.task(targetLanguage, sourceLanguage)}\nText: ${text.trim()}"

    /** [sourceLanguage]: the text's language for a translation, when known (see [Style.task]). */
    fun prompt(format: ChatFormat, style: Style, targetLanguage: String?, text: String, sourceLanguage: String? = null) =
        format.prompt(SYSTEM, user(style, targetLanguage, text, sourceLanguage))
}
