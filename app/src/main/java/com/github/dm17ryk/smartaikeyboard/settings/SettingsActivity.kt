package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.debug.DebugPrefs
import com.github.dm17ryk.smartaikeyboard.debug.DebugSync
import androidx.core.content.pm.PackageInfoCompat
import com.github.dm17ryk.smartaikeyboard.layout.KeyboardLoader
import com.github.dm17ryk.smartaikeyboard.ui.DynamicKeyboardView
import com.github.dm17ryk.smartaikeyboard.ui.theme.DynamicTheme
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyPalette
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardCase
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyShape
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeycapDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightEffect
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme
import com.github.dm17ryk.smartaikeyboard.ui.theme.StylePrefs
import com.github.dm17ryk.smartaikeyboard.ui.theme.Themes
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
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
    private lateinit var shapeGrid: LinearLayout
    private val lightPreviews = mutableListOf<Pair<LightPreviewView, LightEffect>>()
    private val swatches = mutableListOf<Pair<ThemeSwatchView, KeyboardTheme>>()
    private val previewKeyboard by lazy { DynamicKeyboardView(this) { } }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebugLog.ensureInit(this) // the keyboard service may not have started in this process yet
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
        val collections = DynamicTheme.build(this)?.let { listOf("Material You" to listOf(it)) + Themes.COLLECTIONS } ?: Themes.COLLECTIONS
        collections.forEach { (collection, themes) ->
            page.addView(TextView(this).apply {
                text = collection
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setPadding(0, dp(10), 0, dp(6))
            })
            page.addView(gallery(themes))
        }

        page.addView(section("Key shape"))
        shapeGrid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(shapeGrid)

        page.addView(section("Realism"))
        page.addView(switch("Realistic mechanical keycaps", style.mechanical) { update(style.copy(mechanical = it)) })
        page.addView(TextView(this).apply {
            text = "Keyboard case"
            setPadding(0, dp(8), 0, dp(4))
        })
        page.addView(choiceRow(KeyboardCase.entries.map { it.title }, style.case.ordinal) { update(style.copy(case = KeyboardCase.entries[it])) })

        page.addView(section("Accents"))
        page.addView(switch("Shift and Delete in the accent color", style.accentKeys) { update(style.copy(accentKeys = it)) })
        page.addView(switch("Glowing spectrum letters", style.glowLegends) { update(style.copy(glowLegends = it)) })

        page.addView(section("Lights and effects"))
        page.addView(lightGrid())
        page.addView(slider("Light brightness", KeyboardStyle.LIGHT_RANGE, style.lightPct, "%") { update(style.copy(lightPct = it)) })

        page.addView(section("Size and feel"))
        page.addView(slider("Vibration", KeyboardStyle.HAPTIC_RANGE, style.hapticPct, "%") { update(style.copy(hapticPct = it)) })
        page.addView(switch("Vibrate on key release too", style.releaseHaptic) { update(style.copy(releaseHaptic = it)) })
        page.addView(slider("Key height", KeyboardStyle.HEIGHT_RANGE, style.heightPct, "%") { update(style.copy(heightPct = it)) })
        page.addView(slider("Letter size", KeyboardStyle.LEGEND_RANGE, style.legendPct, "%") { update(style.copy(legendPct = it)) })
        page.addView(slider("Key spring", KeyboardStyle.SPRING_RANGE, style.springPct, "%") { update(style.copy(springPct = it)) })
        page.addView(slider("Space between keys", KeyboardStyle.GAP_RANGE, style.gapDp, " dp") { update(style.copy(gapDp = it)) })

        page.addView(section("Typing"))
        page.addView(switch("Capitalize the start of sentences", style.autoCaps) { update(style.copy(autoCaps = it)) })
        page.addView(switch("Double space types a period", style.doubleSpacePeriod) { update(style.copy(doubleSpacePeriod = it)) })
        page.addView(switch("Hold space and slide to move the cursor", style.spaceCursor) { update(style.copy(spaceCursor = it)) })

        page.addView(section("Legends"))
        page.addView(switch("Symbols in the corner of keys", style.showHints) { update(style.copy(showHints = it)) })
        page.addView(switch("Capital letters on keys", style.uppercaseLegends) { update(style.copy(uppercaseLegends = it)) })
        page.addView(switch("Enlarged letter while pressing", style.keyPreview) { update(style.copy(keyPreview = it)) })

        addDebugSection(page)

        val scroll = ScrollView(this).apply { addView(page) }
        // Android 15+ draws apps edge to edge: keep the page clear of the status and navigation bars.
        ViewCompat.setOnApplyWindowInsetsListener(scroll) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(scroll)
        renderPreview()
        renderShapes()
    }

    /**
     * Debug mode: typing logs go to the private debug repository, and new development builds are
     * installed from it. Both need a GitHub token limited to that repository.
     */
    private fun addDebugSection(page: LinearLayout) {
        val prefs = DebugPrefs(this)
        page.addView(section("Debug"))
        page.addView(TextView(this).apply {
            text = "While debug mode is on, the keyboard records the keys you press, what it corrected and why, " +
                "and the text of the field when you close the keyboard, and sends it to the developer's private " +
                "repository. Never in password fields. Updates come from the same place."
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            alpha = 0.75f
        })
        page.addView(switch("Debug mode", prefs.enabled) { DebugLog.setEnabled(this, it) })
        val token = EditText(this).apply {
            hint = "GitHub token"
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD
            setText(prefs.token)
        }
        page.addView(token, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        val status = TextView(this).apply {
            text = prefs.status
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(0, dp(6), 0, 0)
        }
        fun show(msg: String) = runOnUiThread { status.text = msg }
        page.addView(row(
            button("Save token") { prefs.token = token.text.toString(); show("Token saved") },
            button("Send logs") { show("Sending…"); DebugSync.uploadNow(this) { show(it) } },
        ))
        page.addView(row(
            button("Check for update") { show("Checking…"); DebugSync.checkUpdateNow(this) { show(it) } },
        ))
        val version = PackageInfoCompat.getLongVersionCode(packageManager.getPackageInfo(packageName, 0))
        page.addView(TextView(this).apply { text = "Build $version"; alpha = 0.6f })
        page.addView(status)
    }

    override fun onStart() {
        super.onStart()
        previewKeyboard.resumeLights()
    }

    override fun onStop() {
        previewKeyboard.pauseLights()
        super.onStop()
    }

    private fun update(newStyle: KeyboardStyle) {
        if (newStyle == style) return
        val themeChanged = newStyle.theme != style.theme || newStyle.shape != style.shape ||
            newStyle.accentKeys != style.accentKeys || newStyle.mechanical != style.mechanical
        style = newStyle
        StylePrefs.save(this, style)
        renderPreview()
        if (themeChanged) renderShapes()
        lightPreviews.forEach { (v, e) -> v.theme = style.theme; v.chosen = e == style.lights }
    }

    /** A row of exclusive choices; the picked one is filled. */
    private fun choiceRow(labels: List<String>, selected: Int, onPick: (Int) -> Unit) = MaterialButtonToggleGroup(this).apply {
        isSingleSelection = true
        isSelectionRequired = true
        labels.forEachIndexed { i, label ->
            val b = MaterialButton(this@SettingsActivity, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = label
                isAllCaps = false
            }
            addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            if (i == selected) check(b.id)
        }
        addOnButtonCheckedListener { _, id, checked -> if (checked) onPick(indexOfChild(findViewById(id))) }
    }

    /** Effect cards in two columns, each animating its own effect. */
    private fun lightGrid() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        LightEffect.entries.chunked(2).forEach { pair ->
            val row = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { effect ->
                val preview = LightPreviewView(this@SettingsActivity, effect).apply {
                    theme = style.theme
                    chosen = effect == style.lights
                }
                lightPreviews += preview to effect
                val card = LinearLayout(this@SettingsActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))
                    addView(TextView(this@SettingsActivity).apply {
                        text = effect.title
                        setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                        setPadding(dp(4), dp(4), 0, dp(6))
                    })
                    contentDescription = effect.title
                    setOnClickListener { update(style.copy(lights = effect)) }
                }
                row.addView(card, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) })
            }
            if (pair.size == 1) row.addView(View(this@SettingsActivity), LinearLayout.LayoutParams(0, 0, 1f))
            addView(row)
        }
    }

    /** Shape cards: a letter key and Enter drawn in the current theme; the chosen one is outlined. */
    private fun renderShapes() {
        shapeGrid.removeAllViews()
        KeyShape.entries.chunked(2).forEach { pair ->
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            pair.forEach { shape -> row.addView(shapeCard(shape), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { setMargins(dp(4), dp(4), dp(4), dp(4)) }) }
            if (pair.size == 1) row.addView(View(this), LinearLayout.LayoutParams(0, 0, 1f))
            shapeGrid.addView(row)
        }
    }

    private fun shapeCard(shape: KeyShape): View {
        val t = style.theme
        val density = resources.displayMetrics.density
        fun cap(p: KeyPalette, label: String, sp: Float = 15f) = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(p.legend)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            background = KeycapDrawable(p, shape, t.dark, density, KeyboardStyle.releaseMs(style.springPct), t.morph, style.mechanical)
            isClickable = false
        }
        val keys = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(10))
            setBackgroundColor(t.deck)
            addView(cap(t.letter, "A"), LinearLayout.LayoutParams(dp(44), dp(44)).apply { marginEnd = dp(8) })
            addView(cap(t.accent, "↵", 24f), LinearLayout.LayoutParams(dp(76), dp(44)))
        }
        val chosen = shape == style.shape
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(6), dp(6), dp(6), dp(6))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setStroke(dp(if (chosen) 2 else 1), if (chosen) t.accent.top else 0x22000000)
            }
            addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(TextView(this@SettingsActivity).apply {
                text = shape.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(dp(4), dp(6), 0, dp(2))
            })
            contentDescription = shape.title
            setOnClickListener { update(style.copy(shape = shape)) }
        }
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

    /** A row of theme previews; tapping one applies it. */
    private fun gallery(themes: List<KeyboardTheme>) = HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val strip = LinearLayout(this@SettingsActivity).apply { orientation = LinearLayout.HORIZONTAL }
        themes.forEach { theme ->
            val swatch = ThemeSwatchView(this@SettingsActivity, theme).apply { chosen = theme.id == style.theme.id }
            swatches += swatch to theme
            val card = LinearLayout(this@SettingsActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(swatch, LinearLayout.LayoutParams(dp(132), dp(84)))
                addView(TextView(this@SettingsActivity).apply {
                    text = theme.name
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(2), dp(4), 0, 0)
                })
                contentDescription = theme.name
                setOnClickListener {
                    update(style.copy(theme = theme))
                    swatches.forEach { (v, t) -> v.chosen = t.id == theme.id }
                }
            }
            strip.addView(card, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(10) })
        }
        addView(strip)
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
