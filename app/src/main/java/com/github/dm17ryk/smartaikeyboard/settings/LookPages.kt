package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.theme.DynamicTheme
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyPalette
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyShape
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardCase
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeycapDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightEffect
import com.github.dm17ryk.smartaikeyboard.ui.theme.Themes

// Pages about how the keyboard looks: themes, keys, lights.

fun themesPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val swatches = mutableListOf<Pair<ThemeSwatchView, KeyboardTheme>>()
    val collections = DynamicTheme.build(ctx)?.let { listOf("Material You" to listOf(it)) + Themes.COLLECTIONS } ?: Themes.COLLECTIONS
    val root = ctx.column {
        collections.forEach { (collection, themes) ->
            addView(ctx.subheading(collection))
            addView(ctx.gallery(themes, host, swatches))
        }
    }
    return PageContent(root) { style -> swatches.forEach { (v, t) -> v.chosen = t.id == style.theme.id } }
}

/** A row of theme previews; tapping one applies it. */
private fun Context.gallery(themes: List<KeyboardTheme>, host: SettingsHost, swatches: MutableList<Pair<ThemeSwatchView, KeyboardTheme>>) =
    HorizontalScrollView(this).apply {
        isHorizontalScrollBarEnabled = false
        val strip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        themes.forEach { theme ->
            val swatch = ThemeSwatchView(context, theme).apply { chosen = theme.id == host.style.theme.id }
            swatches += swatch to theme
            val card = column {
                addView(swatch, LinearLayout.LayoutParams(dp(132), dp(84)))
                addView(TextView(context).apply {
                    text = theme.name
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                    setPadding(dp(2), dp(4), 0, 0)
                })
                contentDescription = theme.name
                setOnClickListener { host.update(host.style.withTheme(theme)) }
            }
            strip.addView(card, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(10) })
        }
        addView(strip)
    }

fun keysPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val style = host.style
    val shapeGrid = ctx.column()
    // Typewriter and Antique caps have a look of their own and carry the letter only: these two
    // switches do nothing on them, so they are greyed out with a note while such a shape is chosen.
    val mechanicalSwitch = ctx.switch("Realistic mechanical keycaps", style.mechanical) { host.update(host.style.copy(mechanical = it)) }
    val mechanicalNote = ctx.note("Round keys have their own look; this applies to the other shapes.")
    val hintsSwitch = ctx.switch("Symbols in the corner of keys", style.showHints) { host.update(host.style.copy(showHints = it)) }
    val hintsNote = ctx.note("Round keys show the letter only; the symbol is still on a long press.")
    // Fine-tuning of the chosen shape (#138); a new shape starts from its own values again.
    val cornerSlider = ctx.slider("Corner rounding", KeyboardStyle.CORNER_RANGE, style.cornerSliderPct, "%") {
        host.update(host.style.copy(cornerPct = it))
    }
    val depthSlider = ctx.slider("3D height", KeyboardStyle.DEPTH_RANGE, style.depthSliderPct, "%") {
        host.update(host.style.copy(depthPct = it))
    }
    val resetShape = ctx.button("Reset to the shape's own") {
        host.update(host.style.copy(cornerPct = KeyboardStyle.OWN, depthPct = KeyboardStyle.OWN))
    }
    val shapeNote = ctx.note("Round typewriter keys keep their own corners and height.")
    fun showShapeSliders(s: KeyboardStyle) {
        cornerSlider.setSlider(s.cornerSliderPct)
        depthSlider.setSlider(s.depthSliderPct)
        val on = s.shapeAdjustable
        for (v in listOf(cornerSlider, depthSlider, resetShape)) v.visibility = if (on) View.VISIBLE else View.GONE
        shapeNote.visibility = if (on) View.GONE else View.VISIBLE
    }
    fun showRoundCaps(s: KeyboardStyle) {
        val round = s.shape.rimmed
        mechanicalSwitch.isEnabled = !round
        hintsSwitch.isEnabled = !round
        mechanicalNote.visibility = if (round) View.VISIBLE else View.GONE
        hintsNote.visibility = if (round) View.VISIBLE else View.GONE
    }
    val root = ctx.column {
        addView(ctx.section("Key shape"))
        addView(shapeGrid)
        addView(cornerSlider)
        addView(depthSlider)
        addView(resetShape)
        addView(shapeNote)

        addView(ctx.section("Realism"))
        addView(mechanicalSwitch)
        addView(mechanicalNote)
        addView(ctx.switch("Entrance animation", style.entrance) { host.update(host.style.copy(entrance = it)) })
        addView(ctx.note("When the keyboard opens, the keycaps snap onto their switches, with the key sound. A touch ends it at once."))
        addView(ctx.subheading("Keyboard case"))
        addView(ctx.choiceRow(KeyboardCase.entries.map { it.title }, style.case.ordinal) { host.update(host.style.copy(case = KeyboardCase.entries[it])) })

        addView(ctx.section("Accents"))
        addView(ctx.switch("Shift and Delete in the accent color", style.accentKeys) { host.update(host.style.copy(accentKeys = it)) })
        addView(ctx.switch("Glowing spectrum letters", style.glowLegends) { host.update(host.style.copy(glowLegends = it)) })

        addView(ctx.section("Size"))
        addView(ctx.slider("Key height", KeyboardStyle.HEIGHT_RANGE, style.heightPct, "%") { host.update(host.style.copy(heightPct = it)) })
        addView(ctx.slider("Key width", KeyboardStyle.WIDTH_RANGE, style.widthPct, "%") { host.update(host.style.copy(widthPct = it)) })
        addView(ctx.slider("Letter size", KeyboardStyle.LEGEND_RANGE, style.legendPct, "%") { host.update(host.style.copy(legendPct = it)) })
        addView(ctx.slider("Space between keys", KeyboardStyle.GAP_RANGE, style.gapDp, " dp") { host.update(host.style.copy(gapDp = it)) })
        addView(ctx.slider("Key spring", KeyboardStyle.SPRING_RANGE, style.springPct, "%") { host.update(host.style.copy(springPct = it)) })

        addView(ctx.section("Legends"))
        addView(ctx.subheading("Font"))
        addView(ctx.choiceRow(LegendFont.entries.map { it.title }, style.font.ordinal) { host.update(host.style.copy(font = LegendFont.entries[it])) })
        addView(hintsSwitch)
        addView(hintsNote)
        addView(ctx.switch("Capital letters on keys", style.uppercaseLegends) { host.update(host.style.copy(uppercaseLegends = it)) })
    }
    fun renderShapes(s: KeyboardStyle) {
        shapeGrid.removeAllViews()
        shapeGrid.addView(ctx.twoColumns(KeyShape.entries.map { ctx.shapeCard(it, s, host) }))
    }
    renderShapes(style)
    showRoundCaps(style)
    showShapeSliders(style)
    var drawn = style
    return PageContent(root) { s ->
        // The cards are drawn in the theme, shape and keycap style: redraw only when those change.
        val changed = s.theme != drawn.theme || s.shape != drawn.shape || s.accentKeys != drawn.accentKeys || s.mechanical != drawn.mechanical
        if (changed) renderShapes(s)
        showRoundCaps(s)
        showShapeSliders(s)
        drawn = s
    }
}

