package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.llm.OwnPrompt
import java.util.Locale

/**
 * The recent own instructions of the Fix & style panel (#328), offered as chips for one tap: the newest
 * first, each once (the same words in other capitals or spacing count as one), at most [MAX]. Saved one
 * per line: an instruction is one line ([OwnPrompt.clean]). Whether one may be kept at all (never in
 * incognito or a no-learning field) is the panel's call, through Incognito.rememberAllowed.
 */
object RecentInstructions {
    const val MAX = 8

    /** [instruction] goes first; a blank one changes nothing. */
    fun remember(recent: List<String>, instruction: String): List<String> {
        val clean = OwnPrompt.clean(instruction)
        if (clean.isEmpty()) return recent
        return (listOf(clean) + recent.filter { key(it) != key(clean) }).take(MAX)
    }

    fun forget(recent: List<String>, instruction: String): List<String> =
        recent.filter { key(it) != key(instruction) }

    /** Whether [a] and [b] are the same instruction for the list (spaces and letter case aside). */
    fun same(a: String, b: String) = key(a) == key(b)

    fun format(recent: List<String>): String = recent.joinToString("\n")

    fun parse(saved: String?): List<String> =
        saved?.split('\n')?.map(OwnPrompt::clean)?.filter { it.isNotEmpty() }?.distinctBy(::key)?.take(MAX) ?: emptyList()

    private fun key(instruction: String) = OwnPrompt.clean(instruction).lowercase(Locale.ROOT)
}
