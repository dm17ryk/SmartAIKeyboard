package com.github.dm17ryk.smartaikeyboard.engine

import java.io.File
import kotlin.math.exp
import kotlin.random.Random
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Offline quality evaluation of the corrector.
 *
 * Benefit: frequent words are typed with one synthetic, geometry-based error and we check what
 * the space key would commit. Harm: rare but valid words that are not in the dictionary
 * (src/test/resources/eval/heldout_*.txt) must not be changed.
 *
 * The report is printed to stdout (see the test report); the asserts only guard against regressions.
 */
class CorrectorEvalTest {

    private enum class Op { NEIGHBOUR, OMIT, INSERT, TRANSPOSE, DOUBLE, EXTRA_SPACE, MISSING_SPACE }

    private class Tally {
        var fixed = 0; var wrong = 0; var missed = 0; var top3 = 0; var realWord = 0
        val total get() = fixed + wrong + missed
        fun pct(n: Int) = if (total == 0) "  -  " else "%5.1f".format(100.0 * n / total)
    }

    data class LangReport(val lang: String, val fixedPct: Double, val wrongPct: Double, val harmPct: Double)

    @Test
    fun evaluate() {
        val reports = listOf("en", "ru", "he").map { evaluate(it, Corrector.Config(), verbose = true) }
        for (r in reports) {
            assertTrue("${r.lang}: fixed ${r.fixedPct}", r.fixedPct >= MIN_FIXED_PCT)
            assertTrue("${r.lang}: harm ${r.harmPct}", r.harmPct <= MAX_HARM_PCT)
        }
    }

    /**
     * Parameter sweep, run only when app/build/sweep.txt exists. Each line: `oovLogPrior alpha missCost`.
     * Prints one fixed/wrong/harm row per language and setting.
     */
    @Test
    fun sweep() {
        val file = listOf(File("build/sweep.txt"), File("app/build/sweep.txt")).firstOrNull { it.isFile }
        org.junit.Assume.assumeTrue(file != null)
        val settings = file!!.readLines().map { it.trim() }.filter { it.isNotEmpty() }.map { line ->
            val (oov, alpha, miss) = line.split(' ').map(String::toDouble)
            Corrector.Config(oovLogPrior = oov, alpha = alpha, missCost = miss)
        }
        for (lang in listOf("en", "ru", "he")) for (cfg in settings) {
            val r = evaluate(lang, cfg, verbose = false, samples = SWEEP_SAMPLES)
            println("SWEEP %s oov=%5.1f alpha=%.1f miss=%.1f  fixed=%5.1f wrong=%5.1f harm=%5.1f".format(
                lang, cfg.oovLogPrior, cfg.alpha, cfg.missCost, r.fixedPct, r.wrongPct, r.harmPct))
        }
    }

