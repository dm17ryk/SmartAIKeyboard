package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Intent
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout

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
        SettingsPage.home.forEach { page ->
            // About carries the test guide's reminder: how many changes are still to test (#223).
            val description = if (page == SettingsPage.ABOUT) withToTest(ctx, page.description) else page.description
            addView(ctx.navRow(page.glyph, page.title, description) { open(page) }, navRowParams(ctx))
        }
    }
    return PageContent(root, onStart = { card.refreshCrashCard() })
}
