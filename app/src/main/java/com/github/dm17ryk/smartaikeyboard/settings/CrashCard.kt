package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.feedback.CrashKind
import com.github.dm17ryk.smartaikeyboard.feedback.CrashPrefs
import com.github.dm17ryk.smartaikeyboard.feedback.CrashReport
import com.github.dm17ryk.smartaikeyboard.feedback.SavedCrash
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * The card offering to report the newest kept crash (#171); hidden when there is none or crash
 * offers are off. Nothing is sent from the phone: Report opens GitHub's form already filled in,
 * and the user posts it from their own account. Only Dismiss deletes the crash: after Report the
 * card stays, because the page may not have opened or the user may not post it.
 */
internal fun crashCard(host: SettingsHost): View {
    val ctx = host.activity
    val box = ctx.column().apply { visibility = View.GONE }
    fun render(pending: List<SavedCrash>) {
        box.removeAllViews()
        box.visibility = if (pending.isEmpty()) View.GONE else View.VISIBLE
        val crash = pending.firstOrNull() ?: return
        box.addView(ctx.crashCardBody(crash, pending.size) { box.refreshCrashCard() }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            topMargin = ctx.dp(8)
            bottomMargin = ctx.dp(8)
        })
    }
    // Engine crashes and freezes are only known from the system's records: they and the kept files
    // are read off the main thread, then the card is drawn. At most one look per card waits in the
    // queue: more requests before it starts are folded into it, so nothing piles up holding the activity.
    val queued = AtomicBoolean(false)
    box.tag = Runnable {
        if (!queued.compareAndSet(false, true)) return@Runnable
        crashWork.execute {
            queued.set(false) // a request from now on needs a new look
            if (ctx.isDestroyed) return@execute
            CrashCatcher.collectExits(ctx)
            val pending = if (CrashPrefs(ctx).offer) CrashCatcher.store(ctx).pending() else emptyList()
            ctx.runOnUiThread { if (!ctx.isDestroyed) render(pending) }
        }
    }
    box.refreshCrashCard()
    return box
}

/**
 * Looks again for crashes and redraws a [crashCard]: after a report or the setting changed, and
 * each time Settings comes back to the screen (a crash may have happened meanwhile).
 */
internal fun View.refreshCrashCard() = (tag as? Runnable)?.run()

private fun Activity.crashCardBody(crash: SavedCrash, count: Int, changed: () -> Unit): View = column {
    val info = crash.info
    val store = CrashCatcher.store(context)
    background = outline()
    setPadding(dp(16), dp(12), dp(16), dp(12))
    addView(TextView(context).apply {
        text = "${getString(R.string.app_name)} stopped unexpectedly"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
    })
    val time = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(info.time))
    val more = if (count > 1) " (newest of $count)" else ""
    addView(note("${info.kind.label}: ${info.title}, $time$more"))
    addView(note(
        "The report holds the build, the phone model and the lines of code where it failed, never anything you typed."
    ))
    if (info.dump.isNotEmpty()) addView(note(if (info.kind == CrashKind.JAVA) DUMP_NOTE else EXIT_DUMP_NOTE))
    // Opening the page already hands the report to GitHub (it is in the link); posting makes it public.
    addView(note(
        "Report opens GitHub in your browser with this report filled in, without the dump. GitHub receives it when " +
            "the page opens; it becomes public only if you post it. Copy shares it, with the dump, without opening " +
            "GitHub. The report stays here until you dismiss it."
    ))
    // Opening the page does not delete the crash: the user may cancel, the page may not load, or
    // the user may want Copy for frames a shortened link left out. The report goes on the clipboard
    // too, without the dump (the form is public), in case the form still comes up empty (#241).
    addView(button("Report on GitHub") {
        copyText("Crash report", CrashReport.text(info, withDump = false), note = REPORT_COPIED)
        openForm(CrashReport.issueUrl(info))
    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    addView(row(
        button("Copy") { copyText("Crash report", CrashReport.text(info)) },
        // By id: the debug sync may have renamed the file since the card was drawn.
        button("Dismiss") { store.delete(crash.id); changed() },
    ))
}

/** The crash report setting, with what a report holds. [changed] runs after the switch moves. */
internal fun crashSettings(host: SettingsHost, changed: () -> Unit = {}): View {
    val ctx = host.activity
    val prefs = CrashPrefs(ctx)
    return ctx.column {
        addView(ctx.section("Crash reports"))
        addView(ctx.note(
            "When ${ctx.getString(R.string.app_name)} stops unexpectedly, Settings offers to report it on GitHub " +
                "the next time it opens. A report holds the build, the phone model and the lines of code that failed, " +
                "never what you typed. It also keeps a small dump on the phone: memory, temperature, how long the app " +
                "ran, the keyboard language, the last tool used, and whether Debug mode and incognito were on. In Debug " +
                "mode it adds the last debug events and the app's own log lines. The dump is never put in the GitHub " +
                "link; Copy shows it. Nothing is sent by itself: GitHub receives a report only when you tap Report. " +
                "The one exception is Debug mode, for testers: while it is on and a token is saved, kept reports are " +
                "also sent with the debug logs to the developer's private repository, even with this switch off."
        ))
        addView(ctx.switch("Offer to report crashes", prefs.offer) { on ->
            // When the switch moved, not when the job below runs: an earlier look may still be
            // running, and an exit in between belongs to the new choice.
            val changedAt = System.currentTimeMillis()
            // Exits from while offers were off are never offered later; Debug mode still keeps
            // them. Saved before the choice, so a look that sees the new choice sees this too.
            CrashCatcher.stopOffersUntil(ctx, changedAt)
            prefs.offer = on
            val debug = DebugPrefs(ctx).enabled
            crashWork.execute {
                // Off: forget the kept crashes, except those a tester's debug log still has to take.
                // Only those up to the moment the switch moved: if offers were turned on again
                // before this job ran, a crash saved since then belongs to the new choice.
                if (!on) CrashCatcher.store(ctx).deleteAll(keepUnsent = debug, upTo = changedAt)
                ctx.runOnUiThread { if (!ctx.isDestroyed) changed() }
            }
        })
    }
}

/** What the dump kept with a crash holds (#241), in plain words. */
private const val DUMP_NOTE =
    "A small dump is kept with it: memory, temperature, how long the app ran, the keyboard language, the last " +
        "tool used, and whether Debug mode and incognito were on. In Debug mode it also has the last debug events " +
        "and the app's own log lines. Copy shows it, so you can read it before you share it."

/** The dump of an engine crash or a freeze, read from Android's record at a later start. */
private const val EXIT_DUMP_NOTE =
    "A small dump is kept with it: how much memory the process used when it stopped, from Android's record. " +
        "Copy shows it."

/** Said when Report also copies the report. */
private const val REPORT_COPIED = "The report is also copied, in case the form opens empty."

/** Reads the system's exit records and the kept crashes, one job at a time, off the main thread. */
private val crashWork = Executors.newSingleThreadExecutor { r -> Thread(r, "crash-exits").apply { isDaemon = true } }
