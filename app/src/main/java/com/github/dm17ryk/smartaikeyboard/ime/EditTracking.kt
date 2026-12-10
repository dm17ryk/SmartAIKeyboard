package com.github.dm17ryk.smartaikeyboard.ime

import android.view.KeyEvent
import android.view.inputmethod.CompletionInfo
import android.view.inputmethod.CorrectionInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputConnectionWrapper

/**
 * The editor connection with every edit reported to [onEdit] before it is sent: after one, the
 * selection last reported by onUpdateSelection is out of date until the next report.
 */
class EditTrackingConnection(
    target: InputConnection,
    private val onEdit: () -> Unit,
) : InputConnectionWrapper(target, false) {
    override fun commitText(text: CharSequence?, newCursorPosition: Int): Boolean { onEdit(); return super.commitText(text, newCursorPosition) }
    override fun setComposingText(text: CharSequence?, newCursorPosition: Int): Boolean { onEdit(); return super.setComposingText(text, newCursorPosition) }
    override fun setComposingRegion(start: Int, end: Int): Boolean { onEdit(); return super.setComposingRegion(start, end) }
    override fun finishComposingText(): Boolean { onEdit(); return super.finishComposingText() }
    override fun deleteSurroundingText(beforeLength: Int, afterLength: Int): Boolean { onEdit(); return super.deleteSurroundingText(beforeLength, afterLength) }
    override fun deleteSurroundingTextInCodePoints(beforeLength: Int, afterLength: Int): Boolean { onEdit(); return super.deleteSurroundingTextInCodePoints(beforeLength, afterLength) }
    override fun sendKeyEvent(event: KeyEvent?): Boolean { onEdit(); return super.sendKeyEvent(event) }
    override fun setSelection(start: Int, end: Int): Boolean { onEdit(); return super.setSelection(start, end) }
    override fun performEditorAction(editorAction: Int): Boolean { onEdit(); return super.performEditorAction(editorAction) }
    override fun performContextMenuAction(id: Int): Boolean { onEdit(); return super.performContextMenuAction(id) }
    override fun commitCompletion(text: CompletionInfo?): Boolean { onEdit(); return super.commitCompletion(text) }
    override fun commitCorrection(correctionInfo: CorrectionInfo?): Boolean { onEdit(); return super.commitCorrection(correctionInfo) }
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
