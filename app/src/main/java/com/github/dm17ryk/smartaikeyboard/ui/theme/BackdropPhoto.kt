package com.github.dm17ryk.smartaikeyboard.ui.theme

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import java.io.File
import java.io.IOException

/**
 * The user's own photo behind the keys (#163). The picked picture is copied once into the app's
 * private files, upright and no larger than the keyboard can use, so the keyboard never needs access
 * to the gallery. The folder is left out of Android backup and device transfer (see backup_rules.xml).
 */
object BackdropPhoto {
    /** The folder under the app's files that holds the photo. */
    const val DIR = "backdrop"
    private const val NAME = "photo.jpg"
    /** The longest side kept: more than a keyboard's width on any phone, still a small file. */
    private const val MAX_SIDE = 1600
    private const val JPEG_QUALITY = 90

    fun file(ctx: Context): File = File(File(ctx.filesDir, DIR), NAME)

    fun exists(ctx: Context): Boolean = file(ctx).isFile

    /** A key that changes whenever a new photo is saved, for caches of drawn pictures. */
    fun version(ctx: Context): Long = file(ctx).let { if (it.isFile) it.lastModified() xor it.length() else 0L }

    /** A photo put in place: its average color and its revision (see [KeyboardStyle.photoRev]). */
    class Saved(val tint: Int, val rev: Long)

    /**
     * Copies the picture at [uri] into the private folder, or returns null if it cannot be read or
     * does not fit in memory. Slow: call off the main thread.
     */
    fun save(ctx: Context, uri: Uri): Saved? = try {
        copy(ctx, uri)
    } catch (e: OutOfMemoryError) {
        // A huge picture must not take the app (and the keyboard in it) down: it is just not used.
        DebugLog.event("backdrop_photo_failed", "error" to e.javaClass.simpleName)
        File(file(ctx).parentFile, "$NAME.part").delete()
        null
    }

    private fun copy(ctx: Context, uri: Uri): Saved? {
        val bitmap = try {
            decode(ctx, uri)
        } catch (e: IOException) {
            DebugLog.event("backdrop_photo_failed", "error" to e.javaClass.simpleName); null
        } catch (e: RuntimeException) { // a damaged or unsupported picture
            DebugLog.event("backdrop_photo_failed", "error" to e.javaClass.simpleName); null
        } ?: return null
        val target = file(ctx)
        target.parentFile?.mkdirs()
        val part = File(target.parentFile, "$NAME.part")
        val written = try {
            part.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, it) }
        } catch (e: IOException) {
            DebugLog.event("backdrop_photo_failed", "error" to e.javaClass.simpleName); false
        }
        // Written whole first, then put in place: the keyboard never reads half a photo.
        if (!written || !part.renameTo(target)) {
            part.delete()
            return null
        }
        val small = Bitmap.createScaledBitmap(bitmap, 48, 48, true)
        val pixels = IntArray(48 * 48).also { small.getPixels(it, 0, 48, 0, 0, 48, 48) }
        // The clock tells photos apart even when two have the same colors, size and frame.
        return Saved(PhotoEffects.mean(pixels), System.currentTimeMillis())
    }

    /** The saved photo, at about [maxSide] pixels on its longest side, or null if there is none. */
    fun load(ctx: Context, maxSide: Int): Bitmap? {
        val f = file(ctx)
        if (!f.isFile) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, bounds)
        val opts = BitmapFactory.Options().apply { inSampleSize = PhotoEffects.sampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
        return BitmapFactory.decodeFile(f.path, opts)
    }

    /** Deletes the photo. */
    fun delete(ctx: Context) {
        file(ctx).delete()
    }

    /**
     * The picture at [uri], upright and no larger than [maxSide] on its longest side, in a software bitmap
     * (its pixels can be read). Slow: call off the main thread. Also used by Picture to art (#217).
     */
    fun decode(ctx: Context, uri: Uri, maxSide: Int = MAX_SIDE): Bitmap? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            // ImageDecoder turns the picture upright by itself and scales while it decodes.
            val source = ImageDecoder.createSource(ctx.contentResolver, uri)
            return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val (w, h) = PhotoEffects.fitWithin(info.size.width, info.size.height, maxSide)
                decoder.setTargetSize(w, h)
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val resolver = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        // A bounds-only decode always returns null: what counts is that the picture opened and the
        // options got its size.
        val opened = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds); true } ?: false
        if (!opened || bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val opts = BitmapFactory.Options().apply { inSampleSize = PhotoEffects.sampleSize(bounds.outWidth, bounds.outHeight, maxSide) }
        val raw = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) } ?: return null
        val exif = resolver.openInputStream(uri)?.use {
            ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL
        // The saved copy has no EXIF: turn (and mirror) it upright now, or it stays wrong for good.
        val upright = PhotoEffects.Upright.of(exif)
        val turned = if (upright == PhotoEffects.Upright.NONE) raw else {
            val m = Matrix().apply {
                postRotate(upright.degrees.toFloat())
                if (upright.mirror) postScale(-1f, 1f)
            }
            Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also { if (it !== raw) raw.recycle() }
        }
        // The sample size only halves and never goes under maxSide (a 3199 px photo is read whole at 1600):
        // bring it down to maxSide as Android 9+ does while decoding.
        val (w, h) = PhotoEffects.fitWithin(turned.width, turned.height, maxSide)
        if (w == turned.width && h == turned.height) return turned
        return Bitmap.createScaledBitmap(turned, w, h, true).also { if (it !== turned) turned.recycle() }
    }
}
