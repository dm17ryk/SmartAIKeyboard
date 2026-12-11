package com.github.dm17ryk.smartaikeyboard.ime

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import com.github.dm17ryk.smartaikeyboard.translate.DrawMe
import com.github.dm17ryk.smartaikeyboard.translate.Luma

/**
 * "Draw me a rose" (#217): an emoji drawn large with the phone's own emoji font, on a transparent bitmap,
 * as a picture for PictureArt (see DrawMe.emojiPicture). Offline, and the same every time on one phone.
 */
object EmojiPicture {
    /** The bitmap's side: 60 Braille columns are 120 dots wide, so this is plenty. */
    private const val SIDE = 256
    /** How much of the bitmap the emoji fills: font bounds are approximate, so it keeps a margin. */
    private const val FILL = 0.8f

    /** [emoji] as a picture, or null when the phone's font has no picture for it. Quick: a few milliseconds. */
    fun draw(emoji: String): Luma? {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK // only text drawn without a color emoji glyph uses it
            textSize = SIDE * FILL
        }
        if (!paint.hasGlyph(emoji)) return null
        val bounds = Rect()
        paint.getTextBounds(emoji, 0, emoji.length, bounds)
        if (bounds.width() <= 0 || bounds.height() <= 0) return null
        paint.textSize *= minOf(SIDE * FILL / bounds.width(), SIDE * FILL / bounds.height())
        paint.getTextBounds(emoji, 0, emoji.length, bounds)
        val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        return try {
            Canvas(bitmap).drawText(
                emoji,
                (SIDE - bounds.width()) / 2f - bounds.left,
                (SIDE - bounds.height()) / 2f - bounds.top,
                paint,
            )
            bitmap.toLuma()?.let { DrawMe.emojiPicture(it) }
        } finally {
            bitmap.recycle()
        }
    }
}
