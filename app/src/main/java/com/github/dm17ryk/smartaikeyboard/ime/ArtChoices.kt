package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt

/**
 * What Picture to art (#217) remembers. The width and "Wrap in a code block" are kept per app, as the
 * language is (#147): each chat app has its own bubble width and its own way of showing code. A new app
 * gets [defaultWidth] columns (narrower for Telegram, #232) and [defaultCodeBlock] (on for Telegram, #300).
 * The mode, invert and contrast are kept once,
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

    /**
     * The choices kept once, for every app. [taller]: the keyboard grows while the panel is open, so the
     * preview is larger (#236).
     */
    data class Look(
        val mode: PictureArt.Mode = PictureArt.DEFAULT_MODE,
        val invert: Boolean = false,
        val contrast: Float = PictureArt.DEFAULT_CONTRAST,
        val taller: Boolean = false,
    )

    /**
     * [app]'s width and code block (null or unknown app: the defaults). An app with no width kept, or a
     * width outside [PictureArt.MIN_WIDTH] to [PictureArt.MAX_WIDTH], gets [defaultWidth]; a width kept
     * between the slider's stops (an odd width over 40 from before #300) is taken as the nearest stop. An
     * app with no code block kept gets [defaultCodeBlock]; one kept, on or off, stays.
     */
    fun forApp(app: String?): PerApp {
        if (app.isNullOrEmpty()) return PerApp()
        val width = store.get(WIDTH_PREFIX + app)?.toIntOrNull()
            ?.takeIf { it in PictureArt.MIN_WIDTH..PictureArt.MAX_WIDTH }
            ?.let { PictureArt.nearestWidth(it) }
        val codeBlock = when (store.get(CODE_PREFIX + app)) {
            TRUE -> true
            FALSE -> false
            else -> defaultCodeBlock(app)
        }
        return PerApp(width ?: defaultWidth(app), codeBlock)
    }

    /**
     * Keeps [choice] for [app]; nothing is kept when the app is unknown. The code block is kept only once
     * it differs from the app's default or was kept before (#300): an app whose switch was never touched
     * keeps following its default when only the width changes.
     */
    fun rememberForApp(app: String?, choice: PerApp) {
        if (app.isNullOrEmpty()) return
        store.put(WIDTH_PREFIX + app, choice.width.toString())
        if (store.get(CODE_PREFIX + app) != null || choice.codeBlock != defaultCodeBlock(app)) {
            store.put(CODE_PREFIX + app, if (choice.codeBlock) TRUE else FALSE)
        }
    }

    /** The mode, invert, contrast and taller choice last used (the defaults at first). */
    fun look(): Look = Look(
        PictureArt.Mode.byName(store.get(KEY_MODE)),
        store.get(KEY_INVERT) == TRUE,
        store.get(KEY_CONTRAST)?.toFloatOrNull()?.takeIf { it in PictureArt.CONTRASTS } ?: PictureArt.DEFAULT_CONTRAST,
        store.get(KEY_TALLER) == TRUE,
    )

    fun rememberLook(look: Look) {
        store.put(KEY_MODE, look.mode.name)
        store.put(KEY_INVERT, if (look.invert) TRUE else FALSE)
        store.put(KEY_CONTRAST, look.contrast.toString())
        store.put(KEY_TALLER, if (look.taller) TRUE else FALSE)
    }

    companion object {
        /** The SharedPreferences file: excluded from backup and device transfer (BackupRulesTest). */
        const val FILE = "app_art"

        /** The width a narrow-bubble chat app starts at (#232): 30 Braille columns wrap in Telegram. */
        const val NARROW_WIDTH = 24

        /**
         * Package prefixes of Telegram and its clients: their bubbles hold fewer than 30 art columns (#232),
         * and they show a code block with every line whole (#300).
         */
        private val TELEGRAM_APPS = listOf(
            "org.telegram.", // Telegram and its web, beta and plus builds
            "org.thunderdog.challegram", // Telegram X
            "tw.nekomimi.nekogram",
            "nekox.messenger",
        )

        /** [app] is Telegram or one of its clients. */
        fun isTelegram(app: String?): Boolean = app != null && TELEGRAM_APPS.any { app.startsWith(it) }

        /** The width [app] starts at before a width is chosen there. */
        fun defaultWidth(app: String?): Int = if (isTelegram(app)) NARROW_WIDTH else PictureArt.DEFAULT_WIDTH

        /** The code block starts on in Telegram and its clients (#300), off elsewhere, until switched there. */
        fun defaultCodeBlock(app: String?): Boolean = isTelegram(app)

        /** What [app] starts with when nothing may be remembered (a private field, incognito): its defaults. */
        fun defaultsFor(app: String?): PerApp = PerApp(defaultWidth(app), defaultCodeBlock(app))

        /** Key prefixes of the per-app choices (followed by the package name); Restore defaults keeps them. */
        const val WIDTH_PREFIX = "width:"
        const val CODE_PREFIX = "code:"
        private const val KEY_MODE = "mode"
        private const val KEY_INVERT = "invert"
        private const val KEY_CONTRAST = "contrast"
        /** A look setting like the others: Restore defaults (#61) turns it off again. */
        private const val KEY_TALLER = "taller"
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
