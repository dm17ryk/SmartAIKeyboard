package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// "Dictionary & learning": the learning switch, the saved words per language, forget everything.

fun dictionaryPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val prefs = TypingPrefs(ctx)
    val lists = ctx.column()
    fun render() {
        lists.removeAllViews()
        UserWords.languages(ctx.filesDir).forEach { lang -> lists.addView(ctx.wordList(lang) { render() }) }
    }
    render()
    val root = ctx.column {
        addView(ctx.section("Learning"))
        addView(ctx.switch("Learn from my typing", prefs.learnFromTyping) { prefs.learnFromTyping = it })
        addView(ctx.note(
            "The keyboard learns your words and phrases, the typos you make and where your finger lands on " +
                "the keys, so it corrects and suggests better over time. It stays on this phone and is never " +
                "learned in password or private fields."
        ))

        addView(ctx.section("Saved words"))
        addView(ctx.note("Words the keyboard learned from you. Remove one to stop it being suggested or kept."))
        addView(lists)

        addView(ctx.section("Start over"))
        addView(ctx.button("Forget everything learned") { confirmForget(ctx) { render() } })
        addView(ctx.note("Deletes your saved words and everything learned from your typing, in every language."))
    }
    return PageContent(root)
}

private val LANG_NAMES = mapOf("en" to "English", "ru" to "Russian", "he" to "Hebrew")

/** The saved words of one language, each with a remove button. */
private fun Context.wordList(lang: String, onChanged: () -> Unit): View {
    val words = UserWords.read(filesDir, lang)
    return column {
        addView(subheading("${LANG_NAMES[lang] ?: lang} (${words.size})"))
        if (words.isEmpty()) addView(note("No saved words yet."))
        words.forEach { word ->
            addView(wordRow(word) {
                changeSavedWords(this@wordList) { UserWords.remove(filesDir, lang, word) }
                onChanged()
            })
        }
    }
}

private fun Context.wordRow(word: String, onRemove: () -> Unit) = LinearLayout(this).apply {
    orientation = LinearLayout.HORIZONTAL
    gravity = Gravity.CENTER_VERTICAL
    addView(TextView(context).apply {
        text = word
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
        setPadding(dp(4), 0, 0, 0)
    }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
    addView(TextView(context).apply {
        text = "✕"
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
        contentDescription = "Remove $word"
        val ripple = TypedValue().also { context.theme.resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, it, true) }
        setBackgroundResource(ripple.resourceId)
        setOnClickListener { onRemove() }
    }, LinearLayout.LayoutParams(dp(48), dp(44)))
}

private fun confirmForget(ctx: Context, onDone: () -> Unit) {
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Forget everything learned?")
        .setMessage("Your saved words and everything learned from your typing will be deleted from this phone. This cannot be undone.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Forget") { _, _ ->
            changeSavedWords(ctx) { UserWords.forgetAll(ctx.filesDir) }
            onDone()
        }
        .show()
}

/**
 * Changes the saved files so that no keyboard write queued before can bring the old data back:
 * the change is stamped first, under the lock the keyboard's writes take (see UserWords.writeIfUnchanged).
 */
private fun changeSavedWords(ctx: Context, change: () -> Unit) = synchronized(UserWords.LOCK) {
    TypingPrefs(ctx).markDictionaryChanged()
    change()
}
