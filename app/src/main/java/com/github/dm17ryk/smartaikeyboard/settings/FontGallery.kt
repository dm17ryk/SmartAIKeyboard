package com.github.dm17ryk.smartaikeyboard.settings

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeycapDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendTypefaces
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import java.util.concurrent.Executors

/**
 * The legend font gallery (#162): one card per font, with a Latin, a Cyrillic and a Hebrew letter
 * drawn in it on keycaps of the current theme and shape, and the weight row under the cards. A font
 * that is not on the phone yet has a cloud mark and downloads when tapped; it is chosen once it is
 * there. Without Google Play services such fonts are not shown.
 */
internal class FontGallery(private val host: SettingsHost) {
    private val ctx = host.activity
    private val provider = FontDownloads.providerPresent(ctx)
    private val grid = ctx.column()
    private val weightButtons = LinkedHashMap<LegendWeight, MaterialButton>()
    /** Set while the row is checked from code, so that does not count as the user's pick. */
    private var settingWeight = false
    private val weightRow = MaterialButtonToggleGroup(ctx).apply {
        isSingleSelection = true
        isSelectionRequired = true
        LegendWeight.entries.forEach { w ->
            val b = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                id = View.generateViewId()
                text = w.title
                isAllCaps = false
            }
            weightButtons[w] = b
            addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
        addOnButtonCheckedListener { _, id, checked ->
            if (!checked || settingWeight) return@addOnButtonCheckedListener
            weightButtons.entries.firstOrNull { it.value.id == id }?.let { pickWeight(it.key) }
        }
    }
    private val weightNote = ctx.note("")
    private val picks = FontPicks()
    /** The latest pick waiting for each font's download, and what applies it. */
    private val waiting = HashMap<LegendFont, Pair<FontPicks.Ticket, () -> Unit>>()
    /** Downloads this gallery only watches to redraw their cards (started before a rotation). */
    private val watched = HashSet<LegendFont>()

    val view: View = ctx.column {
        addView(ctx.note("Fonts with a cloud are downloaded when you tap them. Letters a font does not have are drawn in a matching system font."))
        addView(grid)
        addView(ctx.subheading("Weight"))
        addView(weightRow)
        addView(weightNote)
    }

    /** The look the cards were drawn in; they are redrawn only when it changes. */
    private var drawn: KeyboardStyle? = null

    init { onStyle(host.style) }

    fun onStyle(s: KeyboardStyle) {
        val d = drawn
        val changed = d == null || s.theme != d.theme || s.shape != d.shape || s.mechanical != d.mechanical ||
            s.cornerRatio != d.cornerRatio || s.depthDp != d.depthDp || s.font != d.font || s.legendWeight != d.legendWeight
        if (changed) render(s)
        showWeights(s)
    }

    private fun render(s: KeyboardStyle) {
        drawn = s
        val fonts = LegendFont.entries.filter { provider || FontDownloads.anyOnPhone(ctx, it) }
        grid.removeAllViews()
        grid.addView(ctx.twoColumns(fonts.map { card(it, s) }))
        // A download this gallery does not wait for (started before a rotation): drop its mark when it ends.
        for (font in fonts) {
            if (FontDownloads.isDownloading(font) && font !in waiting && watched.add(font)) {
                FontDownloads.whenDone(font) {
                    watched.remove(font)
                    if (!ctx.isDestroyed) render(host.style)
                }
            }
        }
    }

    private fun showWeights(s: KeyboardStyle) {
        settingWeight = true
        weightButtons.forEach { (w, b) -> b.isEnabled = w in s.font.weights }
        weightButtons[s.legendWeightShown]?.let { weightRow.check(it.id) }
        settingWeight = false
        val missing = LegendWeight.entries.filter { it !in s.font.weights }
        weightNote.text = if (missing.isEmpty()) "" else "${s.font.title} has no ${missing.joinToString(" or ") { it.title.lowercase() }} weight."
        weightNote.visibility = if (missing.isEmpty()) View.GONE else View.VISIBLE
    }

