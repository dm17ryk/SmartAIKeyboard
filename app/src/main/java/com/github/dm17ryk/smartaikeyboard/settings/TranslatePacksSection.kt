package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.translate.MlKitTranslator
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic
import java.util.Locale

/**
 * Translation language packs (#149): the Google ML Kit packs on this phone, each with Delete. Packs are
 * downloaded only from the Translate panel, when the user taps Download.
 */
internal fun Context.translatePacksSection(): View {
    val list = column()
    val state = note("Reading the list…")

    fun reload() {
        MlKitTranslator.downloaded { codes ->
            list.removeAllViews()
            when {
                codes == null -> state.text = "The list cannot be read right now."
                codes.isEmpty() -> state.text = "No language packs on this phone."
                else -> {
                    state.text = "About ${TranslateLogic.PACK_MB} MB each."
                    for (code in codes) list.addView(packRow(code) { reload() })
                }
            }
        }
    }

    return column {
        addView(section("Translation language packs"))
        addView(note(
            "The Translate panel uses Google ML Kit for the languages it covers. Each language needs a pack " +
                "of about ${TranslateLogic.PACK_MB} MB, downloaded from Google only when you tap Download in the " +
                "panel. The translation itself runs on the phone. ML Kit sends Google usage and diagnostics " +
                "data (not your text); see Privacy in the README."
        ))
        addView(state)
        addView(list)
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = reload()
            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }
}

/** "🇷🇺 Russian  [Delete]". */
private fun Context.packRow(code: String, onDeleted: () -> Unit): View {
    val name = Locale.forLanguageTag(code).getDisplayLanguage(Locale.ENGLISH).ifEmpty { code }
    val label = TextView(this).apply {
        text = "${TranslateLogic.flag(code)}  $name"
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
    }
    lateinit var delete: View
    delete = button("Delete") {
        delete.isEnabled = false
        MlKitTranslator.delete(code) { error ->
            if (error == null) onDeleted() else { label.text = "${TranslateLogic.flag(code)}  $name: $error"; delete.isEnabled = true }
        }
    }
    return LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = android.view.Gravity.CENTER_VERTICAL
        addView(label, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(delete)
    }
}
