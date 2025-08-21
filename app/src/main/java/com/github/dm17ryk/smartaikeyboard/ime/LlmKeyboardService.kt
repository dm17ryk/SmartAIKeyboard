package com.github.dm17ryk.smartaikeyboard.ime

import android.inputmethodservice.InputMethodService
import android.os.Build
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import androidx.annotation.RequiresApi
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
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

    // --- режимы: буквы / 123 / {&=} ---
    private enum class Mode { ALPHA, NUM, SYM }
    private var mode: Mode = Mode.ALPHA
    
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

    override fun onInitializeInterface() {
        super.onInitializeInterface()
        //KeyboardLoader.initialize(this)
    }

    @RequiresApi(Build.VERSION_CODES.R)
    override fun onCreateInputView(): View {
        val view = LayoutInflater.from(this).inflate(R.layout.ime_keyboard, null)
        inputRoot = view
        val container = view.findViewById<LinearLayout>(R.id.keyboard_container)
        renderCurrentLayout(container)

        // ВАЖНО: отступ по нижним inset’ам даём ИМЕННО контейнеру клавиш,
        // и не «съедаем» inset’ы (возвращаем их), чтобы система не рисовала поверх «полосу».
        ViewCompat.setOnApplyWindowInsetsListener(container) { v, insets ->
            val nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            v.setPadding(v.paddingLeft, v.paddingTop, v.paddingRight, nav.bottom)
            insets // не CONSUMED — прокидываем дальше
        }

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
        when (mode) {
            Mode.ALPHA -> {
                if (languages.isEmpty()) return
                val lang = languages[currentLangIndex]
                val spec = KeyboardLoader.load(this, lang.resId)
                dyn.langLabel = lang.name.ifBlank { lang.label.ifBlank { ".." } }

                // В буквенном режиме: нижний левый — "123", слева в последней строке — обычный Shift
                dyn.bottomModeLabel = "123"
                dyn.bottomModeToggle = SpecialKey.MODE_NUM
                dyn.leftEdgeLabel = null
                dyn.leftEdgeToggle = null

                dyn.buildInto(container, spec)
            }
            Mode.NUM -> {
                val spec = KeyboardLoader.load(this, R.xml.digits)

                // В NUM: нижний левый — "ABC", слева в последней строке — "{&=" (включить SYM)
                dyn.bottomModeLabel = "ABC"
                dyn.bottomModeToggle = SpecialKey.MODE_ALPHA
                dyn.leftEdgeLabel = "{&="
                dyn.leftEdgeToggle = SpecialKey.MODE_SYM

                dyn.buildInto(container, spec)
            }
            Mode.SYM -> {
                val spec = KeyboardLoader.load(this, R.xml.symbols)

                // В SYM: нижний левый — "ABC", слева в последней строке — "123" (вернуться на NUM)
                dyn.bottomModeLabel = "ABC"
                dyn.bottomModeToggle = SpecialKey.MODE_ALPHA
                dyn.leftEdgeLabel = "123"
                dyn.leftEdgeToggle = SpecialKey.MODE_NUM

                dyn.buildInto(container, spec)
            }
        }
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

            // Новые спецклавиши режимов
            SpecialKey.MODE_NUM -> { mode = Mode.NUM; rerender() }
            SpecialKey.MODE_SYM -> { mode = Mode.SYM; rerender() }
            SpecialKey.MODE_ALPHA -> { mode = Mode.ALPHA; rerender() }

            null -> {
                val out = ev.text ?: return
                ic.commitText(out, 1)
            }
        }
    }

    private fun rerender() {
        val container = inputRoot?.findViewById<LinearLayout>(R.id.keyboard_container) ?: return
        renderCurrentLayout(container)
    }

    private fun switchLang(step: Int) {
        if (languages.isEmpty()) return
        currentLangIndex = wrapIndex(currentLangIndex + step)
        // При смене языка остаёмся в текущем режиме ALPHA/NUM/SYM; если ALPHA — меняется язык.
        rerender()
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
