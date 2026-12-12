package com.github.dm17ryk.smartaikeyboard.ime

import android.view.KeyEvent
import android.view.inputmethod.CompletionInfo
import android.view.inputmethod.CorrectionInfo
import android.view.inputmethod.ExtractedText
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper

/**
 * The editor connection with every edit reported to [onEdit] before it is sent: after one, the
 * selection last reported by onUpdateSelection is out of date until the next report. While a key is
 * timed, every read and edit also goes to [timing] (#292): a read waits for the app's answer.
 */
class EditTrackingConnection(
    target: InputConnection,
    private val timing: KeyTiming,
    private val onEdit: () -> Unit,
) : InputConnectionWrapper(target, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean = edit { super.commitText(text, newCursorPosition) }
    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean = edit { super.setComposingText(text, newCursorPosition) }
    override fun setComposingRegion(start: Int, end: Int): Boolean = edit { super.setComposingRegion(start, end) }
    override fun finishComposingText(): Boolean = edit { super.finishComposingText() }
    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean = edit { super.deleteSurroundingText(beforeLength, afterLength) }
    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean = edit { super.deleteSurroundingTextInCodePoints(beforeLength, afterLength) }
    override fun sendKeyEvent(event: KeyEvent?): Boolean = edit { super.sendKeyEvent(event) }
    override fun setSelection(start: Int, end: Int): Boolean = edit { super.setSelection(start, end) }
    override fun performEditorAction(editorAction: Int): Boolean = edit { super.performEditorAction(editorAction) }
    override fun performContextMenuAction(id: Int): Boolean = edit { super.performContextMenuAction(id) }
    override fun commitCompletion(text: CompletionInfo?): Boolean = edit { super.commitCompletion(text) }
    override fun commitCorrection(correctionInfo: CorrectionInfo?): Boolean = edit { super.commitCorrection(correctionInfo) }

    // Batches change nothing themselves: timed as edits, not reported.
    override fun beginBatchEdit(): Boolean = timing.editorCall(read = false) { super.beginBatchEdit() }
    override fun endBatchEdit(): Boolean = timing.editorCall(read = false) { super.endBatchEdit() }

    override fun getTextBeforeCursor(n: Int, flags: Int): CharSequence? = timing.editorCall(read = true) { super.getTextBeforeCursor(n, flags) }
    override fun getTextAfterCursor(n: Int, flags: Int): CharSequence? = timing.editorCall(read = true) { super.getTextAfterCursor(n, flags) }
    override fun getSelectedText(flags: Int): CharSequence? = timing.editorCall(read = true) { super.getSelectedText(flags) }
    override fun getCursorCapsMode(reqModes: Int): Int = timing.editorCall(read = true) { super.getCursorCapsMode(reqModes) }
    override fun getExtractedText(request: ExtractedTextRequest?, flags: Int): ExtractedText? =
        timing.editorCall(read = true) { super.getExtractedText(request, flags) }

    private inline fun edit(send: () -> Boolean): Boolean = timing.editorCall(read = false) {
        onEdit()
        send()
    }
}

/**
 * Where the cursor is, for marking the [count] characters before it as the composing region
 * (InputConnection.setComposingRegion takes absolute offsets); null when it is not known for sure.
 * - [fresh]: no edit was sent since onUpdateSelection reported [selStart] and [selEnd].
 * - [reported]: the cursor as the editor reports it right now (from getExtractedText), null when it
 *   reports nothing; a different value means an update is still on its way.
 */
internal fun regionCursor(fresh: Boolean, selStart: Int, selEnd: Int, count: Int, reported: Int?): Int? {
    if (!fresh || selStart != selEnd || count <= 0 || selStart < count) return null
    if (reported != null && reported != selStart) return null
    return selStart
}
