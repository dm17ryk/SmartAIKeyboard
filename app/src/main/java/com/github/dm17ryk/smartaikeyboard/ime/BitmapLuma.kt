package com.github.dm17ryk.smartaikeyboard.ime

import android.graphics.Bitmap
import com.github.dm17ryk.smartaikeyboard.translate.Luma

/**
 * A bitmap's brightness and opacity for PictureArt (#217): a picked photo (PicturePickActivity) or a drawn
 * emoji (EmojiPicture). Null for an empty bitmap.
 */
fun Bitmap.toLuma(): Luma? {
    val w = width
    val h = height
    if (w <= 0 || h <= 0) return null
    val pixels = IntArray(w * h)
    getPixels(pixels, 0, w, 0, 0, w, h)
    return Luma.fromArgb(pixels, w, h)
}