/** Shape card: a letter key and Enter drawn in the current theme; the chosen one is outlined. */
private fun Context.shapeCard(shape: KeyShape, style: KeyboardStyle, host: SettingsHost): View {
    val t = style.theme
    val density = resources.displayMetrics.density
    fun cap(p: KeyPalette, label: String, sp: Float = 15f) = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(p.legend)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        background = KeycapDrawable(p, shape, t.dark, density, KeyboardStyle.releaseMs(style.springPct), t.morph, style.mechanical, t.metal)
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
    return column {
        setPadding(dp(6), dp(6), dp(6), dp(6))
        background = outline(if (chosen) t.accent.top else OUTLINE, if (chosen) 2 else 1)
        addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(TextView(context).apply {
            text = shape.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), dp(6), 0, dp(2))
        })
        contentDescription = shape.title
        setOnClickListener { host.update(host.style.withShape(shape)) }
    }
}

fun lightsPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val previews = mutableListOf<Pair<LightPreviewView, LightEffect>>()
    val cards = LightEffect.entries.map { effect -> ctx.lightCard(effect, host, previews) }
    val root = ctx.column {
        addView(ctx.section("Lights and effects"))
        addView(ctx.twoColumns(cards))
        addView(ctx.slider("Light brightness", KeyboardStyle.LIGHT_RANGE, host.style.lightPct, "%") { host.update(host.style.copy(lightPct = it)) })
    }
    return PageContent(root) { s -> previews.forEach { (v, e) -> v.theme = s.theme; v.chosen = e == s.lights } }
}

/** An effect card animating its own effect. */
private fun Context.lightCard(effect: LightEffect, host: SettingsHost, previews: MutableList<Pair<LightPreviewView, LightEffect>>): View {
    val preview = LightPreviewView(this, effect).apply {
        theme = host.style.theme
        chosen = effect == host.style.lights
    }
    previews += preview to effect
    return column {
        addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, dp(64)))
        addView(TextView(context).apply {
            text = effect.title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPadding(dp(4), dp(4), 0, dp(6))
        })
        contentDescription = effect.title
        setOnClickListener { host.update(host.style.copy(lights = effect)) }
    }
}
