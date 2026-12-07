package com.github.dm17ryk.smartaikeyboard.engine

import java.io.File
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Developer probe: prints what the engine does with the inputs listed in app/build/probe.txt.
 * One input per line: `lang word` for a single token, or `lang previous current` to test merging.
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
            if (parts.size == 3) {
                println("MERGE ${parts[1]} + ${parts[2]} -> ${c.tryMerge(parts[1], parts[2])}")
            } else {
                val r = c.correct(parts[1])
                println("WORD ${parts[1]} known=${r.typedIsKnown} auto=${r.autoCorrection} oovScore=%.2f".format(r.typedScore))
                r.suggestions.forEach { println("   %-20s %-10s score=%.2f cost=%.2f".format(it.text, it.kind, it.score, it.cost)) }
            }
        }
    }
}
