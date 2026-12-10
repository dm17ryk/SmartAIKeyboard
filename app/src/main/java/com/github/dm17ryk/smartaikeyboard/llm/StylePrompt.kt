package com.github.dm17ryk.smartaikeyboard.llm

/** The styles of #127. Each one is a task the model gets in plain English, whatever the text's language. */
enum class Style(val label: String, private val task: String) {
    LITERARY("Literary", "in rich, figurative literary language, as in a novel"),
    CLASSIC("Classic", "in old-fashioned, elegant language, as in a 19th-century letter"),
    MODERN("Modern", "in plain, current everyday language"),
    FORMAL("Formal", "in a formal style for work and official letters"),
    CASUAL("Casual", "in a casual style, the way friends write to each other"),
    SLANG("Slang", "in street slang and informal words"),
    GEN_Z("Gen Z", "in the slang young people write today (Gen Z), with current words of that language, not English slang translated word by word"),
    PLAIN("Plain language", "in plain, neutral words, replacing any slang");

    /** "Rewrite this text in …" or "Translate this text into Russian, writing it in …". */
    fun task(targetLanguage: String?): String = if (targetLanguage == null) {
        "Rewrite this text $task. Keep the meaning and the language of the text."
    } else {
        "Translate this text into $targetLanguage, writing it $task. Keep the meaning."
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

    fun user(style: Style, targetLanguage: String?, text: String) = "Task: ${style.task(targetLanguage)}\nText: ${text.trim()}"

    fun prompt(format: ChatFormat, style: Style, targetLanguage: String?, text: String) =
        format.prompt(SYSTEM, user(style, targetLanguage, text))
}
