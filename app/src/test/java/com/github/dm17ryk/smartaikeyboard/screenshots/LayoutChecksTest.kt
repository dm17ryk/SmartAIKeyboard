package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.text.TextUtils
import android.view.View
import android.view.View.MeasureSpec
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The layout checks find what they are meant to find, so a passing screenshot test means something. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real text widths
@Config(qualifiers = "w400dp-h800dp-mdpi")
class LayoutChecksTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun layOut(view: View, width: Int, height: Int) {
        view.measure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY))
        view.layout(0, 0, width, height)
    }

    @Test
    fun aChildSticksOutOfItsParent() {
        val parent = FrameLayout(context)
        parent.addView(View(context), FrameLayout.LayoutParams(150, 50))
        layOut(parent, 100, 100)
        assertEquals(1, LayoutChecks.clipped(parent).size)
    }

    @Test
    fun aChildInsideIsFine() {
        val parent = FrameLayout(context)
        parent.addView(View(context), FrameLayout.LayoutParams(80, 50))
        layOut(parent, 100, 100)
        assertEquals(emptyList<String>(), LayoutChecks.clipped(parent))
    }

    @Test
    fun aLabelWiderThanItsView() = Robolectric.buildActivity(Activity::class.java).use { controller ->
        val window = controller.setup().get()
        val screen = FrameLayout(window)
        val label = TextView(window).apply { text = "a label far too long for its view"; setSingleLine() }
        screen.addView(label, FrameLayout.LayoutParams(40, 40))
        window.setContentView(screen)
        idle()
        assertTrue(LayoutChecks.texts(screen).single().startsWith("text cut at the side"))
    }

    @Test
    fun aLabelCutShortOnPurposeIsFine() = Robolectric.buildActivity(Activity::class.java).use { controller ->
        val window = controller.setup().get()
        val screen = FrameLayout(window)
        val label = TextView(window).apply { text = "a label far too long for its view"; setSingleLine(); ellipsize = TextUtils.TruncateAt.END }
        screen.addView(label, FrameLayout.LayoutParams(40, 40))
        window.setContentView(screen)
        idle()
        assertEquals(emptyList<String>(), LayoutChecks.texts(screen))
    }

    @Test
    fun keysTooSmall() {
        val container = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val row = LinearLayout(context)
        row.addView(View(context), LinearLayout.LayoutParams(20, 20)) // 20dp at mdpi: too narrow and too short
        container.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 20))
        layOut(container, 400, 100)
        val problems = LayoutChecks.keys(container, density = 1f)
        assertTrue(problems.toString(), problems.any { "tall" in it } && problems.any { "wide" in it })
    }
}
