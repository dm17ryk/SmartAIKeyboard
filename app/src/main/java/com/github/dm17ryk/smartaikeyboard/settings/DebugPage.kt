package com.github.dm17ryk.smartaikeyboard.settings

import android.content.pm.ApplicationInfo
import android.text.InputType
import android.util.TypedValue
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.pm.PackageInfoCompat
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.debug.DebugSync
import com.github.dm17ryk.smartaikeyboard.debug.TokenStore
import com.github.dm17ryk.smartaikeyboard.feedback.CrashCatcher
import com.github.dm17ryk.smartaikeyboard.ui.KeyHaptics
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import java.util.concurrent.Executors

/**
 * Debug mode: typing logs go to the private debug repository, and new development builds are
 * installed from it. Both need a GitHub token limited to that repository.
 */
fun debugPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val prefs = DebugPrefs(ctx)
    // The field is never filled with the saved token: its hint shows only the last characters.
    fun tokenHint(saved: String) = if (saved.isEmpty()) "GitHub token" else "Saved ${TokenStore.masked(saved)}; type a new one to replace it"
    val token = EditText(ctx).apply {
        hint = tokenHint("")
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
    }
    // Keystore calls can take a noticeable time, so they run off the main thread, one at a time.
    tokenWork.execute {
        val saved = prefs.token
        // Saved but unreadable (damaged, or a passing Keystore error): say so instead of looking empty.
        val hint = if (saved.isEmpty() && prefs.hasToken) "The saved token cannot be read; type it again" else tokenHint(saved)
        ctx.runOnUiThread { token.hint = hint }
    }
    val status = TextView(ctx).apply {
        text = prefs.status
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        setPadding(0, ctx.dp(6), 0, 0)
    }
    fun show(msg: String) = ctx.runOnUiThread { status.text = msg }
    val root = ctx.column {
        addView(ctx.section("Debug"))
        addView(ctx.note(
            "While debug mode is on, the keyboard records the keys you press, what it corrected and why, " +
                "and the text of the field when you close the keyboard, and sends it to the developer's private " +
                "repository, with the crash reports kept on the phone. Never in password fields. Updates come from the same place."
        ))
        addView(ctx.switch("Debug mode", prefs.enabled) { DebugLog.setEnabled(ctx, it) })
        addView(token, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.row(
            ctx.button("Save token") {
                val typed = token.text.toString().trim()
                if (typed.isEmpty()) {
                    show("Type a token first")
                } else {
                    token.text.clear()
                    tokenWork.execute {
                        val saved = prefs.saveToken(typed)
                        ctx.runOnUiThread {
                            if (saved) token.hint = tokenHint(typed) else token.setText(typed)
                            status.text = if (saved) "Token saved" else "Could not save the token on this phone"
                        }
                    }
                }
            },
            ctx.button("Delete token") {
                token.text.clear()
                tokenWork.execute {
                    val deleted = prefs.saveToken("")
                    ctx.runOnUiThread {
                        if (deleted) token.hint = tokenHint("")
                        status.text = if (deleted) "Token deleted" else "Could not delete the token"
                    }
                }
            },
        ))
        addView(ctx.row(
            ctx.button("Send logs") { show("Sending…"); DebugSync.uploadNow(ctx) { show(it) } },
            ctx.button("Check for update") { show("Checking…"); DebugSync.checkUpdateNow(ctx) { show(it) } },
        ))
        addView(status)

        // Debug builds only (#171): try the crash report end to end.
        if (ctx.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            addView(ctx.section("Crash test"))
            addView(ctx.note("Closes the app with an error. The next time Settings opens, it offers to report it."))
            addView(ctx.button("Test crash") { CrashCatcher.testCrash() })
        }

        addView(ctx.section("Vibration test"))
        addView(ctx.note("Each button plays one way to vibrate at full strength. Tell the developer by number which ones you feel and which feels like a good key press."))
        val haptics = KeyHaptics(ctx)
        addView(ctx.note(haptics.describe()))
        KeyHaptics.Sample.entries.chunked(2).forEach { samples ->
            addView(ctx.row(*samples.map { sample ->
                // The status line is on screen whenever a button can be tapped, so it plays the effect.
                ctx.button(sample.label) {
                    show(haptics.test(status, sample)?.let { "${sample.label}: $it" } ?: "Played: ${sample.label}")
                }
            }.toTypedArray()))
        }
    }
    return PageContent(root)
}

/** Reads and saves of the debug token (Keystore work), in order and off the main thread. */
private val tokenWork = Executors.newSingleThreadExecutor { r -> Thread(r, "debug-token").apply { isDaemon = true } }

/**
 * The code license, the credits the shipped data requires (CC BY, CC BY-SA), and ML Kit's terms with the
 * translation disclaimer Google requires in the app (#149); the full list is in NOTICE.
 */
private const val LICENSES_TEXT =
    "Typegrain is open source under the Apache License 2.0. The name and logo are not covered by it.\n\n" +
        "Word lists: FrequencyWords by Hermit Dave, from OpenSubtitles 2018, CC BY-SA 4.0. Filtered and cleaned for the keyboard; the changed lists are shared under the same license.\n\n" +
        "Word pairs: counted from Tatoeba (tatoeba.org) sentences, CC BY 2.0 FR.\n\n" +
        "Emoji data: Unicode, Inc., Unicode License v3.\n\n" +
        "ASCII-art fonts: the FIGlet fonts Standard, Small, Big, Slant, Block and Shadow by Glenn Chappell and Ian Chai, " +
        "with additions by John Cowan, Bruce Jakeway, Paul Burton and Patrick Gillespie, from FIGlet 2.2.5 (figlet.org). " +
        "Copyright (C) 1991, 1993, 1994 Glenn Chappell and Ian Chai; (C) 1996-2001 John Cowan; (C) 2002 Christiaan Keet; " +
        "(C) 2011 Claudio Matsuoka. New BSD License (BSD-3-Clause); the full text is in the source's NOTICE.\n\n" +
        "On-device model runtime: llama.cpp and ggml, MIT License. AndroidX and Material Components: Apache License 2.0.\n\n" +
        "Translation and language detection: Google ML Kit, under the ML Kit Terms of Service (developers.google.com/ml-kit/terms). " +
        "THIS SERVICE MAY CONTAIN TRANSLATIONS POWERED BY GOOGLE. GOOGLE DISCLAIMS ALL WARRANTIES RELATED TO THE TRANSLATIONS, " +
        "EXPRESS OR IMPLIED, INCLUDING ANY WARRANTIES OF ACCURACY, RELIABILITY, AND ANY IMPLIED WARRANTIES OF MERCHANTABILITY, " +
        "FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT.\n\n" +
        "Source code and the full notices: github.com/dm17ryk/SmartAIKeyboard"

fun aboutPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
    val build = PackageInfoCompat.getLongVersionCode(info)
    val root = ctx.column {
        addView(ctx.section(ctx.getString(R.string.app_name)))
        addView(TextView(ctx).apply {
            text = "Version ${info.versionName}\nBuild $build"
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            setTextIsSelectable(true)
        })
        addView(ctx.note("A keyboard that corrects and learns on the phone. English, Russian and Hebrew come first; more languages are on the way."))

        addView(ctx.section("Licenses"))
        addView(ctx.note(LICENSES_TEXT))
        addView(ctx.note(LegendFont.noticeText()))

        addView(legalLinks(host))
    }
    return PageContent(root)
}
