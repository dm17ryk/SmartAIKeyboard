package com.github.dm17ryk.smartaikeyboard.ui

import android.content.Context
import android.graphics.Rect
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowInsets
import android.view.WindowManager
import androidx.annotation.RequiresApi

/**
 * The area the keyboard's window spans (#263): the display it is on, less its navigation bar and
 * cutout. The keyboard fits its rows to this height ([KeyboardSize.windowFit]), and the photo frame
 * in the settings measures the keys with it, so the two agree.
 *
 * Not a context's own display metrics: those of an activity in split screen are its half of the
 * screen, while the input method's window still spans the whole display (the system attaches the
 * keyboard to the app's window only for a full-screen app). Both sides ask here with their own
 * context, and get the display's area either way.
 */
object KeyboardWindow {

    /**
     * A width and a height in px, and the navigation bar's height at the display's bottom edge, where the
     * keyboard keeps room for it under its keys; null where it is not known (before Android 11): a
     * caller then takes its own window's.
     */
    data class Area(val widthPx: Int, val heightPx: Int, val navBottomPx: Int? = null)

    /** The area for [context]: an activity, or the input method service. */
    fun area(context: Context): Area = largestWindow(context) ?: displayArea(context)

    /**
     * Android 11 and later: the largest window on the display (the whole display area, also in split
     * screen), less the navigation bar and cutout it would have.
     */
    private fun largestWindow(context: Context): Area? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        // A context that is not tied to a display (the input method service on Android 11) throws here.
        val metrics = runCatching { context.getSystemService(WindowManager::class.java)?.maximumWindowMetrics }
            .getOrNull() ?: return null
        if (metrics.bounds.isEmpty) return null
        return fromLargestWindow(metrics.bounds, metrics.windowInsets)
    }

    /**
     * The area of a largest window with [bounds] and [insets]: less its navigation bar and cutout, and
     * the navigation bar's height at its bottom edge. Not a page's own insets: a page in the top half of
     * a split screen has no navigation bar under it, while the keyboard at the bottom does.
     */
    @RequiresApi(Build.VERSION_CODES.R)
    internal fun fromLargestWindow(bounds: Rect, insets: WindowInsets): Area {
        val bars = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars() or WindowInsets.Type.displayCutout())
        val nav = insets.getInsetsIgnoringVisibility(WindowInsets.Type.navigationBars())
        return Area(bounds.width() - bars.left - bars.right, bounds.height() - bars.top - bars.bottom, nav.bottom)
    }

    /**
     * Before Android 11, or where the largest window is not known: the display's size less its
     * navigation bar, which an activity in split screen also gets from its display.
     */
    @Suppress("DEPRECATION")
    private fun displayArea(context: Context): Area {
        val display = (context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager)?.defaultDisplay
        val own = context.resources.displayMetrics
        val dm = DisplayMetrics()
        display?.getMetrics(dm) ?: return Area(own.widthPixels, own.heightPixels)
        return Area(dm.widthPixels, dm.heightPixels)
    }
}
