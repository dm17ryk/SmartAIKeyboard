package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt

/**
 * What Picture to art (#217) remembers. The width and "Wrap in a code block" are kept per app, as the
 * language is (#147): each chat app has its own bubble width and its own way of showing code. A new app
 * gets [PictureArt.DEFAULT_WIDTH] columns and no code block. The mode, invert and contrast are kept once,
 * as last used. Only the app's package name and these choices are kept, on the phone only (the file is left
 * out of backup). Nothing is remembered for private fields: the caller does not report them.
 */
class ArtChoices(private val store: Store) {

    /** Where the choices are kept: SharedPreferences in the app, a map in tests. */
    interface Store {
        fun get(key: String): String?
        fun put(key: String, value: String)
    }

    /** The choices kept for one app. */
    data class PerApp(val width: Int = PictureArt.DEFAULT_WIDTH, val codeBlock: Boolean = false)

    /** The choices kept once, for every app. */
    data class Look(
        val mode: PictureArt.Mode = PictureArt.DEFAULT_MODE,
        val invert: Boolean = false,
        val contrast: Float = PictureArt.DEFAULT_CONTRAST,
    )

    /** [app]'s width and code block (null or unknown app: the defaults). A width no longer offered is the default. */
    fun forApp(app: String?): PerApp {
        if (app.isNullOrEmpty()) return PerApp()
        val width = store.get(WIDTH_PREFIX + app)?.toIntOrNull()?.takeIf { it in PictureArt.WIDTHS }
        return PerApp(width ?: PictureArt.DEFAULT_WIDTH, store.get(CODE_PREFIX + app) == TRUE)
    }

    /** Keeps [choice] for [app]; nothing is kept when the app is unknown. */
    fun rememberForApp(app: String?, choice: PerApp) {
        if (app.isNullOrEmpty()) return
        store.put(WIDTH_PREFIX + app, choice.width.toString())
        store.put(CODE_PREFIX + app, if (choice.codeBlock) TRUE else FALSE)
    }

    /** The mode, invert and contrast last used (the defaults at first). */
    fun look(): Look = Look(
        PictureArt.Mode.byName(store.get(KEY_MODE)),
        store.get(KEY_INVERT) == TRUE,
        store.get(KEY_CONTRAST)?.toFloatOrNull()?.takeIf { it in PictureArt.CONTRASTS } ?: PictureArt.DEFAULT_CONTRAST,
    )

    fun rememberLook(look: Look) {
        store.put(KEY_MODE, look.mode.name)
        store.put(KEY_INVERT, if (look.invert) TRUE else FALSE)
        store.put(KEY_CONTRAST, look.contrast.toString())
    }

    companion object {
        /** The SharedPreferences file: excluded from backup and device transfer (BackupRulesTest). */
        const val FILE = "app_art"
        /** Key prefixes of the per-app choices (followed by the package name); Restore defaults keeps them. */
        const val WIDTH_PREFIX = "width:"
        const val CODE_PREFIX = "code:"
        private const val KEY_MODE = "mode"
        private const val KEY_INVERT = "invert"
        private const val KEY_CONTRAST = "contrast"
        private const val TRUE = "1"
        private const val FALSE = "0"

        fun of(context: Context): ArtChoices {
            val prefs = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            return ArtChoices(object : Store {
                override fun get(key: String): String? = prefs.getString(key, null)
                override fun put(key: String, value: String) {
                    if (prefs.getString(key, null) != value) prefs.edit().putString(key, value).apply()
                }
            })
        }
    }
}
