package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.feedback.CrashRelay
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackKind
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackOutbox
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackPayload
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackResult
import com.github.dm17ryk.smartaikeyboard.screenshots.descendants
import com.github.dm17ryk.smartaikeyboard.screenshots.idleUntil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * A message that expired unsent while the form was closed (#278): the next opening of the form says
 * that one message was deleted, and never shows what it said.
 */
@RunWith(RobolectricTestRunner::class)
class FeedbackExpiredNoticeTest {

    @Before
    fun relay() {
        // The form exists only with a relay; this address never resolves, so nothing can be sent.
        CrashRelay.urlForTests = "https://crash-relay.invalid/v1/crash"
    }

    @After
    fun clear() {
        CrashRelay.urlForTests = null
        FeedbackDraft.startWith(FeedbackKind.BUG)
    }

    @Test
    fun `the next opening of the form says a message expired, without its text`() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        FirstRunHelp.step(app).markShown()
        // Sent first 31 days ago, with no connection then: it has waited too long.
        val longAgo = System.currentTimeMillis() - (FeedbackOutbox.EXPIRY_DAYS + 1) * FeedbackOutbox.DAY_MS
        FeedbackOutbox(File(app.filesDir, FeedbackOutbox.DIR), { FeedbackResult.Failed("offline") }) { longAgo }
            .submit(FeedbackKind.BUG, "Secret title", FeedbackPayload.newMessageId(), "{\"text\":\"secret text\"}")

        FeedbackDraft.startWith(FeedbackKind.BUG)
        val intent = Intent(app, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsPage.FEEDBACK.name)
        Robolectric.buildActivity(SettingsActivity::class.java, intent).use { controller ->
            val activity = controller.setup().get()
            val notice = app.resources.getQuantityString(com.github.dm17ryk.smartaikeyboard.R.plurals.feedback_expired_notice, 1, 1)
            fun shown() = descendants(activity.window.decorView).filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() }.toList()
            idleUntil("the expired notice") { notice in shown() }
            assertTrue(shown().none { it.contains("Secret") || it.contains("secret") })
        }
        assertEquals(1, FeedbackDraft.expired)
        // Said once: the message and its count are gone from the phone.
        assertTrue(File(app.filesDir, FeedbackOutbox.DIR).listFiles().orEmpty().none { it.isFile })
    }
}
