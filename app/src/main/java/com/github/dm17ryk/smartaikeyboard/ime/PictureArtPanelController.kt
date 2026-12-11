package com.github.dm17ryk.smartaikeyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.inputmethod.InputConnection
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.translate.Luma
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import com.github.dm17ryk.smartaikeyboard.ui.PictureArtPanelView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * Runs the Picture to art panel (#217): draws the picked picture as characters with the chosen mode,
 * width, invert and contrast, redrawn at every change, and puts it in at the cursor (Insert) or on the
 * clipboard (Copy), in a code block when that is on. The width and the code block are remembered per app,
 * the rest once ([ArtChoices]). The picture is kept only while the panel is open.
 */
class PictureArtPanelController(private val context: Context, private val host: Host) {

    /** What the panel needs from the keyboard service. */
    interface Host {
        val inputConnection: InputConnection?
        /** Ends the word being typed, so the field holds plain text. */
        fun finishWord()
        /** Opens the photo picker again for another picture. */
        fun pickPicture()
        fun feedback(v: View)
        fun close()
    }

    private val choices by lazy { ArtChoices.of(context) }

    private var picture: Luma? = null
    /** The app the art goes into; null when unknown or private (then nothing is remembered). */
    private var app: String? = null
    private var look = ArtChoices.Look()
    private var perApp = ArtChoices.PerApp()
    /** The art as drawn now, without the code block; empty for a blank picture. */
    private var art = ""
    /** The art as drawn now is in the field already: a second Insert does not add it twice. */
    private var inserted = false

    val view = PictureArtPanelView(context).also { v ->
        v.onAbc = { host.close() }
        v.onMode = { mode -> changeLook(look.copy(mode = mode)) }
        v.onInvert = { changeLook(look.copy(invert = !look.invert)) }
        v.onContrast = { changeLook(look.copy(contrast = nextContrast(look.contrast))) }
        v.onWidth = { width -> changePerApp(perApp.copy(width = width)) }
        v.onCodeBlock = { changePerApp(perApp.copy(codeBlock = !perApp.codeBlock)) }
        v.onPicture = { host.pickPicture() }
        v.onCopy = { copy() }
        v.onInsert = { insert() }
        v.feedback = { host.feedback(it) }
    }

    /** Shows [picture] as art for [app] (null: unknown or a private field, where nothing is remembered). */
    fun open(picture: Luma, app: String?) {
        this.picture = picture
        this.app = app
        look = choices.look()
        perApp = choices.forApp(app)
        redraw()
    }

    /** Incognito was switched on while the panel is open (#36): from now on nothing is remembered. */
    fun stopRemembering() {
        app = null
    }

    /** The panel is going away: the picture is dropped. */
    fun close() {
        picture = null
        art = ""
        inserted = false
    }

    fun applyTheme(theme: KeyboardTheme) = view.applyTheme(theme)

    private fun changeLook(next: ArtChoices.Look) {
        look = next
        // Nothing is remembered in a private (or unknown) field, the look included.
        if (app != null) choices.rememberLook(next)
        redraw()
    }

    private fun changePerApp(next: ArtChoices.PerApp) {
        perApp = next
        choices.rememberForApp(app, next)
        redraw()
    }

    private fun nextContrast(current: Float): Float {
        val steps = PictureArt.CONTRASTS
        return steps[(steps.indexOf(current) + 1).mod(steps.size)]
    }

    private fun redraw() {
        view.setChoices(look.mode, perApp.width, look.invert, look.contrast, perApp.codeBlock)
        val image = picture
        art = if (image == null) "" else PictureArt.render(image, PictureArt.Options(look.mode, perApp.width, look.contrast, look.invert))
        inserted = false
        if (art.isEmpty()) {
            view.showArt("The picture comes out blank. Try Invert or another contrast.", hint = true)
            view.showStatus("")
        } else {
            view.showArt(if (perApp.codeBlock) PictureArt.codeBlock(art) else art)
            val rows = art.count { it == '\n' } + 1
            val widest = art.split('\n').maxOf { it.length }
            view.showStatus("$widest × $rows characters · ${look.mode.label}" + if (perApp.codeBlock) " · in a code block" else "")
        }
        view.setActions(canUse = art.isNotEmpty())
    }

    private fun copy() {
        if (art.isEmpty()) return
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Picture art", if (perApp.codeBlock) PictureArt.codeBlock(art) else art))
        log("copy")
        view.showStatus("Copied")
    }

    private fun insert() {
        if (art.isEmpty()) return
        if (inserted) {
            view.showStatus("Already in the field")
            return
        }
        val ic = host.inputConnection ?: return
        host.finishWord()
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
        ic.commitText(PictureArt.forField(art, perApp.codeBlock, before, after), 1)
        inserted = true
        log("insert")
        view.showStatus("Put in at the cursor")
    }

    /** Only how the art was made, never the picture or the art itself. */
    private fun log(action: String) = DebugLog.event(
        "picture_art", "action" to action, "mode" to look.mode.name, "width" to perApp.width, "codeBlock" to perApp.codeBlock,
    )
}
