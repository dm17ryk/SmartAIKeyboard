package com.github.dm17ryk.smartaikeyboard.ime

import android.view.KeyEvent

/** A button of the editing panel (#28). Holding a button that [repeats] repeats it, like a held key. */
enum class EditAction(val repeats: Boolean = false) {
    LEFT(true), RIGHT(true), UP(true), DOWN(true), HOME, END,
    SELECT, SELECT_ALL, COPY, CUT, PASTE, UNDO, REDO, BACKSPACE(true),
}

/** The editor's own commands, run with InputConnection.performContextMenuAction. */
enum class EditMenu { SELECT_ALL, COPY, CUT, PASTE }

/** One key the panel sends: an Android key code and the modifiers held with it (a KeyEvent meta state). */
data class EditKey(val keyCode: Int, val meta: Int = 0)

/** One key event of a press: down or up, the key code, and the meta state at that moment. */
data class KeyStroke(val down: Boolean, val keyCode: Int, val meta: Int)

/**
 * What the editing panel's buttons do, pure so it can be tested. KeyEvent's constants are plain
 * numbers, fixed at compile time; nothing here calls Android.
 *
 * Arrows, Home and End are sent as key events, so every editor moves by its own rules (lines, words
 * wrapped on screen, right-to-left text). With Select on they are sent with Shift held, which extends
 * the selection. Shift and Ctrl are pressed as keys of their own around the key: a text field reads
 * Shift from its own key state, while web pages read the key's meta state; this way both see it.
 */
object EditKeys {
    /** Holding an arrow or Backspace: the first repeat comes after this, ... */
    const val FIRST_REPEAT_MS = 400L
    /** ... then one every this often, ... */
    const val REPEAT_MS = 60L
    /** ... and faster after [FAST_AFTER] repeats, to cross long text. */
    const val FAST_REPEAT_MS = 30L
    const val FAST_AFTER = 20

    private const val SHIFT = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
    private const val CTRL = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON

    /** The editor command a button runs, or null for a button that sends a key. */
    fun menuFor(action: EditAction): EditMenu? = when (action) {
        EditAction.SELECT_ALL -> EditMenu.SELECT_ALL
        EditAction.COPY -> EditMenu.COPY
        EditAction.CUT -> EditMenu.CUT
        EditAction.PASTE -> EditMenu.PASTE
        else -> null
    }

    /**
     * The key a button sends, or null when it sends none (Select, and the editor commands). Undo is
     * Ctrl+Z and Redo Ctrl+Shift+Z, the shortcuts Android's text fields and browsers know; only one
     * redo shortcut is sent, since an app that knows two would redo twice.
     */
    fun keyFor(action: EditAction, selecting: Boolean): EditKey? {
        val move = if (selecting) SHIFT else 0
        return when (action) {
            EditAction.LEFT -> EditKey(KeyEvent.KEYCODE_DPAD_LEFT, move)
            EditAction.RIGHT -> EditKey(KeyEvent.KEYCODE_DPAD_RIGHT, move)
            EditAction.UP -> EditKey(KeyEvent.KEYCODE_DPAD_UP, move)
            EditAction.DOWN -> EditKey(KeyEvent.KEYCODE_DPAD_DOWN, move)
            EditAction.HOME -> EditKey(KeyEvent.KEYCODE_MOVE_HOME, move)
            EditAction.END -> EditKey(KeyEvent.KEYCODE_MOVE_END, move)
            EditAction.UNDO -> EditKey(KeyEvent.KEYCODE_Z, CTRL)
            EditAction.REDO -> EditKey(KeyEvent.KEYCODE_Z, CTRL or SHIFT)
            EditAction.BACKSPACE -> EditKey(KeyEvent.KEYCODE_DEL)
            EditAction.SELECT, EditAction.SELECT_ALL, EditAction.COPY, EditAction.CUT, EditAction.PASTE -> null
        }
    }

    /**
     * The key events for [key]: its modifiers go down first (Ctrl, then Shift), then the key goes
     * down and up, then the modifiers come up in reverse order. Each event carries the modifiers
     * held at that moment, as a hardware keyboard reports them.
     */
    fun strokes(key: EditKey): List<KeyStroke> {
        val mods = buildList {
            if ((key.meta and CTRL) != 0) add(KeyEvent.KEYCODE_CTRL_LEFT to CTRL)
            if ((key.meta and SHIFT) != 0) add(KeyEvent.KEYCODE_SHIFT_LEFT to SHIFT)
        }
        val downs = mods.runningFold(0) { held, (_, bits) -> held or bits }.drop(1)
        val ups = mods.asReversed().runningFold(key.meta) { held, (_, bits) -> held and bits.inv() }.drop(1)
        return mods.mapIndexed { i, (code, _) -> KeyStroke(true, code, downs[i]) } +
            KeyStroke(true, key.keyCode, key.meta) +
            KeyStroke(false, key.keyCode, key.meta) +
            mods.asReversed().mapIndexed { i, (code, _) -> KeyStroke(false, code, ups[i]) }
    }

    /**
     * Whether Select is on after [action]. Select switches it; Select all turns it on, so the arrows
     * then change the selection; an edit that removes or replaces the selection turns it off. Copy
     * and the arrows leave it as it is.
     */
    fun selectingAfter(action: EditAction, selecting: Boolean): Boolean = when (action) {
        EditAction.SELECT -> !selecting
        EditAction.SELECT_ALL -> true
        EditAction.CUT, EditAction.PASTE, EditAction.BACKSPACE, EditAction.UNDO, EditAction.REDO -> false
        else -> selecting
    }

    /** How long to wait before the next repeat of a held button, after [repeats] repeats so far. */
    fun repeatDelayMs(repeats: Int): Long = when {
        repeats <= 0 -> FIRST_REPEAT_MS
        repeats < FAST_AFTER -> REPEAT_MS
        else -> FAST_REPEAT_MS
    }
}
