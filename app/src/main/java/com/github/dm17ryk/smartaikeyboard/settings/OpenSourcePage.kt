package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import android.content.res.AssetManager
import android.graphics.Paint
import android.util.Log
import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.feedback.GithubLinks
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import java.io.IOException

/**
 * Open source (#115): every data set and library in the app, with its author, license and link,
 * read from the NOTICE files in the app's assets (see [OpenSourceNotices]). Tapping a credit opens
 * its page in the browser. The key fonts come from [LegendFont], which holds their licenses.
 */
fun openSourcePage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val credits = loadCredits(ctx.assets)
    val root = ctx.column {
        addView(ctx.note(
            "Typegrain's own code is under the PolyForm Noncommercial License 1.0.0. It is built with the data " +
                "and libraries below, and each keeps its own license. Tap one to open its page."
        ))
        if (credits.isEmpty()) addView(ctx.note("The credits could not be read. The full notices are on GitHub."))
        listOf("Data" to credits.filter { it.isData }, "Libraries" to credits.filterNot { it.isData }).forEach { (title, list) ->
            if (list.isEmpty()) return@forEach
            addView(ctx.section(title))
            list.forEach { addView(ctx.creditCard(it), navRowParams(ctx)) }
        }
        addView(ctx.section("Key fonts"))
        addView(ctx.note(LegendFont.noticeText()))
        addView(ctx.section("Full notices"))
        addView(ctx.navRow("📄", "NOTICE", "Every credit and license text, in the source on GitHub") {
            ctx.openInTab(GithubLinks.NOTICE)
        }, navRowParams(ctx))
    }
    return PageContent(root)
}

/**
 * The credits of every NOTICE file in a top-level asset folder, folder by folder. A notice that
 * cannot be read or parsed is left out (and logged) rather than closing Settings; the unit tests
 * parse every shipped notice.
 */
internal fun loadCredits(assets: AssetManager): List<Credit> =
    (runCatching { assets.list("") }.getOrNull() ?: emptyArray()).sorted().flatMap { folder ->
        val names = runCatching { assets.list(folder) }.getOrNull()?.toSet() ?: emptySet()
        OpenSourceNotices.NOTICE_NAMES.filter { it in names }.flatMap { name ->
            try {
                assets.open("$folder/$name").bufferedReader(Charsets.UTF_8).use { OpenSourceNotices.parse(it.readText(), folder) }
            } catch (e: IOException) {
                Log.w(TAG, "Cannot read $folder/$name", e)
                emptyList()
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Cannot parse $folder/$name", e)
                emptyList()
            }
        }
    }

private const val TAG = "OpenSource"

/** A credit: its name, author, license, note and files, the link it opens, and its license text link. */
private fun Activity.creditCard(credit: Credit): View = column {
    setPadding(dp(12), dp(12), dp(12), dp(12))
    background = outline()
    foreground = TypedValue().let {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        context.getDrawable(it.resourceId)
    }
    addView(TextView(context).apply {
        text = credit.name
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
    })
    addView(detail("By ${credit.by}"))
    addView(detail("License: ${credit.license}"))
    if (credit.note.isNotEmpty()) addView(detail(credit.note))
    if (credit.files.isNotEmpty()) addView(detail("In the app: ${credit.files.joinToString(", ")}"))
    addView(detail(OpenSourceNotices.displayLink(credit.link) + " ›"))
    if (credit.licenseLink.isNotEmpty()) {
        addView(detail("License text ›").apply {
            paintFlags = paintFlags or Paint.UNDERLINE_TEXT_FLAG
            setPadding(0, dp(8), 0, dp(4))
            contentDescription = "License text of ${credit.name}"
            setOnClickListener { openLink(credit.licenseLink) }
        })
    }
    contentDescription = "${credit.name}, by ${credit.by}. License: ${credit.license}"
    setOnClickListener { openLink(credit.link) }
}

/** A line of a credit card, smaller than its name. */
private fun Activity.detail(text: String) = TextView(this).apply {
    this.text = text
    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
    alpha = 0.75f
    setPadding(0, dp(2), 0, 0)
}
