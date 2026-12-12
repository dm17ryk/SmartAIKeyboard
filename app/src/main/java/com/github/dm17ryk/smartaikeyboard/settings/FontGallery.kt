package com.github.dm17ryk.smartaikeyboard.settings

import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeycapDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendTypefaces
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import com.google.android.material.button.MaterialButton
import com.google.android.material.button.MaterialButtonToggleGroup
import java.lang.ref.WeakReference
import java.util.Locale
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

    /** A card's views that change with the chosen font and weight. */
    private class Card(val view: View, val samples: List<TextView>, val name: TextView) {
        /** The weight the samples should show, so a slow read for an older weight is dropped. */
        var weight: LegendWeight? = null
    }

    /** The cards on screen, so a font or weight change updates them instead of building new ones. */
    private val cards = LinkedHashMap<LegendFont, Card>()

    val view: View = ctx.column {
        addView(ctx.note("Fonts with a cloud are downloaded when you tap them. Letters a font does not have are drawn in a matching system font."))
        addView(grid)
        addView(ctx.subheading("Weight"))
        addView(weightRow)
        addView(weightNote)
    }

    /** The look the cards were drawn in. */
    private var drawn: KeyboardStyle? = null

    init {
        // The newest gallery is the one a download that ends reports to (see [downloaded]).
        live = WeakReference(this)
        onStyle(host.style)
    }

    fun onStyle(s: KeyboardStyle) {
        draw(s, marks = false)
        showWeights(s)
    }

    /**
     * Builds the cards again when the keycaps' look changes; for a new font or weight only updates
     * them (25 cards of keycaps take a moment to build). [marks]: update them anyway, for a download's marks.
     */
    private fun draw(s: KeyboardStyle, marks: Boolean) {
        val d = drawn
        if (d == null || s.theme != d.theme || s.shape != d.shape || s.mechanical != d.mechanical ||
            s.cornerRatio != d.cornerRatio || s.depthDp != d.depthDp) {
            render(s)
        } else if (marks || s.font != d.font || s.legendWeight != d.legendWeight) {
            drawn = s
            cards.forEach { (font, card) -> fill(card, font, s) }
        }
    }

    private fun render(s: KeyboardStyle) {
        drawn = s
        cards.clear()
        val fonts = LegendFont.entries.filter { provider || FontDownloads.anyOnPhone(ctx, it) }
        grid.removeAllViews()
        grid.addView(ctx.twoColumns(fonts.map { card(it, s) }))
    }

    private fun showWeights(s: KeyboardStyle) {
        settingWeight = true
        weightButtons.forEach { (w, b) -> b.isEnabled = w in s.font.weights }
        weightButtons[s.legendWeightShown]?.let { weightRow.check(it.id) }
        settingWeight = false
        val missing = LegendWeight.entries.filter { it !in s.font.weights }
        weightNote.text = if (missing.isEmpty()) "" else "${s.font.title} has no ${missing.joinToString(" or ") { it.title.lowercase(Locale.ROOT) }} weight."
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
        val keys = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(ctx.dp(6), ctx.dp(8), ctx.dp(6), ctx.dp(8))
            setBackgroundColor(t.deck)
            // The letters are only a sample: the card's description speaks for them.
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            samples.forEach { addView(it, LinearLayout.LayoutParams(0, ctx.dp(40), 1f).apply { setMargins(ctx.dp(2), 0, ctx.dp(2), 0) }) }
        }
        val name = TextView(ctx).apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setPaddingRelative(ctx.dp(4), ctx.dp(6), 0, 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val view = ctx.column {
            setPadding(ctx.dp(6), ctx.dp(6), ctx.dp(6), ctx.dp(6))
            addView(keys, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            addView(name)
            addView(TextView(ctx).apply {
                text = font.category.title
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                alpha = 0.7f
                setPaddingRelative(ctx.dp(4), 0, 0, ctx.dp(2))
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            })
            setOnClickListener { pickFont(font) }
            // Reachable by keyboard and switch access too, and read out as a button.
            isFocusable = true
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = Button::class.java.name
                }
            }
        }
        val card = Card(view, samples, name)
        cards[font] = card
        fill(card, font, s)
        return view
    }

    /** What changes with the chosen font and weight: the letters' weight, the marks, the outline. */
    private fun fill(card: Card, font: LegendFont, s: KeyboardStyle) {
        showTypeface(card, font, s.legendWeight)
        val onPhone = LegendTypefaces.isOnPhone(ctx, font, s.legendWeight)
        val downloading = FontDownloads.isDownloading(font)
        val mark = when {
            downloading -> "  …"
            !onPhone -> "  ☁"
            else -> ""
        }
        card.name.text = font.title + mark
        val chosen = font == s.font
        card.view.background = ctx.outline(if (chosen) s.theme.accent.top else OUTLINE, if (chosen) 2 else 1)
        // Selection and download state as node properties, so TalkBack reads them as states.
        card.view.isSelected = chosen
        card.view.contentDescription = "${font.title}, ${font.category.title}"
        ViewCompat.setStateDescription(card.view, when { downloading -> "downloading"; !onPhone -> "download needed"; else -> null })
    }

    /**
     * Draws the card's letters in [font]: at once if its typeface is made, else in the default one while
     * it is read from its file off the main thread (a gallery of fonts would otherwise read them all on it).
     */
    private fun showTypeface(card: Card, font: LegendFont, weight: LegendWeight) {
        card.weight = weight
        LegendTypefaces.cached(font, weight)?.let { face -> card.samples.forEach { it.typeface = face }; return }
        val app = ctx.applicationContext
        loader.execute {
            val face = LegendTypefaces.get(app, font, weight)
            main.post { if (!ctx.isDestroyed && card.weight == weight) card.samples.forEach { it.typeface = face } }
        }
    }

    private fun pickFont(font: LegendFont) = whenOnPhone(picks.pick(font, host.style.legendWeight, host.style))

    private fun pickWeight(weight: LegendWeight) {
        whenOnPhone(picks.pick(host.style.font, weight, host.style))
        // Until a download finishes, the row shows the weight the keys still have.
        showWeights(host.style)
    }

    /**
     * Applies the pick now when its weight is on the phone, else after it is downloaded, and then only
     * if it is still the user's latest (see [FontPicks]); otherwise the files are just kept.
     */
    private fun whenOnPhone(ticket: FontPicks.Ticket) {
        val font = ticket.font
        if (LegendTypefaces.isOnPhone(ctx, font, ticket.weight)) { apply(ticket); return }
        if (!provider) {
            // Without the provider a download cannot succeed: say so now, and keep what the keys have.
            Toast.makeText(ctx, "This ${font.title} weight is not on the phone, and downloading fonts needs Google Play services.", Toast.LENGTH_LONG).show()
            return
        }
        // A second pick of a font already downloading takes the first one's place.
        val alreadyWaiting = font in waiting
        waiting[font] = ticket
        // The callback holds no screen: it lasts as long as the download.
        if (!alreadyWaiting) FontDownloads.download(ctx, font, ticket.weight) { downloaded(font) }
        draw(host.style, marks = true)
    }

    /** A pick of a font in a weight; the other of the two is what the keys had when it was made. */
    private fun apply(ticket: FontPicks.Ticket) =
        host.update(host.style.copy(font = ticket.font, legendWeight = ticket.weight))

    private fun downloadEnded(font: LegendFont, ticket: FontPicks.Ticket?) {
        if (ticket != null && picks.stillWanted(ticket, host.style)) {
            if (LegendTypefaces.isOnPhone(ctx, font, ticket.weight)) apply(ticket)
            else Toast.makeText(ctx, "Could not download ${font.title}. Check the connection and try again.", Toast.LENGTH_LONG).show()
        }
        draw(host.style, marks = true)
        showWeights(host.style)
    }

    private companion object {
        /** A Latin, a Cyrillic and a Hebrew letter: every font must draw all three (#162). */
        val SAMPLE = listOf("A", "Ж", "א")
        /** Reads font files for the cards, one at a time. */
        val loader = Executors.newSingleThreadExecutor { r -> Thread(r, "font-cards").apply { isDaemon = true } }
        val main = Handler(Looper.getMainLooper())

        // Kept for the whole process (main thread only), not per gallery: the page is built again on
        // each visit and after a rotation, and a pick made on an earlier copy must still count.
        val picks = FontPicks()
        /** The latest pick waiting for each font's download. */
        val waiting = HashMap<LegendFont, FontPicks.Ticket>()
        /** The newest gallery, held weakly so a running download keeps no screen alive. */
        var live: WeakReference<FontGallery>? = null

        /** A download ended: its pick goes to the newest gallery, if one is still on screen. */
        fun downloaded(font: LegendFont) {
            val ticket = waiting.remove(font)
            live?.get()?.takeIf { !it.ctx.isDestroyed }?.downloadEnded(font, ticket)
        }
    }
}
