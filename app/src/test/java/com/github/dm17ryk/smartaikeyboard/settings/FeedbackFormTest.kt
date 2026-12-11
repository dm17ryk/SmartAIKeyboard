package com.github.dm17ryk.smartaikeyboard.settings

import android.view.inputmethod.EditorInfo
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackDevice
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackKind
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackPayload
import com.github.dm17ryk.smartaikeyboard.ime.Incognito
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The feedback form (#278): where its rows lead, what it sends, and that its fields are never learned from. */
class FeedbackFormTest {
    private val device = FeedbackDevice("1.4.0 (build 10400)", "samsung SM-S938B", "16 (API 36)")

    @After
    fun resetDraft() {
        FeedbackDraft.clearMessage()
        FeedbackDraft.startWith(FeedbackKind.BUG)
    }

    @Test
    fun `with a relay the rows open the form, without one GitHub as before`() {
        assertEquals(FeedbackTarget.FORM, FeedbackTarget.of(relayAvailable = true))
        assertEquals(FeedbackTarget.GITHUB, FeedbackTarget.of(relayAvailable = false))
    }

    @Test
    fun `the form opens from Help and feedback, not from the home list`() {
        assertEquals(SettingsPage.HELP, SettingsPage.FEEDBACK.parent)
        assertFalse(SettingsPage.FEEDBACK in SettingsPage.home)
        assertEquals(SettingsPage.FEEDBACK, SettingsPage.byName("FEEDBACK"))
    }

    @Test
    fun `Back from the form returns to the page it was opened from`() {
        assertEquals(SettingsPage.HELP, backFrom(SettingsPage.FEEDBACK, stepFromHome = false, feedbackFrom = SettingsPage.HELP))
        assertEquals(SettingsPage.HELP, backFrom(SettingsPage.FEEDBACK, stepFromHome = false, feedbackFrom = null))
        assertEquals(SettingsPage.HELP_US, backFrom(SettingsPage.FEEDBACK, stepFromHome = true, feedbackFrom = SettingsPage.HELP_US))
        assertEquals(SettingsPage.HELP_US, backFrom(SettingsPage.FEEDBACK, stepFromHome = false, feedbackFrom = SettingsPage.HELP_US))
        // The first-run step itself is unchanged.
        assertNull(backFrom(SettingsPage.HELP_US, stepFromHome = true, feedbackFrom = null))
        assertEquals(SettingsPage.HELP, backFrom(SettingsPage.HELP_US, stepFromHome = false, feedbackFrom = null))
        assertNull(backFrom(SettingsPage.THEMES, stepFromHome = false, feedbackFrom = null))
    }

    @Test
    fun `the row tapped preselects the kind and clears an old result, keeping what was typed`() {
        FeedbackDraft.title = "half written"
        FeedbackDraft.result = "Thank you!" to "sent"
        FeedbackDraft.startWith(FeedbackKind.QUESTION)
        assertEquals(FeedbackKind.QUESTION, FeedbackDraft.kind)
        assertNull(FeedbackDraft.result)
        assertEquals("half written", FeedbackDraft.title)
    }

    @Test
    fun `a bug adds the phone details by default, and not when switched off`() {
        assertTrue(FeedbackDraft.addDevice)
        val on = FeedbackDraft.message(FeedbackKind.BUG, "t", "x", "", addDevice = true, device = device)
        assertEquals(device, on.device)
        val off = FeedbackDraft.message(FeedbackKind.BUG, "t", "x", "", addDevice = false, device = device)
        assertNull(off.device)
        assertFalse(FeedbackPayload.json(off, "abcdefgh")!!.contains("device"))
    }

    @Test
    fun `other kinds never add the phone details`() {
        listOf(FeedbackKind.FEATURE, FeedbackKind.IDEA, FeedbackKind.QUESTION).forEach { kind ->
            assertNull(FeedbackDraft.message(kind, "t", "x", "", addDevice = true, device = device).device)
        }
    }

    @Test
    fun `an empty contact is none`() {
        assertNull(FeedbackDraft.message(FeedbackKind.IDEA, "t", "x", "  ", addDevice = true, device = device).contact)
        assertEquals("@me", FeedbackDraft.message(FeedbackKind.IDEA, "t", "x", "@me", addDevice = true, device = device).contact)
    }

    @Test
    fun `after a send the form is empty again, with the switch back on`() {
        FeedbackDraft.title = "t"
        FeedbackDraft.text = "x"
        FeedbackDraft.contact = "c"
        FeedbackDraft.addDevice = false
        FeedbackDraft.clearMessage()
        assertEquals("", FeedbackDraft.title)
        assertEquals("", FeedbackDraft.text)
        assertEquals("", FeedbackDraft.contact)
        assertTrue(FeedbackDraft.addDevice)
    }

    @Test
    fun `the form's fields are never learned from, so Typegrain also pauses its debug log there`() {
        assertTrue(FEEDBACK_FIELD_IME_OPTIONS and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0)
        assertFalse(Incognito.learningAllowed(correctionEnabled = true, learnFromTyping = true, imeOptions = FEEDBACK_FIELD_IME_OPTIONS, incognito = false))
        val withAction = FEEDBACK_FIELD_IME_OPTIONS or EditorInfo.IME_ACTION_NEXT
        assertFalse(Incognito.learningAllowed(correctionEnabled = true, learnFromTyping = true, imeOptions = withAction, incognito = false))
    }
}
