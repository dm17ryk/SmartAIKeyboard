package com.github.dm17ryk.smartaikeyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView.SpecialKey

class LlmKeyboardService : InputMethodService() {

    private data class LanguageSpec(val label: String, val name: String, val resId: Int)

    private lateinit var dyn: DynamicKeyboardView
    private lateinit var languages: List<LanguageSpec>
    private var currentLangIndex: Int = 0

    private var inputRoot: View? = null

    @Volatile private var switchingLang = false

    private fun handleLang(step: Int) {
        if (switchingLang)
            return
        switchingLang = true
        try {
            switchLang(step) // внутри уже вызовет renderCurrentLayout(...)
        } finally {
            switchingLang = false
        }
    }

    override fun onCreate() {
        super.onCreate()
        languages = loadAvailableLanguages()
        val sysLang = resources.configuration.locales[0].language
        currentLangIndex = languages.indexOfFirst { it.label.equals(sysLang, true) }.let { if (it >= 0) it else 0 }
        dyn = DynamicKeyboardView(this) { ev -> handleKeyEvent(ev) }

        // провайдер подписей языков для бабла на пробеле
        dyn.langPeekProvider = {
            val prev = languages[wrapIndex(currentLangIndex - 1)].nameOrLabel()
            val curr = languages[wrapIndex(currentLangIndex)].nameOrLabel()
            val next = languages[wrapIndex(currentLangIndex + 1)].nameOrLabel()
            Triple(prev, curr, next)
        }
    }

    override fun onCreateInputView(): View {
        val view = LayoutInflater.from(this).inflate(R.layout.ime_keyboard, null)
        inputRoot = view
        val container = view.findViewById<LinearLayout>(R.id.keyboard_container)
        renderCurrentLayout(container)
        return view
    }

    private fun loadAvailableLanguages(): List<LanguageSpec> {
        val out = mutableListOf<LanguageSpec>()
        val fields = R.xml::class.java.fields
        for (f in fields) {
            val name = f.name
            if (name.startsWith("layout_")) {
                val resId = f.getInt(null)
                val spec = KeyboardLoader.load(this, resId)
                out.add(LanguageSpec(label = spec.label.ifBlank { name.takeLast(2).uppercase() }, name = spec.name, resId = resId))
            }
        }
        return out
    }

    private fun renderCurrentLayout(container: LinearLayout) {
        if (languages.isEmpty()) return
        val lang = languages[currentLangIndex]
        val spec = KeyboardLoader.load(this, lang.resId)
        dyn.langLabel = lang.name.ifBlank { lang.label.ifBlank { ".." } }
        dyn.buildInto(container, spec)
    }

    private fun handleKeyEvent(ev: DynamicKeyboardView.KeyEvent) {
        val ic = currentInputConnection ?: return
        when (ev.special) {
            SpecialKey.SHIFT -> Unit
            SpecialKey.LANG,
            SpecialKey.LANG_NEXT -> handleLang(+1)
            SpecialKey.LANG_PREV -> handleLang(-1)
            SpecialKey.SPACE -> ic.commitText(" ", 1)
            SpecialKey.DELETE -> ic.deleteSurroundingText(1, 0)
            SpecialKey.ENTER -> sendEnter(ic)
            SpecialKey.HIDE -> requestHideSelf(InputMethodManager.HIDE_NOT_ALWAYS)
            null -> {
                val out = ev.text ?: return
                ic.commitText(out, 1)
            }
        }
    }

    private fun switchLang(step: Int) {
        if (languages.isEmpty()) return
        currentLangIndex = wrapIndex(currentLangIndex + step)
        val container = inputRoot?.findViewById<LinearLayout>(R.id.keyboard_container) ?: return
        renderCurrentLayout(container)
    }

    private fun wrapIndex(i: Int): Int {
        val n = languages.size; var x = i % n; if (x < 0) x += n; return x
    }
    private fun LanguageSpec.nameOrLabel(): String = if (name.isNotBlank()) name else label

    private fun sendEnter(ic: InputConnection) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }
}
