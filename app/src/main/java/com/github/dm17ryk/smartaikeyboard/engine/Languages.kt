package com.github.dm17ryk.smartaikeyboard.engine

/** Per-language rules and the one place where a [Corrector] gets assembled (app and tests). */
object Languages {

    /**
     * Hebrew attaches prepositions, the article and conjunctions to the next word
     * (ו+ה+בית = "והבית"). A known word behind such a prefix is a valid word.
     */
    private val HEBREW_PREFIXES = listOf(
        "ו", "ה", "ב", "כ", "ל", "מ", "ש",
        "וה", "וב", "וכ", "ול", "ומ", "וש", "שה", "שב", "שכ", "של", "שמ", "כש", "מה",
        "וכש", "ושה", "כשה", "ומה", "ושב", "ושל",
    )

    fun wordPrefixes(lang: String): List<String> = when (lang) {
        "he" -> HEBREW_PREFIXES
        else -> emptyList()
    }

    /** Hebrew letters with a separate final form; the regular form never ends a word. */
    private const val HEBREW_NON_FINAL = "כמנפצ"

    fun isPlausibleSpelling(lang: String, word: String): Boolean = when (lang) {
        "he" -> word.isEmpty() || word.last() !in HEBREW_NON_FINAL
        else -> true
    }

    /** Russian indefinite particles: "кто-то", "где-либо", "что-нибудь", "кое-что" (#177). */
    private val RUSSIAN_PARTICLES = HyphenParticles(suffixes = listOf("то", "либо", "нибудь"), prefixes = listOf("кое"))

    /** Hyphen particles of [lang]; null for a language whose hyphens are not put back (Hebrew: no maqaf for now). */
    fun hyphenParticles(lang: String): HyphenParticles? = when (lang) {
        "ru" -> RUSSIAN_PARTICLES
        "he" -> null
        else -> HyphenParticles.NONE
    }

    fun buildCorrector(
        lang: String,
        lexicon: Lexicon,
        letterRows: List<List<String>>,
        config: Corrector.Config = Corrector.Config(),
        charModel: CharModel = CharModel.train(lexicon.words()),
        bigrams: BigramModel? = null,
        abbreviations: Abbreviations = Abbreviations.EMPTY,
    ): Corrector = Corrector(
        lexicon = lexicon,
        geometry = KeyGeometry(letterRows),
        config = config,
        charModel = charModel,
        wordPrefixes = wordPrefixes(lang),
        isPlausibleSpelling = { isPlausibleSpelling(lang, it) },
        bigrams = bigrams,
        abbreviations = abbreviations,
        hyphenParticles = hyphenParticles(lang),
    )
}
