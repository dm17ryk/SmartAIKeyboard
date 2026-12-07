package com.github.dm17ryk.smartaikeyboard.engine

/**
 * Noisy-channel spelling corrector for one language.
 *
 * score(candidate) = log P(candidate) - alpha * typingCost(candidate -> typed)
 *
 * typingCost is a weighted edit distance where the weights come from the keyboard geometry:
 * hitting a neighbouring key is cheap, a key across the keyboard is expensive. Space errors are
 * handled separately: a missing space ([correct] splits a glued word) and an extra space or a
 * space hit instead of a nearby letter ([tryMerge] joins two tokens).
 */
class Corrector(
    private val lexicon: Lexicon,
    private val geometry: KeyGeometry,
    private val config: Config = Config(),
    /** Letter model for the "real word that is not in the dictionary" hypothesis; null disables it. */
    private val charModel: CharModel? = null,
    /** Attached prefixes that still form a valid word with a known remainder (Hebrew ו, ה, ב, ...). */
    private val wordPrefixes: List<String> = emptyList(),
    /** Language spelling rule; a string that breaks it can only be a typo. */
    private val isPlausibleSpelling: (String) -> Boolean = { true },
) {
    data class Config(
        val alpha: Double = 3.0,
        val maxResults: Int = 3,
        /** Minimum score lead of the best correction over the runner-up before auto-replacing. */
        val autoMargin: Double = 0.7,
        val splitCost: Double = 1.6,
        val mergeCost: Double = 1.2,
        val mergeMargin: Double = 1.0,
        val completionPenalty: Double = 1.5,
        val userWordLogProb: Double = -11.0,
        /** log P(the user meant a word that is not in the dictionary). */
        val oovLogPrior: Double = 4.0,
        /** How much more likely than the out-of-dictionary reading a correction must be. */
        val oovMargin: Double = 0.0,
        /** Cost of an intended letter that was never registered. */
        val missCost: Double = 1.8,
        /** Cost of an extra letter with no neighbouring key to explain it. */
        val extraCost: Double = 2.2,
    )

    enum class Kind { TYPED, CORRECTION, COMPLETION, SPLIT, MERGE }

    data class Suggestion(val text: String, val score: Double, val cost: Double, val kind: Kind)

    data class Result(
        val typed: String,
        /** Best first; the typed word itself is not included. */
        val suggestions: List<Suggestion>,
        /** What the space key should commit instead of [typed]; null = keep what was typed. */
        val autoCorrection: String?,
        val typedIsKnown: Boolean,
        /** Score of reading the input as a real word missing from the dictionary (debug info). */
        val typedScore: Double,
    )

    // Written on the main thread, read by the suggestion worker.
    private val userWords: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** Remember a word the user insisted on (for example by undoing an auto-correction). */
    fun addUserWord(word: String) {
        val w = word.lowercase()
        if (w.isNotBlank() && !lexicon.contains(w)) userWords.add(w)
    }

    fun isKnown(word: String): Boolean {
        val w = word.lowercase()
        if (w in userWords) return true
        if (!isPlausibleSpelling(w)) return false
        return lexicon.contains(w) || wordPrefixes.any { pre ->
            w.length - pre.length >= 2 && w.startsWith(pre) && lexicon.contains(w.substring(pre.length))
        }
    }

    /** Score of the hypothesis "the user typed exactly what they meant, a word we do not know". */
    private fun outOfDictionaryScore(word: String): Double = when {
        !isPlausibleSpelling(word) -> Double.NEGATIVE_INFINITY
        charModel == null -> UNKNOWN_WORD_SCORE
        else -> config.oovLogPrior + charModel.logProb(word)
    }

    private fun logProbOf(w: String): Double? =
        lexicon.logProb(w) ?: if (w in userWords) config.userWordLogProb else null

    fun correct(typed: String): Result {
        val lower = typed.lowercase()
        if (lower.isEmpty()) return Result(typed, emptyList(), null, false, 0.0)
        val known = isKnown(lower)

        val search = TrieSearch(lower)
        search.run()
        val best = HashMap<String, Suggestion>()
        fun offer(s: Suggestion) {
            if (s.text == lower) return
            val old = best[s.text]
            if (old == null || s.score > old.score) best[s.text] = s
        }
        search.corrections.forEach { (id, cost) ->
            offer(Suggestion(lexicon.word(id), lexicon.logProb(id) - config.alpha * cost, cost, Kind.CORRECTION))
        }
        search.completions.forEach { (id, cost) ->
            val w = lexicon.word(id)
            if (w.length > lower.length) {
                val score = lexicon.logProb(id) - config.alpha * cost - config.completionPenalty
                offer(Suggestion(w, score, cost, Kind.COMPLETION))
            }
        }
        userWords.forEach { w ->
            val cost = weightedCost(w, lower)
            if (cost <= search.maxCost) offer(Suggestion(w, config.userWordLogProb - config.alpha * cost, cost, Kind.CORRECTION))
        }
        if (!known) splits(lower).forEach(::offer)

        val ranked = best.values.sortedByDescending { it.score }
        val typedScore = outOfDictionaryScore(lower)
        val auto = if (known) null else pickAutoCorrection(lower, ranked, search.maxCost, typedScore)
        val shown = ranked.take(config.maxResults).map { it.copy(text = matchCase(typed, it.text)) }
        return Result(typed, shown, auto?.let { matchCase(typed, it) }, known, typedScore)
    }

    private fun pickAutoCorrection(typed: String, ranked: List<Suggestion>, maxCost: Double, typedScore: Double): String? {
        val pool = ranked.filter { it.kind == Kind.CORRECTION || it.kind == Kind.SPLIT }
        val top = pool.firstOrNull() ?: return null
        if (top.cost > maxCost) return null
        if (top.score < typedScore + config.oovMargin) return null
        if (typed.length <= 2 && top.cost > 1.2) return null
        val runnerUp = pool.getOrNull(1)
        if (runnerUp != null && top.score - runnerUp.score < config.autoMargin) return null
        return top.text
    }

    /**
     * Was the space between [previous] and [current] an accident? Returns the joined word
     * (with the case of [previous]) when joining is clearly more likely than two separate words.
     */
    fun tryMerge(previous: String, current: String): String? {
        val p = previous.lowercase()
        val c = current.lowercase()
        if (p.isEmpty() || c.isEmpty()) return null
        val separate = bestScore(p) + bestScore(c)

        var bestWord: String? = null
        var bestScore = Double.NEGATIVE_INFINITY
        fun consider(word: String, cost: Double) {
            val lp = logProbOf(word) ?: return
            val score = lp - config.alpha * cost
            if (score > bestScore) { bestScore = score; bestWord = word }
        }
        consider(p + c, config.mergeCost)
        // The thumb hit space instead of a letter right above it.
        for (x in lettersNearSpace) consider(p + x + c, spaceSubCost(x))

        val word = bestWord ?: return null
        return if (bestScore > separate + config.mergeMargin) matchCase(previous, word) else null
    }

    /** Score of the most plausible reading of a single token, for comparisons. */
    private fun bestScore(word: String): Double {
        logProbOf(word)?.let { return it }
        val search = TrieSearch(word).also { it.run() }
        val bestCorrection = search.corrections.maxOfOrNull { (id, cost) -> lexicon.logProb(id) - config.alpha * cost }
        return maxOf(bestCorrection ?: UNKNOWN_WORD_SCORE, outOfDictionaryScore(word))
    }

    /** Glued words: "приветкак" -> "привет как", or a letter typed instead of the space. */
    private fun splits(typed: String): List<Suggestion> {
        if (typed.length < 3) return emptyList()
        val out = ArrayList<Suggestion>()
        for (i in 1 until typed.length) {
            val left = typed.substring(0, i)
            val lpLeft = logProbOf(left) ?: continue
            logProbOf(typed.substring(i))?.let { lpRight ->
                out += split(left, typed.substring(i), lpLeft + lpRight, config.splitCost)
            }
            if (i < typed.length - 1) {
                val cost = spaceSubCost(typed[i])
                if (cost < MAX_SUB_COST) {
                    val right = typed.substring(i + 1)
                    logProbOf(right)?.let { lpRight -> out += split(left, right, lpLeft + lpRight, cost) }
                }
            }
        }
        return out
    }

    private fun split(left: String, right: String, logProb: Double, cost: Double) =
        Suggestion("$left $right", logProb - config.alpha * cost, cost, Kind.SPLIT)

    // ---------------------------------------------------------------- costs

    private val lettersNearSpace: List<Char> =
        ALL_LETTERS.filter { geometry.contains(it) && (geometry.spaceDistance(it) ?: 99.0) <= NEAR_SPACE }

    private fun spaceSubCost(ch: Char): Double {
        val d = geometry.spaceDistance(ch) ?: return MAX_SUB_COST
        return minOf(0.5 + 0.5 * d * d, MAX_SUB_COST)
    }

    /** Cost of typing [typedCh] when [intended] was meant. */
    private fun subCost(intended: Char, typedCh: Char): Double {
        if (intended == typedCh) return 0.0
        if (EQUIVALENT[intended] == typedCh || EQUIVALENT[typedCh] == intended) return 0.2
        val d = geometry.distance(intended, typedCh) ?: return MAX_SUB_COST
        return minOf(0.5 + 0.5 * d * d, MAX_SUB_COST)
    }

    /** Cost of an intended letter that never got typed. */
    private fun missCost(intended: Char, previousIntended: Char?): Double =
        if (intended == previousIntended) 1.0 else config.missCost

    private fun extraCosts(t: String): DoubleArray = DoubleArray(t.length + 1) { j ->
        if (j == 0) return@DoubleArray 0.0
        val ch = t[j - 1]
        val before = t.getOrNull(j - 2)
        val after = t.getOrNull(j)
        when {
            ch == before -> 1.0 // key registered twice
            listOfNotNull(before, after).any { (geometry.distance(ch, it) ?: 99.0) <= 1.2 } -> 1.4 // finger touched two keys
            else -> config.extraCost
        }
    }

    private fun maxCostFor(length: Int): Double = when {
        length <= 2 -> 1.3
        length == 3 -> 2.0
        length == 4 -> 2.6
        else -> minOf(2.0 + 0.35 * length, 4.6)
    }

    /** Weighted edit cost of a single [word] against [typed] (used for the small user dictionary). */
    private fun weightedCost(word: String, typed: String): Double {
        val extra = extraCosts(typed)
        var prev2: DoubleArray? = null
        var prev = DoubleArray(typed.length + 1)
        for (j in 1..typed.length) prev[j] = prev[j - 1] + extra[j]
        for (i in word.indices) {
            val row = DoubleArray(typed.length + 1)
            fillRow(row, prev, prev2, word[i], word.getOrNull(i - 1), typed, extra)
            prev2 = prev; prev = row
        }
        return prev[typed.length]
    }

    private fun fillRow(
        row: DoubleArray, prev: DoubleArray, prev2: DoubleArray?,
        c: Char, parent: Char?, t: String, extra: DoubleArray,
    ) {
        val miss = missCost(c, parent)
        row[0] = prev[0] + miss
        for (j in 1..t.length) {
            var v = prev[j - 1] + subCost(c, t[j - 1])
            v = minOf(v, prev[j] + miss)
            v = minOf(v, row[j - 1] + extra[j])
            if (prev2 != null && parent != null && j >= 2 && c != parent && c == t[j - 2] && parent == t[j - 1]) {
                v = minOf(v, prev2[j - 2] + TRANSPOSE_COST)
            }
            row[j] = v
        }
    }

    // ---------------------------------------------------------------- trie search

    private inner class TrieSearch(private val t: String) {
        val maxCost = maxCostFor(t.length)
        private val completionMaxCost = if (t.length >= 3) 1.2 else 0.0
        private val extra = extraCosts(t)
        private val rows = ArrayList<DoubleArray>()
        val corrections = HashMap<Int, Double>()
        val completions = HashMap<Int, Double>()

        private fun row(depth: Int): DoubleArray {
            while (rows.size <= depth) rows.add(DoubleArray(t.length + 1))
            return rows[depth]
        }

        fun run() {
            val root = row(0)
            for (j in 0..t.length) root[j] = if (j == 0) 0.0 else root[j - 1] + extra[j]
            var child = lexicon.firstChild[Lexicon.ROOT]
            while (child >= 0) {
                visit(child, 1, null)
                child = lexicon.nextSibling[child]
            }
        }

        private fun visit(node: Int, depth: Int, parent: Char?) {
            if (depth > t.length + MAX_EXTRA_DEPTH) return
            val c = lexicon.nodeChar[node]
            val cur = row(depth)
            fillRow(cur, row(depth - 1), if (depth >= 2) row(depth - 2) else null, c, parent, t, extra)
            val cost = cur[t.length]
            val wordId = lexicon.wordAt[node]
            if (wordId >= 0 && cost <= maxCost) keepMin(corrections, wordId, cost)
            if (depth == t.length && cost <= completionMaxCost) {
                lexicon.topWords(node).forEach { keepMin(completions, it, cost) }
            }
            // Keep descending while a transposition from this row could still fit the budget.
            if (cur.min() > maxCost && row(depth - 1).min() + TRANSPOSE_COST > maxCost) return
            var child = lexicon.firstChild[node]
            while (child >= 0) {
                visit(child, depth + 1, c)
                child = lexicon.nextSibling[child]
            }
        }

        private fun keepMin(map: HashMap<Int, Double>, id: Int, cost: Double) {
            val old = map[id]
            if (old == null || cost < old) map[id] = cost
        }
    }

    companion object {
        private const val MAX_SUB_COST = 4.0
        private const val TRANSPOSE_COST = 1.4
        private const val MAX_EXTRA_DEPTH = 4
        private const val UNKNOWN_WORD_SCORE = -25.0
        /** Bottom-row letters sit about 1.45 key widths above the space bar. */
        private const val NEAR_SPACE = 2.0

        private val ALL_LETTERS: List<Char> =
            ('a'..'z') + ('а'..'я') + 'ё' + ('א'..'ת')

        /** Pairs that are practically the same key: ё/е, Hebrew final and regular letter forms. */
        private val EQUIVALENT: Map<Char, Char> = mapOf(
            'ё' to 'е',
            'ך' to 'כ', 'ם' to 'מ', 'ן' to 'נ', 'ף' to 'פ', 'ץ' to 'צ',
        )

        /** Give [candidate] the capitalisation pattern of what the user typed. */
        fun matchCase(typed: String, candidate: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> candidate.uppercase()
            typed.firstOrNull()?.isUpperCase() == true -> candidate.replaceFirstChar { it.uppercaseChar() }
            else -> candidate
        }
    }
}
