package com.github.dm17ryk.smartaikeyboard.engine

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Developer probe: prints what the engine does with the inputs listed in app/build/probe.txt.
 * One input per line: `lang word` for a single token, `lang previous current` to test merging,
 * or `lang ctx previous word` to correct a word after a previous word.
 * Skipped when the file does not exist. Output: the test's stdout in the test report.
 */
class ProbeTest {
    @Test
    fun probe() {
        val file = listOf(File("build/probe.txt"), File("app/build/probe.txt")).firstOrNull { it.isFile }
        assumeTrue(file != null)
        file!!.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }.forEach { line ->
            val parts = line.split(' ')
            val c = TestData.corrector(parts[0], Corrector.Config(maxResults = 8))
            if (parts.size >= 4 && parts[1] == "merge") {
                // lang merge <previous word or -> part1 part2 [part3]
                val ctx = parts[2].takeIf { it != "-" }
                println("MERGE ctx=$ctx ${parts.drop(3)} -> ${c.tryMerge(parts.drop(3), ctx)}")
            } else if (parts.size == 4 && parts[1] == "ctx") {
                val (prev, word) = parts[2] to parts[3]
                val r = c.correct(word, prev)
                val lexicon = TestData.lexicon(parts[0])
                val bigrams = TestData.bigrams(parts[0])
                val typedCtx = bigrams.contextId(prev)?.let { ctx -> lexicon.rank(word)?.let { bigrams.logProb(ctx, it) } }
                println("CTX $prev $word known=${r.typedIsKnown} auto=${r.autoCorrection} oov=%.2f typed in context=%s".format(r.typedScore, typedCtx?.let { "%.2f".format(it) }))
                r.suggestions.forEach { println("   %-20s %-10s score=%.2f cost=%.2f".format(it.text, it.kind, it.score, it.cost)) }
            } else if (parts.size == 3) {
                println("MERGE ${parts[1]} + ${parts[2]} -> ${c.tryMerge(parts[1], parts[2])}")
            } else {
                val r = c.correct(parts[1])
                println("WORD ${parts[1]} known=${r.typedIsKnown} auto=${r.autoCorrection} oovScore=%.2f".format(r.typedScore))
                r.suggestions.forEach { println("   %-20s %-10s score=%.2f cost=%.2f".format(it.text, it.kind, it.score, it.cost)) }
            }
        }
    }
}
