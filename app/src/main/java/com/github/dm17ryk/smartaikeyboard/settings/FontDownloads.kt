package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.os.Handler
import android.os.Looper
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
    /**
     * Fonts being downloaded, with everyone waiting for each (main thread only). Kept for the whole
     * process, so a screen recreated by a rotation can wait for a download its old self started.
     */
    private val running = HashMap<LegendFont, MutableList<() -> Unit>>()

    /** Whether the Google Fonts provider is on the phone, served by Play services itself. */
    fun providerPresent(context: Context): Boolean =
        context.packageManager.resolveContentProvider(AUTHORITY, 0)?.packageName == PROVIDER_PACKAGE

    fun isDownloading(font: LegendFont): Boolean = font in running

    /** Calls [onEnd] on the main thread when [font]'s running download ends; nothing if none runs. */
    fun whenDone(font: LegendFont, onEnd: () -> Unit) {
        running[font]?.add(onEnd)
    }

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
     * A caller whose screen is gone by then must ignore the call.
     */
    fun download(context: Context, font: LegendFont, needed: LegendWeight, onDone: (Boolean) -> Unit) {
        val app = context.applicationContext
        val done = { onDone(LegendTypefaces.isOnPhone(app, font, needed)) }
        if (!font.downloadable) { main.post(done); return }
        running[font]?.let { it += done; return }
        running[font] = mutableListOf(done)
        worker.execute {
            font.weights.forEach { fetch(app, font, it) }
            main.post { running.remove(font)?.forEach { it() } }
        }
    }

    /** One weight: asks the provider for the file and copies it next to the others. */
    private fun fetch(context: Context, font: LegendFont, weight: LegendWeight): Boolean {
        val target = LegendTypefaces.file(context, font, weight)
        if (target.exists()) return true
        return try {
            val request = FontRequest(AUTHORITY, PROVIDER_PACKAGE, query(font, weight), R.array.com_google_android_gms_fonts_certs)
            val result = FontsContractCompat.fetchFonts(context, null, request)
            val info = result.fonts.firstOrNull { it.resultCode == FontsContractCompat.Columns.RESULT_CODE_OK }
            if (result.statusCode != FontsContractCompat.FontFamilyResult.STATUS_OK || info == null) {
                DebugLog.event("font_download_failed", "font" to font.name, "status" to result.statusCode)
                return false
            }
            target.parentFile?.mkdirs()
            val part = File(target.path + ".part")
            val copied = context.contentResolver.openInputStream(info.uri)?.use { input ->
                part.outputStream().use { input.copyTo(it) }
            } ?: 0L
            // Renamed only when whole, so the keyboard never reads a half-written file.
            (copied > 0 && part.renameTo(target)).also { if (!it) part.delete() }
        } catch (e: Exception) {
            DebugLog.event("font_download_failed", "font" to font.name, "error" to e.javaClass.simpleName)
            false
        }
    }

    /** The provider's query: the family and weight; the nearest weight the family has if not exact. */
    internal fun query(font: LegendFont, weight: LegendWeight): String =
        "name=${font.face}&weight=${weight.value}&besteffort=true"
}
