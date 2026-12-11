package com.github.dm17ryk.smartaikeyboard.about

/** How often one feature event was seen on this phone, and when last (ms). Never anything typed. */
data class Use(val count: Int, val last: Long)

/** A change note and the time it was merged (ms, from git; see CollectChangeNotes). */
data class DatedNote(val note: ChangeNote, val mergedAt: Long)

/**
 * What this phone knows of a note: when it arrived ([firstSeen], the install of the first build that
 * had it), each of its events' counts at that moment ([baseline]), and whether it was marked done by hand.
 */
data class NoteState(val firstSeen: Long, val baseline: Map<String, Int>, val done: Boolean)

/** One line of the test guide. [tries] counts its events after the note arrived. */
data class GuideEntry(
    val dated: DatedNote,
    val firstSeen: Long,
    val tries: Int,
    val lastTried: Long?,
    val done: Boolean,
) {
    val note: ChangeNote get() = dated.note

    /** Tried on the phone since it arrived, marked done by hand, or already tested when it was written. */
    val tried: Boolean get() = tries > 0 || done || note.testedOn != null
}

/**
 * The test guide's rules (#223), pure so they can be tested. A note is tried when one of its events
 * was seen after the note first arrived on this phone; notes without events are marked done by hand.
 * Untried notes come first, newest first.
 */
object TestGuide {
    /** An untried note this old (since it arrived) is shown as a reminder. */
    const val REMIND_AFTER_MS = 24L * 60 * 60 * 1000

    fun entry(dated: DatedNote, state: NoteState, uses: Map<String, Use>): GuideEntry {
        var tries = 0
        var last: Long? = null
        for (event in dated.note.events.distinct()) {
            val use = uses[event] ?: continue
            if (use.last <= state.firstSeen) continue // seen only before this change arrived
            tries += (use.count - (state.baseline[event] ?: 0)).coerceAtLeast(0)
            last = maxOf(last ?: use.last, use.last)
        }
        // Used after it arrived but before its counts were taken (the guide was not open yet): still tried.
        if (last != null && tries == 0) tries = 1
        return GuideEntry(dated, state.firstSeen, tries, last, state.done)
    }

    /** Untried first, then tried; newest merge first within each. */
    fun order(entries: List<GuideEntry>): List<GuideEntry> =
        entries.sortedWith(compareBy<GuideEntry> { it.tried }.thenByDescending { it.dated.mergedAt }.thenBy { it.note.id })

    /** Untried for a day or more since it arrived: shown as a reminder. */
    fun overdue(entry: GuideEntry, now: Long): Boolean = !entry.tried && now - entry.firstSeen >= REMIND_AFTER_MS

    /** How many notes are still to test. */
    fun toTest(entries: List<GuideEntry>): Int = entries.count { !it.tried }

    /** The counts of [events] now, to keep as a note's [NoteState.baseline] when it first arrives. */
    fun baseline(events: List<String>, uses: Map<String, Use>): Map<String, Int> =
        events.associateWith { uses[it]?.count ?: 0 }.filterValues { it > 0 }

    /** "3,1765000000000" (see [decodeUse]); kept in the preferences. */
    fun encodeUse(use: Use): String = "${use.count},${use.last}"

    fun decodeUse(saved: String?): Use? {
        val parts = saved?.split(',') ?: return null
        if (parts.size != 2) return null
        val count = parts[0].toIntOrNull() ?: return null
        val last = parts[1].toLongOrNull() ?: return null
        return Use(count, last)
    }

    /** "draw_me=3;picture_art=1" (see [decodeCounts]). */
    fun encodeCounts(counts: Map<String, Int>): String = counts.entries.joinToString(";") { "${it.key}=${it.value}" }

    fun decodeCounts(saved: String?): Map<String, Int> =
        saved.orEmpty().split(';').mapNotNull { item ->
            val eq = item.indexOf('=')
            if (eq <= 0) null else item.substring(eq + 1).toIntOrNull()?.let { item.substring(0, eq) to it }
        }.toMap()
}
