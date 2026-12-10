package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/** The home page: a kept crash to report, turn the keyboard on, try it, and the list of settings categories. */
fun homePage(host: SettingsHost, open: (SettingsPage) -> Unit): PageContent {
    val ctx = host.activity
    val card = crashCard(host)
    val root = ctx.column {
        addView(card, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.row(
            ctx.button("Enable keyboard") { ctx.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
            ctx.button("Switch keyboard") { ctx.getSystemService(InputMethodManager::class.java).showInputMethodPicker() },
        ))
        addView(EditText(ctx).apply { hint = "Try typing here" }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.section("Settings"))
        SettingsPage.entries.forEach { page ->
            addView(ctx.categoryRow(page) { open(page) }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = ctx.dp(8) })
        }
    }
    return PageContent(root, onStart = { card.refreshCrashCard() })
}

/** One category: glyph, title, one-line description and a chevron. */
private fun Context.categoryRow(page: SettingsPage, onClick: () -> Unit): View = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    setPadding(dp(12), dp(12), dp(12), dp(12))
    background = outline()
    foreground = TypedValue().let {
        context.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        context.getDrawable(it.resourceId)
    }
    addView(TextView(context).apply {
        text = page.glyph
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
    }, LinearLayout.LayoutParams(dp(44), WRAP_CONTENT).apply { marginEnd = dp(12) })
    addView(column {
        addView(TextView(context).apply {
            text = page.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        addView(TextView(context).apply {
            text = page.description
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            alpha = 0.7f
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
        })
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    addView(TextView(context).apply {
        text = "›"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 24f)
        alpha = 0.5f
    })
    contentDescription = "${page.title}. ${page.description}"
    setOnClickListener { onClick() }
}
