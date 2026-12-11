package com.github.dm17ryk.smartaikeyboard.ime

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.translate.Luma
import com.github.dm17ryk.smartaikeyboard.ui.theme.BackdropPhoto
import java.io.IOException
import java.util.concurrent.Executors

/**
 * Picture to art (#217): a see-through screen that only opens the system photo picker for the keyboard,
 * which cannot get an activity's result itself. The picker needs no storage permission and shows only
 * images. The picked picture is read small, turned into brightness and handed to the keyboard through
 * [PictureInbox], in memory; it is never saved, and it never leaves the phone. Then this screen closes,
 * and the app the user was typing in comes back.
 */
class PicturePickActivity : ComponentActivity() {

    private val picker = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> picked(uri) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Rebuilt after Android stopped the app behind the picker: the picker is open, and its result comes here.
        if (savedInstanceState != null) return
        try {
            picker.launch(PickVisualMediaRequest.Builder().setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly).build())
        } catch (e: ActivityNotFoundException) {
            DebugLog.event("picture_art_failed", "error" to e.javaClass.simpleName)
            PictureInbox.cancel()
            finish()
        }
    }

    private fun picked(uri: Uri?) {
        if (uri == null) {
            PictureInbox.cancel()
            finish()
            return
        }
        val app = applicationContext
        worker.execute {
            val luma = read(app, uri)
            runOnUiThread {
                if (luma != null) {
                    PictureInbox.deliver(luma, SystemClock.elapsedRealtime())
                } else {
                    PictureInbox.cancel()
                    Toast.makeText(app, "This picture could not be read.", Toast.LENGTH_SHORT).show()
                }
                finish()
            }
        }
    }

    companion object {
        /**
         * The longest side the picture is read at: 60 columns of Braille are 120 dots wide, so a few hundred
         * pixels are plenty, and a small picture is quick to read and to redraw with every change.
         */
        private const val MAX_SIDE = 480

        private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "picture-art").apply { isDaemon = true } }

        /** The picture at [uri] as brightness, or null when it cannot be read. Slow: off the main thread. */
        private fun read(ctx: Context, uri: Uri): Luma? {
            val bitmap = try {
                BackdropPhoto.decode(ctx, uri, MAX_SIDE)
            } catch (e: IOException) {
                fail(e)
            } catch (e: RuntimeException) { // a damaged or unsupported picture, or no access to it
                fail(e)
            } catch (e: OutOfMemoryError) {
                fail(e)
            } ?: return null
            return try {
                luma(bitmap)
            } finally {
                bitmap.recycle()
            }
        }

        private fun luma(bitmap: Bitmap): Luma? {
            val w = bitmap.width
            val h = bitmap.height
            if (w <= 0 || h <= 0) return null
            val pixels = IntArray(w * h)
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
            return Luma.fromArgb(pixels, w, h)
        }

        /** Notes the kind of error only, never the picture or where it came from. */
        private fun fail(e: Throwable): Bitmap? {
            DebugLog.event("picture_art_failed", "error" to e.javaClass.simpleName)
            return null
        }
    }
}
