package com.github.dm17ryk.smartaikeyboard.settings

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.feedback.GithubLinks

/**
 * Help & feedback (#172): straight to the project on GitHub. Report a bug, request a feature, post
 * an idea or a question, read the wiki, and the crash reports (#171). Nothing is sent from the
 * phone and no token is needed: GitHub's own forms post from the user's own account. Only the
 * build, phone model and Android version are filled in, never typed text, settings or the clipboard.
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
        addView(ctx.navRow("🐞", "Report a bug", "Something works wrong: the bug form, with the build and phone filled in") {
            ctx.openForm(GithubLinks.bugReport(CrashCatcher.version(ctx), CrashCatcher.device()))
        }, navRowParams(ctx))
        addView(ctx.navRow("✨", "Request a feature", "Something the keyboard should be able to do") {
            ctx.openForm(GithubLinks.featureRequest())
        }, navRowParams(ctx))
        addView(ctx.navRow("💡", "Post an idea", "Start a discussion in Ideas") {
            ctx.openForm(GithubLinks.newDiscussion(GithubLinks.IDEAS))
        }, navRowParams(ctx))
        addView(ctx.navRow("❓", "Ask a question", "Start a discussion in Q&A") {
            ctx.openForm(GithubLinks.newDiscussion(GithubLinks.QUESTIONS))
        }, navRowParams(ctx))

        addView(ctx.section("Help"))
        addView(ctx.note("The wiki, opened right here."))
        GithubLinks.WIKI_PAGES.forEach { page ->
            addView(ctx.navRow("📖", page.title, page.about) { ctx.openInTab(GithubLinks.wikiPage(page.page)) }, navRowParams(ctx))
        }
        addView(ctx.navRow("📚", "All pages", "Every page of the wiki") { ctx.openInTab(GithubLinks.ALL_WIKI_PAGES) }, navRowParams(ctx))

        addView(crashSettings(host) { card.refreshCrashCard() })
        addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        addView(legalLinks(host))
    }
    return PageContent(root, onStart = { card.refreshCrashCard() })
}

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
