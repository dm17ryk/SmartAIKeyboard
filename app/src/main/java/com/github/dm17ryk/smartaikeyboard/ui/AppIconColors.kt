package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.core.graphics.drawable.toBitmap
import com.github.dm17ryk.smartaikeyboard.ui.theme.IconColor

/**
 * The color of an app, from its launcher icon (see [IconColor]), for the pressed-key color (#48).
 * An input method may always see the app it is typing into, so no package query is needed.
 * Each app is looked at once; the answer (or that it has none) is kept.
 */
class AppIconColors(private val context: Context) {
    private val cache = HashMap<String, Int>()

    /** The color of [packageName]'s icon, or null when it has none or cannot be read. */
    fun of(packageName: String?): Int? {
        if (packageName.isNullOrEmpty()) return null
        cache[packageName]?.let { return it.takeIf { c -> c != NONE } }
        val color = read(packageName)
        if (cache.size >= MAX_APPS) cache.clear()
        cache[packageName] = color ?: NONE
        return color
    }

    private fun read(packageName: String): Int? = try {
        val icon = context.packageManager.getApplicationIcon(packageName)
        val bitmap = icon.toBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(SIZE * SIZE)
        bitmap.getPixels(pixels, 0, SIZE, 0, 0, SIZE, SIZE)
        IconColor.dominant(pixels)
    } catch (e: PackageManager.NameNotFoundException) {
        null
    } catch (e: RuntimeException) {
        // An icon that cannot be drawn into a bitmap (e.g. one backed by a hardware bitmap): no app color.
        null
    }

    private companion object {
        /** Small enough to be quick, large enough for the icon's colors. */
        const val SIZE = 48
        const val MAX_APPS = 64
        /** Cached "this app has no color" (a real color always has alpha, so 0 cannot be one). */
        const val NONE = 0
    }
}
