package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyShape
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs
import com.github.dm17ryk.smartaikeyboard.ui.theme.Themes
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider

/**
 * The app's only screen: turn the keyboard on and set how it looks. A live keyboard at the top
 * shows every change at once; changes are saved immediately and the keyboard picks them up the
 * next time it opens.
 */
class SettingsActivity : AppCompatActivity() {

    private var style = KeyboardStyle()
    private lateinit var preview: LinearLayout
    private val previewKeyboard by lazy { DynamicKeyboardView(this) { } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        style = StylePrefs.load(this)

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }
        page.addView(title("Smart AI Keyboard"))
        page.addView(row(
            button("Enable keyboard") { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) },
            button("Switch keyboard") { getSystemService(InputMethodManager::class.java).showInputMethodPicker() },
        ))
        page.addView(EditText(this).apply { hint = "Try typing here" }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        preview = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(6), dp(6), dp(6), dp(6)) }
        page.addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(16) })

        page.addView(section("Theme"))
        page.addView(chips(Themes.ALL.map { it.name }, Themes.ALL.indexOf(style.theme)) { update(style.copy(theme = Themes.ALL[it])) })

        page.addView(section("Key shape"))
        page.addView(chips(KeyShape.entries.map { it.title }, style.shape.ordinal) { update(style.copy(shape = KeyShape.entries[it])) })

        page.addView(section("Size and feel"))
        page.addView(slider("Key height", KeyboardStyle.HEIGHT_RANGE, style.heightPct, "%") { update(style.copy(heightPct = it)) })
        page.addView(slider("Letter size", KeyboardStyle.LEGEND_RANGE, style.legendPct, "%") { update(style.copy(legendPct = it)) })
        page.addView(slider("Key spring", KeyboardStyle.SPRING_RANGE, style.springPct, "%") { update(style.copy(springPct = it)) })
        page.addView(slider("Space between keys", KeyboardStyle.GAP_RANGE, style.gapDp, " dp") { update(style.copy(gapDp = it)) })

        page.addView(section("Legends"))
        page.addView(switch("Symbols in the corner of keys", style.showHints) { update(style.copy(showHints = it)) })
        page.addView(switch("Capital letters on keys", style.uppercaseLegends) { update(style.copy(uppercaseLegends = it)) })
        page.addView(switch("Enlarged letter while pressing", style.keyPreview) { update(style.copy(keyPreview = it)) })

        val scroll = ScrollView(this).apply { addView(page) }
        // Android 15+ draws apps edge to edge: keep the page clear of the status and navigation bars.
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(scroll)
        renderPreview()
    }

    private fun update(newStyle: KeyboardStyle) {
        if (newStyle == style) return
        style = newStyle
        StylePrefs.save(this, style)
        renderPreview()
    }

    private fun renderPreview() {
        previewKeyboard.style = style
        preview.setBackgroundColor(style.theme.deck)
        previewKeyboard.buildInto(preview, KeyboardLoader.load(this, R.xml.layout_en_qwerty))
    }

    // ---------- small view builders ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun title(text: String) = TextView(this).apply {
        this.text = text
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 26f)
        setPadding(0, 0, 0, dp(12))
    }

    private fun section(text: String) = TextView(this).apply {
        this.text = text.uppercase()
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        letterSpacing = 0.08f
        setPadding(0, dp(24), 0, dp(8))
    }

    private fun row(vararg views: View) = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEach { addView(it, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }) }
    }

    private fun button(text: String, onClick: () -> Unit) = MaterialButton(this).apply {
        this.text = text
        setOnClickListener { onClick() }
    }

    private fun chips(labels: List<String>, selected: Int, onPick: (Int) -> Unit) = ChipGroup(this).apply {
        isSingleSelection = true
        isSelectionRequired = true
        labels.forEachIndexed { i, label ->
            addView(Chip(this@SettingsActivity).apply {
                id = View.generateViewId()
                text = label
                isCheckable = true
                isChecked = i == selected
                setOnCheckedChangeListener { _, checked -> if (checked) onPick(i) }
            })
        }
    }

    private fun slider(label: String, range: IntRange, value: Int, unit: String, onChange: (Int) -> Unit): View {
        val caption = TextView(this)
        fun show(v: Int) { caption.text = "$label: $v$unit" }
        show(value)
        val slider = Slider(this).apply {
            valueFrom = range.first.toFloat()
            valueTo = range.last.toFloat()
            stepSize = 1f
            this.value = value.toFloat()
            addOnChangeListener { _, v, fromUser -> show(v.toInt()); if (fromUser) onChange(v.toInt()) }
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(caption)
            addView(slider)
        }
    }

    private fun switch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) = MaterialSwitch(this).apply {
        text = label
        isChecked = checked
        setOnCheckedChangeListener { _, c -> onChange(c) }
    }
}
