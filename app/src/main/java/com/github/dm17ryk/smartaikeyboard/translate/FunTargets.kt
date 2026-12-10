package com.github.dm17ryk.smartaikeyboard.translate

/**
 * The extras at the end of the Translate panel's To menu (#150): fan and constructed languages, which
 * only the on-device AI model writes (a small model knows them poorly, so the panel marks its answer
 * "for fun"), and the exact [Encoder]s, which need no model at all. They are never a From language.
 *
 * Codes are private-use tags ("x-klingon"), so they never clash with a real language code. Studio-owned
 * names (Klingon, Na'vi, Dothraki, High Valyrian) appear here as plain names for the menu only: no logos,
 * no fonts, and nothing of them in store texts or screenshots.
 *
 * Esperanto is not here: Google ML Kit has a language pack for it, so it is an ordinary language of the
 * menus and translates exactly (or on the AI model when the user picks AI).
 */
object FunTargets {
    /**
     * A fan language: [name] in the menu, [native] its own name when it has one, [prompt] the name the AI
     * model gets ("Translate this text into …"), [aliases] more names the search finds it by.
     */
    data class Fan(
        val code: String,
        val name: String,
        val native: String,
        val icon: String,
        val prompt: String,
        val aliases: List<String> = emptyList(),
    )

    val FAN = listOf(
        Fan("x-klingon", "Klingon", "tlhIngan Hol", "⚔️", "Klingon (tlhIngan Hol), the constructed language from Star Trek, in its Latin spelling"),
        Fan("x-quenya", "Elvish (Quenya)", "Quenya", "🧝", "Quenya, Tolkien's High-elven language, in its Latin spelling", listOf("Elvish", "Tolkien")),
        Fan("x-sindarin", "Elvish (Sindarin)", "Sindarin", "🧝", "Sindarin, Tolkien's Grey-elven language, in its Latin spelling", listOf("Elvish", "Tolkien")),
        Fan("x-dothraki", "Dothraki", "Lekh Dothraki", "🐎", "Dothraki, the constructed language from Game of Thrones"),
        Fan("x-valyrian", "High Valyrian", "Valyrio Udrir", "🐉", "High Valyrian, the constructed language from Game of Thrones", listOf("Valyrian")),
        Fan("x-navi", "Na'vi", "Na'vi", "🌿", "Na'vi, the constructed language from the film Avatar", listOf("Navi")),
        Fan("x-tokipona", "Toki Pona", "toki pona", "🙂", "Toki Pona, the minimalist constructed language", listOf("Tokipona")),
    )

    private val FAN_BY_CODE = FAN.associateBy { it.code }

    /** The fan languages, then the encoders: the order they take at the end of the To menu. */
    val CODES: List<String> = FAN.map { it.code } + Encoder.entries.map { it.code }

    fun fan(code: String?): Fan? = FAN_BY_CODE[code]

    fun isFan(code: String?) = code in FAN_BY_CODE

    fun isEncoder(code: String?) = Encoder.of(code) != null

    /** A fan language or an encoder: only ever a To language. */
    fun isExtra(code: String?) = isFan(code) || isEncoder(code)

    /** The menu name ("High Valyrian", "Morse code"), or null for a real language. */
    fun name(code: String): String? = fan(code)?.name ?: Encoder.of(code)?.label

    /** The fan language's own name, or the menu name; null for a real language. */
    fun nativeName(code: String): String? = fan(code)?.native ?: Encoder.of(code)?.label

    fun icon(code: String): String? = fan(code)?.icon ?: Encoder.of(code)?.icon

    /** More names the search finds an extra by (see [LanguageSearch]). */
    fun aliases(code: String): List<String> = fan(code)?.aliases ?: Encoder.of(code)?.aliases ?: emptyList()
}
