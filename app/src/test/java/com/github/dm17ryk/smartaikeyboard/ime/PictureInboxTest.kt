package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.translate.Luma
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

class PictureInboxTest {

    private val picture = Luma(1, 1, floatArrayOf(0.5f))

    @After
    fun clear() = PictureInbox.cancel()

    @Test
    fun `the picture goes to the app it was asked for, once`() {
        PictureInbox.expect("com.whatsapp")
        PictureInbox.deliver(picture, now = 1_000)
        assertNull(PictureInbox.take("com.android.documentsui", now = 2_000))
        assertSame(picture, PictureInbox.take("com.whatsapp", now = 3_000))
        assertNull(PictureInbox.take("com.whatsapp", now = 4_000))
    }

    @Test
    fun `after the app was started again for the picker's result, the picture goes to the next field`() {
        // A new process: expect() was called in the old one.
        PictureInbox.deliver(picture, now = 1_000)
        assertSame(picture, PictureInbox.take("com.whatsapp", now = 1_000))
    }

    @Test
    fun `a picture not taken in time is dropped`() {
        PictureInbox.expect("com.whatsapp")
        PictureInbox.deliver(picture, now = 1_000)
        assertNull(PictureInbox.take("com.whatsapp", now = 1_000 + PictureInbox.MAX_AGE_MS + 1))
        assertNull(PictureInbox.take("com.whatsapp", now = 1_000))
    }

    @Test
    fun `a cancelled pick leaves nothing behind`() {
        PictureInbox.expect("com.whatsapp")
        PictureInbox.deliver(picture, now = 1_000)
        PictureInbox.cancel()
        assertNull(PictureInbox.take("com.whatsapp", now = 1_000))
    }

    @Test
    fun `a new pick drops a picture not taken yet`() {
        PictureInbox.expect("com.whatsapp")
        PictureInbox.deliver(picture, now = 1_000)
        PictureInbox.expect("com.whatsapp")
        assertNull(PictureInbox.take("com.whatsapp", now = 1_000))
    }

    @Test
    fun `with no app known the picture goes to the next field`() {
        PictureInbox.expect(null)
        PictureInbox.deliver(picture, now = 1_000)
        assertSame(picture, PictureInbox.take("org.telegram", now = 1_000))
    }
}
