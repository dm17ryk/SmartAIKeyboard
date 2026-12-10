package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightEffect
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightingStyle

// The Lights page (#161): the legend backlight and the RGB effects.

fun lightsPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val start = host.style
    fun set(change: (LightingStyle) -> LightingStyle) = host.update(host.style.copy(lighting = change(host.style.lighting)))

    val previews = mutableListOf<Pair<LightPreviewView, LightEffect>>()
    val cards = LightEffect.entries.map { effect -> ctx.lightCard(effect, host, previews) }
    val backlightSlider = ctx.slider("Backlight brightness", LightingStyle.PCT_RANGE, start.lighting.backlightPct, "%") { v ->
        set { it.copy(backlightPct = v) }
    }
    val functionSlider = ctx.slider("Function key legends", LightingStyle.PCT_RANGE, start.lighting.functionLegendPct, "%") { v ->
        set { it.copy(functionLegendPct = v) }
    }
    val lightSlider = ctx.slider("Light brightness", KeyboardStyle.LIGHT_RANGE, start.lightPct, "%") {
        host.update(host.style.copy(lightPct = it))
    }

    val root = ctx.column {
        addView(ctx.section("Backlight"))
        addView(backlightSlider)
        addView(ctx.note("Up: the letters get whiter and glow. Down: they fade until the light looks off."))
        addView(functionSlider)
        addView(ctx.note("Shift, Delete, Enter and the page keys. Lower blends their symbols into the key."))

        addView(ctx.section("RGB effects"))
        addView(ctx.twoColumns(cards))
        addView(lightSlider)
    }

    // The sliders follow the style too, so they stay true if it changes from elsewhere.
    fun sync(s: KeyboardStyle) {
        previews.forEach { (v, e) -> v.theme = s.theme; v.chosen = e == s.lights }
        backlightSlider.setSlider(s.lighting.backlightPct)
        functionSlider.setSlider(s.lighting.functionLegendPct)
        lightSlider.setSlider(s.lightPct)
    }
    return PageContent(root) { s -> sync(s) }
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
