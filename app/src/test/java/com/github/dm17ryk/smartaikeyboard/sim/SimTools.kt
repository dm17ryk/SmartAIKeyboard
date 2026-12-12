package com.github.dm17ryk.smartaikeyboard.sim

import com.github.dm17ryk.smartaikeyboard.engine.TestData
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The PC tools of the typing simulator (#250). Both are skipped in the normal test run; Gradle
 * tasks run them with their settings as system properties:
 *
 * - `./gradlew :app:fitTypist -PsimLogs=<folder of Debug-mode *.jsonl>` fits the typist to the logs and
 *   writes src/test/resources/sim/typist_fitted.json (statistics only; `-PsimFitOut=<file>` writes
 *   elsewhere). The logs are only read, never copied.
 * - `./gradlew :app:simulate -PsimLangs=uk,de -PsimProfile=compare -PsimSeed=98 -PsimSentences=300`
 *   types each language's sentences and reports to stdout and build/reports/sim/simulation.{md,json}.
 *   Languages default to all ([SimLanguage.all]); typists to "compare" ([SimTypists.parse]).
 */
class SimTools {

    @Test
    fun fitTypist() {
        val logs = System.getProperty("simLogs")
        assumeTrue("run with ./gradlew :app:fitTypist -PsimLogs=<dir>", !logs.isNullOrBlank())
        val out = System.getProperty("simFitOut")?.takeIf { it.isNotBlank() }?.let(::File)
            ?: File(TestData.resourceDir, TypistModel.RESOURCE)
        val previous = out.takeIf { it.isFile }?.let { runCatching { TypistModel.read(it) }.getOrNull() }
        val model = TypistFitter(phoneLayouts()).fit(TypistFitter.readLogs(File(logs!!)))
        val json = Json.write(model.toJson())
        val problems = FitPrivacy.problems(Json.parse(json))
        assertTrue("the fit must hold statistics only: $problems", problems.isEmpty())
        out.parentFile?.mkdirs()
        out.writeText(json, Charsets.UTF_8)
        val report = FitReport.text(model, previous)
        print(report)
        println("Fit written to $out")
        SimReport.write("fit", "```\n$report```\n", json)
    }

    @Test
    fun simulate() {
        assumeTrue("run with ./gradlew :app:simulate", System.getProperty("simRun") == "true")
        val langs = prop("simLangs")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() } ?: SimLanguage.all()
        val profile = prop("simProfile") ?: "compare"
        val seed = prop("simSeed")?.toInt() ?: DEFAULT_SEED
        val sentences = prop("simSentences")?.toInt() ?: DEFAULT_SENTENCES
        val results = langs.flatMap { code ->
            val lang = SimLanguage.load(code)
            SimTypists.parse(profile, lang).map { SimRun.run(lang, seed, sentences, it) }
        }
        val fit = SimTypists.model.source
        val notes = listOf(
            "typists: $profile; seed $seed; up to $sentences sentences per language",
            "fitted typist: ${(fit["touchPoints"] as? Number)?.toInt()} touch points, logs ${fit["from"]} .. ${fit["to"]}",
            "test-only languages (report only): ${langs.filter { !SimLanguage.load(it).shipped }}",
        )
        val md = SimReport.markdown("Typing simulator", results, notes)
        print(md)
        SimReport.write(
            "simulation", md,
            SimReport.json(results, linkedMapOf("langs" to langs, "typists" to profile, "seed" to seed, "sentences" to sentences)),
        )
    }

    private fun prop(name: String) = System.getProperty(name)?.takeIf { it.isNotBlank() }

    companion object {
        const val DEFAULT_SEED = 98
        const val DEFAULT_SENTENCES = 300

        /** The phone layouts the Debug-mode logs were typed on, by language. */
        internal fun phoneLayouts(): Map<String, SimKeyboard> =
            TestData.shippedLanguages.associateWith { SimKeyboard(TestData.letterRows(it), TestData.shiftKey(it)) }
    }
}
