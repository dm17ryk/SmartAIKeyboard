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

/** The words around the user's text: the same instructions the bake-off measured (#127, #131). */
object StylePrompt {
    const val SYSTEM =
        "You are the rewriting engine of a phone keyboard. Do exactly the task for the user's text. " +
            "Reply with the rewritten text only: no quotes, no explanations, no alternatives."

    fun user(style: Style, targetLanguage: String?, text: String) = "Task: ${style.task(targetLanguage)}\nText: ${text.trim()}"

    fun prompt(format: ChatFormat, style: Style, targetLanguage: String?, text: String) =
        format.prompt(SYSTEM, user(style, targetLanguage, text))
}
