package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import java.util.concurrent.Executors

/** How a font card draws its sample letters (#324). */
internal enum class CardLetters {
    /** In the font itself: a system font, or a downloaded one read from its file. */
    OWN,
    /** In a preview of a font not on the phone yet, fetched for the card (see [FontPreviews]). */
    PREVIEW,
    /** A placeholder while the preview is on its way: never another font, which would look like this one. */
    LOADING,
    /** A placeholder for a preview that could not be had (offline, no Play services). */
    NO_PREVIEW;

    companion object {
        /** The letters of a card whose font is [onPhone] or not, with its preview's [preview] state. */
        fun of(onPhone: Boolean, preview: FontPreviews.Status?): CardLetters = when {
            onPhone -> OWN
            preview == FontPreviews.Status.READY -> PREVIEW
            preview == FontPreviews.Status.FAILED -> NO_PREVIEW
            else -> LOADING
        }
    }
}

/**
 * Previews of the fonts not on the phone (#324). A cloud font used to show its card in its fallback
 * font until tapped, so most cards looked the same. Each such card now asks for its font in the shown
 * weight as the gallery opens, one at a time off the main thread, and draws it when it is there. The
 * typefaces are kept here, not in LegendTypefaces' cache, so the keyboard never draws a preview.
 * Main thread only, apart from the fetch.
 */
internal object FontPreviews {
    enum class Status { LOADING, READY, FAILED }

    /** Fetches a preview off the main thread and hands it (null: none) to [done], on any thread. */
    fun interface Source {
        fun fetch(context: Context, font: LegendFont, weight: LegendWeight, done: (Typeface?) -> Unit)
    }

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "font-previews").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())

    private val providerSource = Source { context, font, weight, done ->
        worker.execute {
            val face = try {
                FontDownloads.preview(context, font, weight)
            } catch (e: Exception) {
                DebugLog.event("font_download_failed", "font" to font.name, "error" to e.javaClass.simpleName)
                null
            }
            done(face)
        }
    }

    /** Where previews come from: the Google Fonts provider; replaced in tests. */
    @VisibleForTesting
    internal var source: Source = providerSource

    private data class Key(val font: LegendFont, val weight: LegendWeight)

    private val status = HashMap<Key, Status>()
    private val faces = HashMap<Key, Typeface>()

    private fun key(font: LegendFont, wanted: LegendWeight) = Key(font, font.nearest(wanted))

    @MainThread
    fun status(font: LegendFont, wanted: LegendWeight): Status? = status[key(font, wanted)]

    @MainThread
    fun face(font: LegendFont, wanted: LegendWeight): Typeface? = faces[key(font, wanted)]

    /**
     * Asks for the preview of [font] in the weight that draws [wanted], unless it is ready, on its way
     * or failed. [onDone] runs on the main thread once it ends; it is held until then, so it must not
     * hold a screen.
     */
    @MainThread
    fun request(context: Context, font: LegendFont, wanted: LegendWeight, onDone: () -> Unit) {
        val k = key(font, wanted)
        if (k in status) return
        status[k] = Status.LOADING
        source.fetch(context.applicationContext, k.font, k.weight) { face ->
            main.post {
                if (face != null) faces[k] = face
                status[k] = if (face != null) Status.READY else Status.FAILED
                onDone()
            }
        }
    }

    /** A new gallery tries the failed previews again: the phone may be online now. */
    @MainThread
    fun forgetFailed() {
        status.entries.removeAll { it.value == Status.FAILED }
    }

    /** Forgets every preview and puts the provider back, so each test starts from none. */
    @VisibleForTesting
    internal fun reset() {
        status.clear()
        faces.clear()
        source = providerSource
    }
}
