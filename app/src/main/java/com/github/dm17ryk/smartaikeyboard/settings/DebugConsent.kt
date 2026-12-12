package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.RelayLogs
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Debug mode asks before it starts recording and before it deletes (#231). Plain words: a tester
// should know what is recorded, what never is, where it goes, who sees it and how to stop it. Since
// #336 turning it on is also the consent to send the full log through the crash relay.

/** A consent text followed by who sees the logs and for how long (#336), the same words everywhere. */
internal fun Activity.withLogAccess(text: Int): String = getString(text) + "\n\n" + getString(R.string.logs_access)

/** Asks before Debug mode starts recording; [onYes] only when the user agrees. Cancel leaves it off. */
internal fun Activity.confirmDebugOn(onYes: () -> Unit) {
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.debug_consent_title)
        .setMessage(withLogAccess(R.string.debug_consent_text))
        .setPositiveButton(R.string.logs_turn_on) { _, _ -> onYes() }
        .setNegativeButton(R.string.logs_cancel, null)
        .show()
}

/**
 * What turning Debug mode off says, as string ids in order, by the typing logs switches now (#336):
 * with the stats off all recording stops; with them on only the full log stops, and the stats (with
 * the corrected words, when on) go on. Either way only the full log's waiting files are deleted.
 */
internal fun debugOffText(statsOn: Boolean, wordsOn: Boolean): List<Int> = listOf(
    when {
        !statsOn -> R.string.debug_off_stops
        wordsOn -> R.string.debug_off_stats_words_go_on
        else -> R.string.debug_off_stats_go_on
    },
    R.string.debug_off_after,
)

/** Asks before Debug mode stops and deletes its waiting logs; [onYes] only when the user agrees. */
internal fun Activity.confirmDebugOff(onYes: () -> Unit) {
    val text = debugOffText(RelayLogs.statsOn(this), RelayLogs.wordsOn(this)).joinToString(" ") { getString(it) }
    MaterialAlertDialogBuilder(this)
        .setTitle(R.string.debug_off_title)
        .setMessage(text)
        .setPositiveButton(R.string.debug_off_yes) { _, _ -> onYes() }
        .setNegativeButton(R.string.logs_cancel, null)
        .show()
}
