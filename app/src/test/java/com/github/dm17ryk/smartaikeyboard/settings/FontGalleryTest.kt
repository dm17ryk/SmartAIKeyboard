package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.content.Intent
import android.graphics.Typeface
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.screenshots.descendants
import com.github.dm17ryk.smartaikeyboard.screenshots.idle
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardStyle
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendTypefaces
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/**
 * The font gallery's cards each show their own font as the page opens (#324), without a tap: system
 * fonts at once, cloud fonts once their preview is there, with a placeholder until then.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FontGalleryTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val weight = KeyboardStyle().legendWeight

    /** The previews the gallery asked for, in order, each with the way to hand it over. */
    private val asked = mutableListOf<Pair<LegendFont, (Typeface?) -> Unit>>()

    @Before
    fun setUp() {
        FontPreviews.reset()
        // As on a phone with Play services: every font has a card.
        FontDownloads.providerForTests = true
        FontPreviews.source = FontPreviews.Source { _, font, _, done -> asked += font to done }
    }

    @After
    fun tearDown() {
        FontDownloads.providerForTests = null
        FontPreviews.reset()
    }

    @Test
    fun `every system font card draws its own font as the page opens`() = onKeysPage { page ->
        LegendFont.entries.filter { !it.downloadable }.forEach { font ->
            val keys = keys(page, font)
            assertEquals(font.title, SAMPLE, keys.map { it.text.toString() })
            keys.forEach { assertSame(font.title, LegendTypefaces.get(app, font, weight), it.typeface) }
        }
    }

    @Test
    fun `every cloud font asks for its preview without a tap, and shows a placeholder until then`() = onKeysPage { page ->
        val cloud = LegendFont.entries.filter { it.downloadable }
        assertEquals(cloud, asked.map { it.first })
        cloud.forEach { assertEquals(it.title, listOf("", "…", ""), keys(page, it).map { k -> k.text.toString() }) }
    }

    @Test
    fun `a cloud font's card draws its preview once it is there, and the keyboard does not`() = onKeysPage { page ->
        val preview = Typeface.create(Typeface.SERIF, Typeface.ITALIC)
        asked.first { it.first == LegendFont.RUBIK }.second(preview)
        idle()
        val keys = keys(page, LegendFont.RUBIK)
        assertEquals(SAMPLE, keys.map { it.text.toString() })
        keys.forEach { assertSame(preview, it.typeface) }
        // The keyboard draws a font only from its download.
        assertNull(LegendTypefaces.cached(LegendFont.RUBIK, weight))
        // The others still wait for theirs.
        assertEquals(listOf("", "…", ""), keys(page, LegendFont.NUNITO).map { it.text.toString() })
    }

    @Test
    fun `a preview that cannot be had shows the cloud placeholder, not another font`() = onKeysPage { page ->
        asked.first { it.first == LegendFont.HEEBO }.second(null)
        idle()
        assertEquals(listOf("", "☁", ""), keys(page, LegendFont.HEEBO).map { it.text.toString() })
    }

    @Test
    fun `a weight change asks for the previews in that weight`() = onKeysPage { page ->
        asked.clear()
        page.withText(LegendWeight.BOLD.title).performClick()
        idle()
        val boldOnly = asked.map { it.first }
        assertEquals(LegendFont.entries.filter { it.downloadable && it.nearest(LegendWeight.BOLD) != it.nearest(weight) }, boldOnly)
    }

    /** Opens Keys & look and runs [check] on its page, with the activity still alive. */
    private fun onKeysPage(check: (View) -> Unit) {
        val intent = Intent(app, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsPage.KEYS.name)
        Robolectric.buildActivity(SettingsActivity::class.java, intent).use { controller ->
            val activity = controller.setup().get()
            check(activity.window.decorView)
        }
    }

    /** The three sample keys of [font]'s card. */
    private fun keys(page: View, font: LegendFont): List<TextView> {
        val card = descendants(page).first { it.contentDescription == "${font.title}, ${font.category.title}" } as ViewGroup
        val row = card.getChildAt(0) as ViewGroup
        return (0 until row.childCount).map { row.getChildAt(it) as TextView }
    }

    private fun View.withText(text: String): View =
        descendants(this).first { it is TextView && it.text == text }

    private companion object {
        val SAMPLE = listOf("A", "Ж", "א")
    }
}