    private fun evaluate(lang: String, config: Corrector.Config, verbose: Boolean, samples: Int = SAMPLES): LangReport {
        val lexicon = TestData.lexicon(lang)
        val geometry = TestData.geometry(lang)
        val corrector = TestData.corrector(lang, config)
        val rnd = Random(SEED)
        val letters = TestData.letterRows(lang).flatten().mapNotNull { it.singleOrNull() }.filter(Char::isLetter)
        val pool = (0 until minOf(POOL_SIZE, lexicon.size)).map(lexicon::word)
            .filter { w -> w.length >= 3 && w.all { it in letters } }
        val common = pool.take(2000)

        val byOp = Op.entries.associateWith { Tally() }
        val wrongExamples = ArrayList<String>()
        val timesUs = ArrayList<Long>()
        repeat(samples) {
            val intended = pool[rnd.nextInt(pool.size)]
            val op = pickOp(rnd)
            val tally = byOp.getValue(op)
            when (op) {
                Op.EXTRA_SPACE -> {
                    val cut = 1 + rnd.nextInt(intended.length - 1)
                    val merged = corrector.tryMerge(intended.substring(0, cut), intended.substring(cut))
                    when (merged) {
                        intended -> tally.fixed++
                        null -> tally.missed++
                        else -> { tally.wrong++; wrongExamples += "${intended.substring(0, cut)}|${intended.substring(cut)} -> $merged ($intended)" }
                    }
                }
                else -> {
                    val second = common[rnd.nextInt(common.size)]
                    val expected = if (op == Op.MISSING_SPACE) "$intended $second" else intended
                    val typed = if (op == Op.MISSING_SPACE) intended + second else typo(intended, op, geometry, letters, rnd)
                    if (typed == null || corrector.isKnown(typed)) { tally.realWord++; return@repeat }
                    val t0 = System.nanoTime()
                    val result = corrector.correct(typed)
                    timesUs += (System.nanoTime() - t0) / 1000
                    if (result.suggestions.take(3).any { it.text == expected } || result.autoCorrection == expected) tally.top3++
                    when (result.autoCorrection) {
                        expected -> tally.fixed++
                        null -> tally.missed++
                        else -> { tally.wrong++; if (wrongExamples.size < 400) wrongExamples += "$typed -> ${result.autoCorrection} ($expected)" }
                    }
                }
            }
        }

        val heldout = File(TestData.resourceDir, "eval/heldout_$lang.txt").readLines(Charsets.UTF_8)
            .filter { w -> w.isNotBlank() && !corrector.isKnown(w) }.take(samples)
        val harmed = heldout.mapNotNull { w -> corrector.correct(w).autoCorrection?.let { "$w -> $it" } }

        val all = Tally().apply {
            byOp.values.forEach { fixed += it.fixed; wrong += it.wrong; missed += it.missed; top3 += it.top3; realWord += it.realWord }
        }
        val harmPct = 100.0 * harmed.size / heldout.size
        val report = LangReport(lang, 100.0 * all.fixed / all.total, 100.0 * all.wrong / all.total, harmPct)
        if (!verbose) return report
        println("===== $lang  (dictionary ${lexicon.size} words, $samples typos, ${heldout.size} held-out rare words)")
        println("%-14s %6s %6s %6s %6s %6s".format("error", "n", "fixed", "wrong", "missed", "top3"))
        (byOp.entries.map { it.key.name to it.value } + ("ALL" to all)).forEach { (name, t) ->
            println("%-14s %6d %6s %6s %6s %6s".format(name, t.total, t.pct(t.fixed), t.pct(t.wrong), t.pct(t.missed), t.pct(t.top3)))
        }
        println("typos that produced another valid word (need context, skipped): ${all.realWord}")
        timesUs.sort()
        println("SPEED: correct() avg %.2f ms, p99 %.2f ms, max %.2f ms".format(
            timesUs.average() / 1000, timesUs[timesUs.size * 99 / 100] / 1000.0, timesUs.last() / 1000.0))
        println("HARM: %.1f%% of valid rare words were changed".format(harmPct))
        println("  wrong examples: " + wrongExamples.shuffled(Random(1)).take(15))
        println("  harm examples:  " + harmed.shuffled(Random(1)).take(15))
        return report
    }

    private fun pickOp(rnd: Random): Op {
        var x = rnd.nextInt(100)
        for ((op, weight) in OP_WEIGHTS) { if (x < weight) return op; x -= weight }
        return Op.NEIGHBOUR
    }

    /** One typing error of the given kind, or null when it cannot be applied to [word]. */
    private fun typo(word: String, op: Op, g: KeyGeometry, letters: List<Char>, rnd: Random): String? {
        val i = rnd.nextInt(word.length)
        val sb = StringBuilder(word)
        when (op) {
            Op.NEIGHBOUR -> sb.setCharAt(i, neighbour(word[i], g, letters, rnd) ?: return null)
            Op.OMIT -> sb.deleteCharAt(i)
            Op.INSERT -> sb.insert(i + 1, neighbour(word[i], g, letters, rnd) ?: return null)
            Op.TRANSPOSE -> {
                if (i == word.lastIndex || word[i] == word[i + 1]) return null
                sb.setCharAt(i, word[i + 1]); sb.setCharAt(i + 1, word[i])
            }
            Op.DOUBLE -> sb.insert(i, word[i])
            else -> return null
        }
        return sb.toString()
    }

    /** A key near [ch], more likely the closer it is. */
    private fun neighbour(ch: Char, g: KeyGeometry, letters: List<Char>, rnd: Random): Char? {
        val near = letters.mapNotNull { other ->
            val d = g.distance(ch, other) ?: return@mapNotNull null
            if (other == ch || d > 1.7) null else other to exp(-d * d / 0.8)
        }
        if (near.isEmpty()) return null
        var x = rnd.nextDouble() * near.sumOf { it.second }
        for ((c, w) in near) { if (x < w) return c; x -= w }
        return near.last().first
    }

    private companion object {
        const val SEED = 7
        const val SAMPLES = 3000
        const val SWEEP_SAMPLES = 700
        const val POOL_SIZE = 20000
        // Regression guards, a few points around the tuned baseline (alpha 3, oov prior 4).
        const val MIN_FIXED_PCT = 45.0
        const val MAX_HARM_PCT = 20.0
        val OP_WEIGHTS = listOf(
            Op.NEIGHBOUR to 45, Op.OMIT to 15, Op.INSERT to 12, Op.TRANSPOSE to 10,
            Op.DOUBLE to 6, Op.EXTRA_SPACE to 6, Op.MISSING_SPACE to 6,
        )
    }
}
