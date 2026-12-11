package com.github.dm17ryk.smartaikeyboard.ime

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.view.View
import android.view.inputmethod.InputConnection
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.translate.DrawMe
import com.github.dm17ryk.smartaikeyboard.translate.Luma
import com.github.dm17ryk.smartaikeyboard.translate.PictureArt
import com.github.dm17ryk.smartaikeyboard.ui.PictureArtPanelView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * Runs the Picture to art panel (#217): draws the picked picture as characters with the chosen mode,
 * width, invert and contrast, redrawn at every change, and puts it in at the cursor (Insert) or on the
 * clipboard (Copy), in a code block when that is on. The width and the code block are remembered per app,
 * the rest once ([ArtChoices]). The picture is kept only while the panel is open.
 *
 * "Draw me a rose" ([draw]) uses the same panel: the request picks an emoji ([DrawMe]: the table, the
 * keyboard's emoji hints, then the on-device model), which is drawn large ([EmojiPicture]) and shown as
 * art, in Braille to start with. Insert puts the art in place of the request typed before the cursor.
 */
class PictureArtPanelController(private val context: Context, private val host: Host) {

    /** What the panel needs from the keyboard service. */
    interface Host {
        val inputConnection: InputConnection?
        /** Ends the word being typed, so the field holds plain text. */
        fun finishWord()
        /** Opens the photo picker again for another picture. */
        fun pickPicture()
        /** The keyboard's emoji hint for [word] in the language typed, or null. */
        fun emojiHint(word: String): String?
        fun feedback(v: View)
        fun close()
    }

    private val choices by lazy { ArtChoices.of(context) }
    private val model by lazy { DrawMeModel(context) }

    private var picture: Luma? = null
    /** The app the art goes into; null when unknown or private (then nothing is remembered). */
    private var app: String? = null
    private var look = ArtChoices.Look()
    private var perApp = ArtChoices.PerApp()
    /** The art as drawn now, without the code block; empty for a blank picture. */
    private var art = ""
    /** The art as drawn now is in the field already: a second Insert does not add it twice. */
    private var inserted = false

    /** The emoji drawn for "Draw me", or null for a picked picture. */
    private var subject: String? = null
    /** The request typed before the cursor, which Insert replaces; null for a selection or a picture. */
    private var request: String? = null
    /** What the panel says in place of art (no picture for a word, the model at work); null to draw. */
    private var note: String? = null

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
        start(app)
        look = choices.look()
        this.picture = picture
        redraw()
    }

    /** Incognito was switched on while the panel is open (#36): from now on nothing is remembered. */
    fun stopRemembering() {
        app = null
    }

    /**
     * "Draw me": the request at the end of [text] (the text before the cursor, or the selection) is drawn
     * for [app] (null: unknown, nothing is remembered). [typed]: the text is the one before the cursor, so
     * Insert replaces the request; a selection is replaced by Insert anyway. [useModel]: the on-device
     * model may pick the emoji when nothing else does (never in a private field).
     */
    fun draw(text: String, typed: Boolean, app: String?, useModel: Boolean) {
        start(app)
        // Drawn emoji start in Braille: it keeps one width in most phone fonts; invert and contrast stay.
        look = choices.look().copy(mode = PictureArt.DEFAULT_MODE)
        val found = DrawMe.parse(text) { host.emojiHint(it) }
        if (found == null || found.query.isEmpty() && found.emoji == null) {
            logDrawn(DrawMe.Found.NONE)
            showNote("Type what to draw, like “${DrawMe.suggestions(text).first()}”, then tap Draw me. Or type an emoji.")
            return
        }
        request = if (typed) text.substring(found.start) else null
        val emoji = found.emoji
        when {
            emoji != null -> drawEmoji(emoji, found.found)
            useModel && model.ready() -> askModel(found.query)
            else -> noPicture(found.query, null)
        }
    }

    /** The panel is going away: the picture is dropped, and a model's pick still coming is dropped too. */
    fun close() {
        model.cancel()
        picture = null
        art = ""
        inserted = false
        subject = null
        request = null
        note = null
    }

    /** The keyboard hid: a warm phone also unloads the model. */
    fun keyboardHidden() = model.keyboardHidden()

    fun destroy() = model.close()

    fun applyTheme(theme: KeyboardTheme) = view.applyTheme(theme)

    private fun start(app: String?) {
        close()
        this.app = app
        perApp = choices.forApp(app)
    }

    private fun drawEmoji(emoji: String, found: DrawMe.Found) {
        val drawn = EmojiPicture.draw(emoji)
        logDrawn(if (drawn == null) DrawMe.Found.NONE else found)
        if (drawn == null) {
            // The phone's emoji font is older than the emoji.
            showNote("This phone's emoji font has no picture for $emoji.")
            return
        }
        subject = emoji
        picture = drawn
        note = null
        redraw()
    }

    private fun askModel(query: String) {
        showNote("Asking the AI model on this phone for a picture of “$query”…")
        model.ask(query, object : DrawMeModel.Listener {
            override fun onStatus(text: String) = view.showStatus(text)
            override fun onEmoji(emoji: String?) {
                if (emoji != null) drawEmoji(emoji, DrawMe.Found.MODEL) else noPicture(query, null)
            }
            override fun onError(message: String) = noPicture(query, message)
        })
    }

    /** Nothing to draw for [query]: says so, with words that work; [why] is the model's error, if any. */
    private fun noPicture(query: String, why: String?) {
        logDrawn(DrawMe.Found.NONE)
        val words = DrawMe.suggestions(query).joinToString(", ")
        showNote("No picture for “$query”. Try a word like $words, or type an emoji." + why?.let { "\n\n$it" }.orEmpty())
    }

    private fun showNote(text: String) {
        picture = null
        note = text
        redraw()
    }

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
        val waiting = note
        if (image == null && waiting != null) {
            view.showArt(waiting, hint = true)
            view.showStatus("")
        } else if (art.isEmpty()) {
            view.showArt("The picture comes out blank. Try Invert or another contrast.", hint = true)
            view.showStatus("")
        } else {
            view.showArt(if (perApp.codeBlock) PictureArt.codeBlock(art) else art)
            val rows = art.count { it == '\n' } + 1
            val widest = art.split('\n').maxOf { it.length }
            view.showStatus(
                subject.orEmpty().let { if (it.isEmpty()) "" else "$it · " } +
                    "$widest × $rows characters · ${look.mode.label}" + if (perApp.codeBlock) " · in a code block" else "",
            )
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
        ic.beginBatchEdit()
        try {
            val replaced = replaceRequest(ic)
            val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
            val after = ic.getTextAfterCursor(1, 0)?.toString().orEmpty()
            ic.commitText(PictureArt.forField(art, perApp.codeBlock, before, after), 1)
            inserted = true
            log("insert")
            view.showStatus(if (replaced) "Put in place of the words typed" else "Put in at the cursor")
        } finally {
            ic.endBatchEdit()
        }
    }

    /**
     * Deletes the "draw me" request typed before the cursor, once, if it is still there and nothing is
     * selected (a selection is replaced by the art anyway). True when it was deleted.
     */
    private fun replaceRequest(ic: InputConnection): Boolean {
        val typed = request ?: return false
        request = null
        if (!ic.getSelectedText(0).isNullOrEmpty()) return false
        val before = ic.getTextBeforeCursor(typed.length, 0)?.toString() ?: return false
        if (before != typed) return false
        ic.deleteSurroundingText(typed.length, 0)
        return true
    }

    /** Only how the art was made, never the picture, the words typed or the art itself. */
    private fun log(action: String) = DebugLog.event(
        if (subject != null) "draw_me" else "picture_art",
        "action" to action, "mode" to look.mode.name, "width" to perApp.width, "codeBlock" to perApp.codeBlock,
    )

    /** "Draw me": how the emoji was found (table, hints, model, typed or none), never the words typed. */
    private fun logDrawn(found: DrawMe.Found) = DebugLog.event(
        "draw_me", "found" to found.log, "mode" to look.mode.name, "width" to perApp.width,
    )
}
