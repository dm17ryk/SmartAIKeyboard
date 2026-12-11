package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.Toast
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.feedback.GithubLinks
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Help & feedback (#172): straight to the project on GitHub. Report a bug, request a feature, post
 * an idea or a question, read the wiki, and the crash reports (#171). Nothing is sent from the
 * phone and no token is needed: GitHub's own forms post from the user's own account. Only the
 * build, phone model and Android version are filled in, never typed text, settings or the clipboard.
 * In Debug mode, Report a bug can also share the debug logs through the share sheet (#231).
 */
fun helpPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val card = crashCard(host)
    val root = ctx.column {
        addView(ctx.section("Feedback"))
        addView(ctx.note(
            "These open GitHub, where the project's issues and discussions are. You post from your own GitHub " +
                "account. A bug report comes with the build, phone model and Android version filled in, nothing else."
        ))
        feedbackRows(ctx).forEach { addView(it, navRowParams(ctx)) }
        // The first-run step again (#260): why crash reports help, and these links.
        addView(ctx.navRow("🌱", ctx.getString(R.string.help_us_title), ctx.getString(R.string.help_us_row_desc)) {
            host.open(SettingsPage.HELP_US)
        }, navRowParams(ctx))

        addView(ctx.section("Help"))
        addView(ctx.note("The wiki, opened right here."))
        GithubLinks.WIKI_PAGES.forEach { page ->
            addView(ctx.navRow("📖", page.title, page.about) { ctx.openInTab(GithubLinks.wikiPage(page.page)) }, navRowParams(ctx))
        }
        addView(ctx.navRow("📚", "All pages", "Every page of the wiki") { ctx.openInTab(GithubLinks.ALL_WIKI_PAGES) }, navRowParams(ctx))
        // The emoticon table (#288), from the same table the keyboard uses.
        val emoticons = SettingsPage.EMOTICONS
        addView(ctx.navRow(emoticons.glyph, ctx.getString(emoticons.titleRes), ctx.getString(R.string.emoticons_row_desc)) {
            host.open(emoticons)
        }, navRowParams(ctx))

        addView(crashSettings(host) { card.refreshCrashCard() })
        addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        addView(legalLinks(host))
    }
    return PageContent(root, onStart = { card.refreshCrashCard() })
}

/**
 * Report a bug, request a feature, post an idea, ask a question: each opens GitHub's own form or a
 * new discussion. Shared by this page and the first-run step (#260).
 */
internal fun feedbackRows(ctx: Activity): List<View> = listOf(
    ctx.navRow("🐞", ctx.getString(R.string.feedback_bug), ctx.getString(R.string.feedback_bug_desc)) { reportBug(ctx) },
    ctx.navRow("✨", ctx.getString(R.string.feedback_feature), ctx.getString(R.string.feedback_feature_desc)) {
        ctx.openForm(GithubLinks.featureRequest())
    },
    ctx.navRow("💡", ctx.getString(R.string.feedback_idea), ctx.getString(R.string.feedback_idea_desc)) {
        ctx.openForm(GithubLinks.newDiscussion(GithubLinks.IDEAS))
    },
    ctx.navRow("❓", ctx.getString(R.string.feedback_question), ctx.getString(R.string.feedback_question_desc)) {
        ctx.openForm(GithubLinks.newDiscussion(GithubLinks.QUESTIONS))
    },
)

/**
 * Report a bug: GitHub's bug form. In Debug mode it first offers to attach the logs (#231). A link
 * to the form cannot carry a file, so Attach logs opens the share sheet with the log zip and a short
 * report to fill in, sent by whichever app the user picks; the form stays one tap away.
 */
private fun reportBug(ctx: Activity) {
    val openForm = { ctx.openForm(GithubLinks.bugReport(CrashCatcher.version(ctx), CrashCatcher.device())) }
    if (!DebugPrefs(ctx).enabled) {
        openForm()
        return
    }
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Attach the debug logs?")
        .setMessage(REPORT_WITH_LOGS_TEXT)
        .setPositiveButton("Attach logs") { _, _ ->
            ctx.shareLogs("Typegrain problem report", ctx.logsText("Typegrain problem report") + "\n\nWhat went wrong:\n") { problem ->
                if (problem != null) Toast.makeText(ctx, problem, Toast.LENGTH_LONG).show()
            }
        }
        .setNeutralButton("Open the form") { _, _ -> openForm() }
        .setNegativeButton("Cancel", null)
        .show()
}

/** Why Attach logs uses the share sheet, and what goes with it. */
internal const val REPORT_WITH_LOGS_TEXT =
    "Debug mode is on, so the logs can go with your report. GitHub's form cannot take a file from a link, so " +
        "Attach logs opens the share sheet instead: pick an app (e-mail, a chat) and say what went wrong. The zip " +
        "holds the debug logs and the crash reports kept on the phone, and it goes only to the app you pick. " +
        "Open the form to post on GitHub without the logs."

/**
 * The open-source credits (#115), and the privacy policy and terms of use, opened in a Custom Tab
 * (Google Play wants the policy reachable in the app).
 */
internal fun legalLinks(host: SettingsHost) = host.activity.let { ctx ->
    ctx.column {
        addView(ctx.section("Legal"))
        val openSource = SettingsPage.OPEN_SOURCE
        addView(ctx.navRow(openSource.glyph, openSource.title, openSource.description) { host.open(openSource) }, navRowParams(ctx))
        addView(ctx.navRow("🔒", "Privacy policy", "What the app keeps, what it sends, and when") {
            ctx.openInTab(GithubLinks.PRIVACY_POLICY)
        }, navRowParams(ctx))
        addView(ctx.navRow("📜", "Terms of use", "The terms for using Typegrain") {
            ctx.openInTab(GithubLinks.TERMS_OF_USE)
        }, navRowParams(ctx))
    }
}
