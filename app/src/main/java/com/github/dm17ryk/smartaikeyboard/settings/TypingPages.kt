package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle

// Pages about how typing feels and behaves: vibration, typing helpers, autocorrect.

fun vibrationPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val style = host.style
    val root = ctx.column {
        addView(ctx.section("Vibration"))
        addView(ctx.slider("Vibration", KeyboardStyle.HAPTIC_RANGE, style.hapticPct, "%") { host.update(host.style.copy(hapticPct = it)) })
        addView(ctx.note("0% turns key vibration off. Bigger keys vibrate deeper, like a real switch."))
        addView(ctx.switch("Vibrate on key release too", style.releaseHaptic) { host.update(host.style.copy(releaseHaptic = it)) })
        addView(ctx.note("Press the keys below to feel it."))
    }
    return PageContent(root)
}

fun typingPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val style = host.style
    val root = ctx.column {
        addView(ctx.section("Typing"))
        addView(ctx.switch("Capitalize the start of sentences", style.autoCaps) { host.update(host.style.copy(autoCaps = it)) })
        addView(ctx.switch("Double space types a period", style.doubleSpacePeriod) { host.update(host.style.copy(doubleSpacePeriod = it)) })
        addView(ctx.switch("Hold space and slide to move the cursor", style.spaceCursor) { host.update(host.style.copy(spaceCursor = it)) })
        addView(ctx.switch("Enlarged letter while pressing", style.keyPreview) { host.update(host.style.copy(keyPreview = it)) })
    }
    return PageContent(root)
}

fun autocorrectPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val prefs = TypingPrefs(ctx)
    val strengths = AutocorrectStrength.entries
    val explain = ctx.note(prefs.autocorrect.description)
    val root = ctx.column {
        addView(ctx.section("Autocorrect"))
        addView(ctx.note("When you finish a word with space or punctuation, the keyboard may replace it with the word you most likely meant. Press Delete right after to get back what you typed."))
        addView(ctx.choiceRow(strengths.map { it.title }, prefs.autocorrect.ordinal) { i ->
            prefs.autocorrect = strengths[i]
            explain.text = strengths[i].description
        })
        addView(explain)

        addView(ctx.section("Suggestions"))
        addView(ctx.switch("Personal suggestions", prefs.personalSuggestions) { prefs.personalSuggestions = it })
        addView(ctx.note("Use what was learned from your typing: the words and phrases you use most and the typos you usually make. Off: only the dictionary and your saved words count."))
    }
    return PageContent(root)
}
