package com.github.dm17ryk.smartaikeyboard.llm.download

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.test.core.app.ApplicationProvider
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HttpResponse
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem.State
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.ByteArrayInputStream

/**
 * The download service at Android 15's time limit for data sync services (#327): it stops at once (or
 * the app is killed), the downloads go back to the queue with their part files, and a notice says how
 * to go on; starting it again clears the notice.
 */
@RunWith(RobolectricTestRunner::class)
class DownloadServiceTest {
    @get:Rule val folder = TemporaryFolder()

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val pending = ArrayList<Runnable>()
    private val queue by lazy {
        DownloadQueue(
            store = object : QueueStore {
                override fun load() = emptyList<DownloadItem>()
                override fun save(items: List<DownloadItem>) = Unit
            },
            dir = folder.root,
            engine = DownloadRun({ HttpResponse(200, emptyMap(), ByteArrayInputStream(ByteArray(SIZE))) }, { 0L }, { NetworkRule.Decision.GO }, { 100L shl 30 }),
            finish = { _, _ -> DownloadQueue.Finished.Listed("M") },
            decide = { NetworkRule.Decision.GO },
            execute = { pending += it },
            clock = { 1L },
        ).also { ModelDownloads.queueForTests = it }
    }

    @After
    fun tearDown() {
        ModelDownloads.queueForTests = null
    }

    private fun notices() = shadowOf(context.getSystemService(NotificationManager::class.java))

    @Test
    fun `at the time limit the service stops itself and the download waits in the queue`() {
        val id = queue.add(DownloadQueue.Request("M", "m.gguf", "https://example.com/m.gguf", SIZE.toLong()))!!.id
        val controller = Robolectric.buildService(DownloadService::class.java).create().startCommand(0, 1)
        val service = controller.get()

        service.onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)

        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(shadowOf(service).isForegroundStopped)
        assertTrue(queue.held)
        pending.removeAt(0).run() // the transfer stops between blocks
        assertEquals(State.QUEUED, queue.item(id)!!.state)
        assertTrue(pending.isEmpty())
        assertNotNull(notices().getNotification(DownloadService.HELD_NOTIFICATION_ID))
    }

    @Test
    fun `the older timeout is handled the same way`() {
        queue.add(DownloadQueue.Request("M", "m.gguf", "https://example.com/m.gguf", SIZE.toLong()))
        val service = Robolectric.buildService(DownloadService::class.java).create().startCommand(0, 1).get()
        service.onTimeout(1)
        assertTrue(shadowOf(service).isStoppedBySelf)
        assertTrue(queue.held)
    }

    @Test
    fun `the user going on releases the downloads and clears the notice`() {
        queue.add(DownloadQueue.Request("M", "m.gguf", "https://example.com/m.gguf", SIZE.toLong()))
        Robolectric.buildService(DownloadService::class.java).create().startCommand(0, 1).get().onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        pending.removeAt(0).run() // stopped by the hold: back in the queue

        ModelDownloads.goOnIfHeld(context) // Downloads or Models opened
        assertTrue(!queue.held)
        assertEquals(1, pending.size) // started again
        Robolectric.buildService(DownloadService::class.java).create().startCommand(0, 2)
        assertNull(notices().getNotification(DownloadService.HELD_NOTIFICATION_ID))
    }

    private companion object {
        const val SIZE = 1_000
    }
}