    /** A card: three letters on keycaps in the font, then its name, a cloud mark if needed, and its kind. */
    private fun card(font: LegendFont, s: KeyboardStyle): View {
        val t = s.theme
        val density = ctx.resources.displayMetrics.density
        val samples = SAMPLE.map { letter ->
            TextView(ctx).apply {
                text = letter
                gravity = Gravity.CENTER
                includeFontPadding = false
                setTextColor(t.letter.legend)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 18f)
                background = KeycapDrawable(t.letter, s.shape, t.dark, density, KeyboardStyle.releaseMs(s.springPct),
                    t.morph, s.mechanical, t.metal, cornerRatio = s.cornerRatio, depthDp = s.depthDp)
                isClickable = false
            }
        }
        showTypeface(font, s.legendWeight, samples)
        val keys = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(6), ctx.dp(8))
            setBackgroundColor(t.deck)
            // The letters are only a sample: the card's description speaks for them.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            samples.forEach { addView(it, LinearLayout.LayoutParams(0, ctx.dp(40), 1f).apply { setMargins(ctx.dp(2), 0, ctx.dp(2), 0) }) }
        }
        val onPhone = LegendTypefaces.isOnPhone(ctx, font, s.legendWeight)
        val downloading = FontDownloads.isDownloading(font)
        val mark = when {
            downloading -> "  …"
            !onPhone -> "  ☁"
            else -> ""
        }
        val chosen = font == s.font
        return ctx.column {
            setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
            background = ctx.outline(if (chosen) t.accent.top else OUTLINE, if (chosen) 2 else 1)
            addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(TextView(ctx).apply {
                text = font.title + mark
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                setPadding(ctx.dp(4), ctx.dp(6), 0, 0)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            addView(TextView(ctx).apply {
                text = font.category.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                alpha = 0.7f
                setPadding(ctx.dp(4), 0, 0, ctx.dp(2))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            contentDescription = listOfNotNull(
                font.title, font.category.title,
                "selected".takeIf { chosen },
                when { downloading -> "downloading"; !onPhone -> "download needed"; else -> null },
            ).joinToString(", ")
            setOnClickListener { pickFont(font) }
        }
    }

    /**
     * Draws [samples] in [font]: at once if its typeface is made, else in the default one while it is
     * read from its file off the main thread (a gallery of fonts would otherwise read them all on it).
     */
    private fun showTypeface(font: LegendFont, weight: LegendWeight, samples: List<TextView>) {
        LegendTypefaces.cached(font, weight)?.let { face -> samples.forEach { it.typeface = face }; return }
        val app = ctx.applicationContext
        loader.execute {
            val face = LegendTypefaces.get(app, font, weight)
            main.post { if (!ctx.isDestroyed) samples.forEach { it.typeface = face } }
        }
    }

    private fun pickFont(font: LegendFont) {
        val ticket = picks.pick(font, host.style.legendWeight, host.style)
        whenOnPhone(ticket) { host.update(host.style.copy(font = font)) }
    }

    private fun pickWeight(weight: LegendWeight) {
        val ticket = picks.pick(host.style.font, weight, host.style)
        whenOnPhone(ticket) { host.update(host.style.copy(legendWeight = weight)) }
        // Until a download finishes, the row shows the weight the keys still have.
        showWeights(host.style)
    }

    /**
     * Runs [apply] now when the pick's weight is on the phone, else after it is downloaded, and then
     * only if the pick is still the user's latest (see [FontPicks]); otherwise the files are just kept.
     */
    private fun whenOnPhone(ticket: FontPicks.Ticket, apply: () -> Unit) {
        val font = ticket.font
        if (LegendTypefaces.isOnPhone(ctx, font, ticket.weight)) { apply(); return }
        // A second pick of a font this gallery already waits for takes the first one's place.
        val alreadyWaiting = font in waiting
        waiting[font] = ticket to apply
        if (alreadyWaiting) return
        // Joins a download that is already running, also one a screen before a rotation started.
        FontDownloads.download(ctx, font, ticket.weight) { _ ->
            if (ctx.isDestroyed) return@download
            val (latest, applyLatest) = waiting.remove(font) ?: (ticket to apply)
            if (picks.stillWanted(latest, host.style)) {
                if (LegendTypefaces.isOnPhone(ctx, font, latest.weight)) applyLatest()
                else Toast.makeText(ctx, "Could not download ${font.title}. Check the connection and try again.", Toast.LENGTH_LONG).show()
            }
            render(host.style)
            showWeights(host.style)
        }
        render(host.style)
    }

    private companion object {
        /** A Latin, a Cyrillic and a Hebrew letter: every font must draw all three (#162). */
        val SAMPLE = listOf("A", "Ж", "א")
        /** Reads font files for the cards, one at a time. */
        val loader = Executors.newSingleThreadExecutor { r -> Thread(r, "font-cards").apply { isDaemon = true } }
        val main = Handler(Looper.getMainLooper())
    }
}
