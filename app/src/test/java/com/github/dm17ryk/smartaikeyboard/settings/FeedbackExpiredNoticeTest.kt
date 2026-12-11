package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.content.Intent
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.feedback.CrashRelay
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackKind
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackOutbox
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackPayload
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackRelay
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
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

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

    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val outboxDir get() = File(app.filesDir, FeedbackOutbox.DIR)
    private val notice get() = app.resources.getQuantityString(com.github.dm17ryk.smartaikeyboard.R.plurals.feedback_expired_notice, 1, 1)

    /** A message first sent 31 days ago, with no connection then: it has waited too long. */
    private fun plantExpired() {
        FirstRunHelp.step(app).markShown()
        val longAgo = System.currentTimeMillis() - (FeedbackOutbox.EXPIRY_DAYS + 1) * FeedbackOutbox.DAY_MS
        FeedbackOutbox(outboxDir, { FeedbackResult.Failed("offline") }) { longAgo }
            .submit(FeedbackKind.BUG, "Secret title", FeedbackPayload.newMessageId(), "{\"text\":\"secret text\"}")
        FeedbackDraft.startWith(FeedbackKind.BUG)
    }

    private fun formIntent() = Intent(app, SettingsActivity::class.java).putExtra(SettingsActivity.EXTRA_PAGE, SettingsPage.FEEDBACK.name)

    private fun shown(activity: SettingsActivity) =
        descendants(activity.window.decorView).filterIsInstance<TextView>().filter { it.isShown }.map { it.text.toString() }.toList()

    /** Said once: the message and its count are gone from the phone (the acknowledgement runs on the sending thread). */
    private fun assertCountForgotten() {
        idleUntil("the count forgotten") { outboxDir.listFiles().orEmpty().none { it.isFile } }
        assertEquals(1, FeedbackDraft.expired)
    }

    @Test
    fun `the next opening of the form says a message expired, without its text`() {
        plantExpired()
        Robolectric.buildActivity(SettingsActivity::class.java, formIntent()).use { controller ->
            val activity = controller.setup().get()
            idleUntil("the expired notice") { notice in shown(activity) }
            assertTrue(shown(activity).none { it.contains("Secret") || it.contains("secret") })
            assertCountForgotten()
        }
    }

    @Test
    fun `the phone turning before the count arrives does not use up the notice`() {
        plantExpired()
        // Hold the sending thread so the first page's count arrives only after the phone has turned.
        val gate = CountDownLatch(1)
        FeedbackRelay.pending(app) { gate.await(30, TimeUnit.SECONDS) }
        try {
            Robolectric.buildActivity(SettingsActivity::class.java, formIntent()).use { controller ->
                controller.setup()
                controller.recreate() // the phone turns: a new page replaces the first one
                gate.countDown()
                val activity = controller.get()
                idleUntil("the expired notice on the turned page") { notice in shown(activity) }
                assertCountForgotten()
            }
        } finally {
            gate.countDown()
        }
    }
}
