package com.github.dm17ryk.smartaikeyboard.llm

/**
 * What the panel does to the text (#127, #137): two fixes, then the styles. Each one is a task the model
 * gets in plain English, whatever the text's language. A fix with a target language is a plain,
 * correct translation.
 *
 * After Plain language come the playful styles and the slangs (#150), marked [forFun]: a small model
 * knows them poorly. A slang has a [base] language (a code: "ru", "en", "he") and shows only for text
 * in it; its label is in that language. Adding one is one line here: a label, a task, its base.
 */
enum class Style(
    val label: String,
    private val task: String,
    val fixes: Boolean = false,
    val forFun: Boolean = false,
    val base: String? = null,
) {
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
    PLAIN("Plain language", "in plain, neutral words, replacing any slang"),

    // Playful styles (#150): any language.
    YODA("Yoda", "the way Yoda speaks: the verb and object first, the subject last, short and wise", forFun = true),
    PIRATE("Pirate", "like an old-time pirate, with pirate words and exclamations of that language (arr, matey, ahoy in English)", forFun = true),
    SHAKESPEARE("Shakespearean", "in the lofty, theatrical style of Shakespeare's plays (thou, thee, hath, doth in English; the same old, poetic stage style in other languages)", forFun = true),

    // Slangs and dialects (#150): only for text in their base language.
    FENYA("Феня", "in Russian thieves' cant (феня, блатная музыка), with words like ксива, малява, шмон, фраер, хаза, шухер", forFun = true, base = "ru"),
    ODESSA("Одесский говор", "in Odessa Jewish speech (одесский говор): its humour, Yiddish turns and word order, like «шоб я так жил», «таки да», «не делайте мне нервы»", forFun = true, base = "ru"),
    PADONKI("Олбанский", "in the 2000s Russian internet slang олбанский (язык падонков), with deliberate misspellings like «превед», «аффтар жжот», «зачот», «йа креведко»", forFun = true, base = "ru"),
    COCKNEY("Cockney", "in Cockney rhyming slang, replacing words with rhyming phrases like apples and pears (stairs), dog and bone (phone), plates of meat (feet)", forFun = true, base = "en"),
    SCOTS("Scots", "in Scots, with words like aye, wee, ken, bairn, dinnae, cannae, braw, lassie", forFun = true, base = "en"),
    AUSSIE("Aussie slang", "in Australian slang, with words like arvo, brekkie, mate, reckon, heaps, no worries, fair dinkum", forFun = true, base = "en"),
    JAZZ("1920s jazz", "in 1920s American jazz-age slang, with words like the bee's knees, swell, the cat's pajamas, ritzy, giggle water", forFun = true, base = "en"),
    ARMY("סלנג צבאי", "in Israeli army slang (סלנג צבאי), with words like ג׳ובניק, חפ״ש, פזצט״א, סגירה, יציאה הביתה", forFun = true, base = "he"),
    YIDDISH("בטעם יידיש", "in Hebrew with a Yiddish flavour, with the Yiddish words Hebrew speakers use, like נו, נודניק, שלומיאל, שמאטע, פרצוף, חוצפה", forFun = true, base = "he");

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
