package com.github.dm17ryk.smartaikeyboard.ime

import android.inputmethodservice.InputMethodService
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView.SpecialKey

class LlmKeyboardService : InputMethodService() {

    private var inputView: View? = null
    private lateinit var dyn: DynamicKeyboardView
    //private var currentLang: Lang = Lang.EN

    //enum class Lang { EN, RU }
    // Дата-класс для описания языка клавиатуры
    private data class LanguageSpec(val label: String, val name: String, val resId: Int)

    private lateinit var languages: List<LanguageSpec>
    private var currentLangIndex: Int = 0

    override fun onCreate() {
        super.onCreate()
        // Инициализируем список языков, доступных через файлы раскладки
        languages = loadAvailableLanguages()
        // Выбираем язык по умолчанию на основе системного (если доступен)
        val sysLang = resources.configuration.locales[0].language // системный код, например "ru" или "en"
        currentLangIndex = languages.indexOfFirst {
            it.label.equals(sysLang, ignoreCase = true)
        }.let { if (it != -1) it else 0 }

        // Инициализируем DynamicKeyboardView с колбэком
        dyn = DynamicKeyboardView(this) { ev -> handleKeyEvent(ev) }
    }

    /** Сканирует ресурсы и загружает все раскладки клавиатур */
    private fun loadAvailableLanguages(): List<LanguageSpec> {
        val result = mutableListOf<LanguageSpec>()
        val fields = R.xml::class.java.fields
        for (field in fields) {
            val name = field.name
            if (name.startsWith("layout_")) {
                val resId = field.getInt(null)
                // Загружаем раскладку, чтобы получить данные языка
                val spec = KeyboardLoader.load(this, resId)
                // Добавляем язык в список
                result.add(LanguageSpec(spec.label, spec.name, resId))
            }
        }
        return result
    }

    override fun onCreateInputView(): View {
        val view = LayoutInflater.from(this).inflate(R.layout.ime_keyboard, null)
        renderCurrentLayout(view.findViewById(R.id.keyboard_container))
        inputView = view
        return view
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        dyn.isShift = false
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun renderCurrentLayout(container: LinearLayout) {
        // Загружаем раскладку для текущего языка по индексу
        val langSpec = languages[currentLangIndex]
        val keyboardSpec = KeyboardLoader.load(this, langSpec.resId)
        // Устанавливаем метку языка на кнопке переключения (например "EN" или "RU")
        dyn.langLabel = langSpec.label
        // Строим раскладку в контейнер
        dyn.buildInto(container, keyboardSpec)
    }

    private fun handleKeyEvent(ev: DynamicKeyboardView.KeyEvent) {
        val ic = currentInputConnection ?: return
        when (ev.special) {
            SpecialKey.SHIFT -> dyn.isShift = !dyn.isShift
            SpecialKey.LANG  -> {
                // Переключаем индекс языка по кругу
                currentLangIndex = (currentLangIndex + 1) % languages.size
                dyn.isShift = false
                // Перерисовываем клавиатуру под новый язык
                val container = inputView?.findViewById<LinearLayout>(R.id.keyboard_container) ?: return
                renderCurrentLayout(container)
            }
            SpecialKey.SPACE -> ic.commitText(" ", 1)
            SpecialKey.DELETE -> ic.deleteSurroundingText(1, 0)
            SpecialKey.ENTER  -> sendEnter(ic)
            null -> {
                ev.text?.let { ic.commitText(it, 1) }
            }
        }
    }

    private fun sendEnter(ic: InputConnection) {
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_ENTER))
        ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_ENTER))
    }
}
