package com.github.dm17ryk.smartaikeyboard.ime

import com.github.dm17ryk.smartaikeyboard.translate.Luma

/**
 * Hands a picked picture from [PicturePickActivity] to the keyboard (#217). A keyboard cannot get an
 * activity's result itself, and both run in the app's one process, so the picture waits here, in memory
 * only, until the keyboard opens again in the app it was asked for. It is never written anywhere, and only
 * its brightness is kept (a few hundred pixels a side). Used on the main thread only.
 */
object PictureInbox {
    /** A picture not taken by then is dropped: the user has moved on. */
    const val MAX_AGE_MS = 2 * 60_000L

    /**
     * The app the picture is for, set when the keyboard asks for a picture. Null: any app, as after Android
     * stopped the app (keyboard included) behind the picker and started it again for the picker's result.
     */
    private var forApp: String? = null
    private var picture: Luma? = null
    private var deliveredAt = 0L

    /** The keyboard opens the picker for [app]: a picture delivered from now on is for it. */
    fun expect(app: String?) {
        forApp = app
        picture = null
    }

    /** The picker gave [luma]. Only the keyboard opens the picker, so it is the picture the keyboard asked for. */
    fun deliver(luma: Luma, now: Long) {
        picture = luma
        deliveredAt = now
    }

    /** The picker was closed without a picture, or the picture could not be read. */
    fun cancel() {
        forApp = null
        picture = null
    }

    /**
     * The picture waiting for [app], once: null when there is none, or it is for another app (it keeps
     * waiting), or it is older than [MAX_AGE_MS] (it is dropped).
     */
    fun take(app: String?, now: Long): Luma? {
        val waiting = picture ?: return null
        if (now - deliveredAt > MAX_AGE_MS || now < deliveredAt) {
            cancel()
            return null
        }
        if (forApp != null && forApp != app) return null
        cancel()
        return waiting
    }
}
