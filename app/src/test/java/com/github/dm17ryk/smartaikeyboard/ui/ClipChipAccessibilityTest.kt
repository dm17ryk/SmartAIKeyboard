package com.github.dm17ryk.smartaikeyboard.ui

import android.view.View
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.screenshots.descendants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The toolbar's clipboard chip keeps the copied text away from accessibility services (#187), as the
 * clipboard cards do (#156): its description gives only the length, and the label it shows reaches
 * accessibility tools (screen readers) alone on Android 14 and later, and no service before.
 */
@RunWith(RobolectricTestRunner::class)
class ClipChipAccessibilityTest {

    @Test
    @Config(sdk = [33])
    fun beforeAndroid14TheLabelReachesNoService() {
        val toolbar = shownToolbar()
        val chip = chip(toolbar)
        assertEquals(DESCRIPTION, chip.contentDescription)

        val info = chip.createAccessibilityNodeInfo()
        assertNull("the node carries the copied text", info.text)
        assertEquals("the node can be read by character or word", 0, info.movementGranularities)
        assertFalse(AccessibilityAction.ACTION_NEXT_AT_MOVEMENT_GRANULARITY in info.actionList)
        assertFalse(AccessibilityAction.ACTION_PREVIOUS_AT_MOVEMENT_GRANULARITY in info.actionList)
        assertStillUsable(toolbar, chip)

        val event = AccessibilityEvent(AccessibilityEvent.TYPE_VIEW_CLICKED)
        chip.onInitializeAccessibilityEvent(event)
        chip.dispatchPopulateAccessibilityEvent(event)
        assertFalse("the click event carries the copied text", event.text.any { LABEL in it.toString() })
        assertNull(event.beforeText)
    }

    @Test
    fun fromAndroid14TheChipReachesOnlyAccessibilityTools() {
        val toolbar = shownToolbar()
        val chip = chip(toolbar)
        assertEquals(DESCRIPTION, chip.contentDescription)
        assertTrue("the chip is not marked sensitive", chip.isAccessibilityDataSensitive)

        // Screen readers and other accessibility tools still see the label, and speak the description.
        val info = chip.createAccessibilityNodeInfo()
        assertEquals(LABEL, info.text?.toString())
        assertStillUsable(toolbar, chip)
    }

    @Test
    fun aHiddenChipSaysNothing() {
        val toolbar = shownToolbar()
        val chip = chip(toolbar)
        toolbar.showClip(null, null)
        assertEquals("", chip.text.toString())
        assertNull(chip.contentDescription)
        assertEquals(View.INVISIBLE, chip.visibility)
    }

    /** The chip stays in the tree, and a screen reader's double-tap (a click action) still pastes. */
    private fun assertStillUsable(toolbar: ToolbarView, chip: TextView) {
        assertTrue("the chip is out of the tree", chip.isImportantForAccessibility)
        assertEquals(View.VISIBLE, chip.visibility)
        var pasted = false
        toolbar.onPasteClip = { pasted = true }
        assertTrue(chip.performAccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, null))
        assertTrue("a click action does not paste", pasted)
    }

    private fun shownToolbar(): ToolbarView =
        ToolbarView(ApplicationProvider.getApplicationContext()).apply { showClip(LABEL, DESCRIPTION) }

    private fun chip(toolbar: ToolbarView): TextView =
        descendants(toolbar).filterIsInstance<TextView>().single { it.text.toString() == LABEL }

    private companion object {
        /** Neutral words, never a real copy. */
        const val LABEL = "blue kettle"
        const val DESCRIPTION = "Paste the newest copy, 11 characters"
    }
}
