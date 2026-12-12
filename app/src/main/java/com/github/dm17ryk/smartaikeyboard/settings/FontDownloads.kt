package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.annotation.VisibleForTesting
import androidx.annotation.WorkerThread
import androidx.core.provider.FontRequest
import androidx.core.provider.FontsContractCompat
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendFont
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendTypefaces
import com.github.dm17ryk.smartaikeyboard.ui.theme.LegendWeight
import java.io.File
import java.util.concurrent.Executors

/**
 * Downloads legend fonts on demand (#162) through the Google Fonts provider that comes with Google
 * Play services, and keeps a copy on the phone (see [LegendTypefaces.file]) so the keyboard draws them
 * offline. Without Play services the provider is missing: the gallery then hides the fonts that are
 * not on the phone yet. Callbacks run on the main thread.
 */
object FontDownloads {
    private const val AUTHORITY = "com.google.android.gms.fonts"
    private const val PROVIDER_PACKAGE = "com.google.android.gms"

    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "font-download").apply { isDaemon = true } }
    private val main = Handler(Looper.getMainLooper())
    /** Fonts being downloaded, with everyone waiting for each (main thread only). */
    private val running = HashMap<LegendFont, MutableList<() -> Unit>>()

    /** Set by tests, which have no Play services, to show the gallery as a phone with them shows it. */
    @VisibleForTesting
    internal var providerForTests: Boolean? = null

    /** Whether the Google Fonts provider is on the phone, served by Play services itself. */
    fun providerPresent(context: Context): Boolean = providerForTests
        ?: (context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName == PROVIDER_PACKAGE)

    @MainThread
    fun isDownloading(font: LegendFont): Boolean = onMain { font in running }

    /** Whether any weight of [font] is on the phone, so it can be shown even without the provider. */
    fun anyOnPhone(context: Context, font: LegendFont): Boolean =
        !font.downloadable || font.weights.any { LegendTypefaces.file(context, font, it).exists() }

    /**
     * Downloads every weight [font] offers that is not on the phone yet. Call on the main thread.
     *
     * [onDone] is always called exactly once, later, on the main thread, with whether the weight
     * [needed] is on the phone:
     * - for a font that comes with the phone, right away (true);
     * - while the same font is already downloading, when that download ends (the call joins it);
     * - otherwise when this download ends.
     * [onDone] is held until then, so it must not hold a screen: reach one through a weak reference.
     */
    @MainThread
    fun download(context: Context, font: LegendFont, needed: LegendWeight, onDone: (Boolean) -> Unit): Unit = onMain {
        val app = context.applicationContext
        val done = { onDone(LegendTypefaces.isOnPhone(app, font, needed)) }
        if (!font.downloadable) { main.post(done); return@onMain }
        running[font]?.let { it += done; return@onMain }
        running[font] = mutableListOf(done)
        worker.execute {
            font.weights.forEach { fetch(app, font, it, LegendTypefaces.file(app, font, it)) }
            main.post { running.remove(font)?.forEach { it() } }
        }
    }

    /**
     * The gallery card's preview of [font] in [weight] (#324): fetched once into the cache folder (see
     * [LegendTypefaces.previewFile]), then read from there. Null when it cannot be had. Blocks: call it
     * off the main thread.
     */
    @WorkerThread
    fun preview(context: Context, font: LegendFont, weight: LegendWeight): Typeface? {
        val target = LegendTypefaces.previewFile(context, font, weight)
        if (!target.exists() && !fetch(context, font, weight, target)) return null
        return LegendTypefaces.preview(context, font, weight)
    }

    /** Runs [block] after making sure this is the main thread: [running] has no lock of its own. */
    private inline fun <T> onMain(block: () -> T): T {
        check(Looper.myLooper() == Looper.getMainLooper()) { "FontDownloads is main thread only" }
        return block()
    }

    /** One weight: asks the provider for the file and copies it to [target]. */
    private fun fetch(context: Context, font: LegendFont, weight: LegendWeight, target: File): Boolean {
        if (target.exists()) return true
        val part = File(target.path + ".part")
        return try {
            val request = FontRequest(AUTHORITY, PROVIDER_PACKAGE, query(font, weight), R.array.com_google_android_gms_fonts_certs)
            val result = FontsContractCompat.fetchFonts(context, null, request)
            // A Java array that a provider may leave null: no fonts is a failed download.
            val fonts: Array<FontsContractCompat.FontInfo>? = result.fonts
            val info = fonts?.firstOrNull { it.resultCode == FontsContractCompat.Columns.RESULT_CODE_OK }
            if (result.statusCode != FontsContractCompat.FontFamilyResult.STATUS_OK || info == null) {
                DebugLog.event("font_download_failed", "font" to font.name, "weight" to weight.value, "status" to result.statusCode)
                return false
            }
            target.parentFile?.mkdirs()
            val copied = context.contentResolver.openInputStream(info.uri)?.use { input ->
                part.outputStream().use { input.copyTo(it) }
            } ?: 0L
            // Renamed only when whole, so the keyboard never reads a half-written file.
            copied > 0 && part.renameTo(target)
        } catch (e: Exception) {
            DebugLog.event("font_download_failed", "font" to font.name, "weight" to weight.value, "error" to e.javaClass.simpleName)
            false
        } finally {
            // Gone after a rename; a failed or broken copy leaves nothing behind.
            part.delete()
        }
    }

    /** The provider's query: the family and weight; the nearest weight the family has if not exact. */
    internal fun query(font: LegendFont, weight: LegendWeight): String =
        "name=${font.face}&weight=${weight.value}&besteffort=true"
}
