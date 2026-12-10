package com.github.dm17ryk.smartaikeyboard.ime

import android.view.KeyEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditKeysTest {
    private val shift = KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON
    private val ctrl = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON

    @Test
    fun `arrows, Home and End send plain keys while Select is off`() {
        assertEquals(EditKey(KeyEvent.KEYCODE_DPAD_LEFT), EditKeys.keyFor(EditAction.LEFT, selecting = false))
        assertEquals(EditKey(KeyEvent.KEYCODE_DPAD_RIGHT), EditKeys.keyFor(EditAction.RIGHT, selecting = false))
        assertEquals(EditKey(KeyEvent.KEYCODE_DPAD_UP), EditKeys.keyFor(EditAction.UP, selecting = false))
        assertEquals(EditKey(KeyEvent.KEYCODE_DPAD_DOWN), EditKeys.keyFor(EditAction.DOWN, selecting = false))
        assertEquals(EditKey(KeyEvent.KEYCODE_MOVE_HOME), EditKeys.keyFor(EditAction.HOME, selecting = false))
        assertEquals(EditKey(KeyEvent.KEYCODE_MOVE_END), EditKeys.keyFor(EditAction.END, selecting = false))
    }

    @Test
    fun `with Select on, moves hold Shift`() {
        for (action in listOf(EditAction.LEFT, EditAction.RIGHT, EditAction.UP, EditAction.DOWN, EditAction.HOME, EditAction.END)) {
            assertEquals(action.name, shift, EditKeys.keyFor(action, selecting = true)?.meta)
        }
    }

    @Test
    fun `undo is Ctrl+Z and redo Ctrl+Shift+Z, whatever Select is`() {
        for (selecting in listOf(false, true)) {
            assertEquals(EditKey(KeyEvent.KEYCODE_Z, ctrl), EditKeys.keyFor(EditAction.UNDO, selecting))
            assertEquals(EditKey(KeyEvent.KEYCODE_Z, ctrl or shift), EditKeys.keyFor(EditAction.REDO, selecting))
            assertEquals(EditKey(KeyEvent.KEYCODE_DEL), EditKeys.keyFor(EditAction.BACKSPACE, selecting))
        }
    }

    @Test
    fun `copy, cut, paste and select all are editor commands, not keys`() {
        assertEquals(EditMenu.SELECT_ALL, EditKeys.menuFor(EditAction.SELECT_ALL))
        assertEquals(EditMenu.COPY, EditKeys.menuFor(EditAction.COPY))
        assertEquals(EditMenu.CUT, EditKeys.menuFor(EditAction.CUT))
        assertEquals(EditMenu.PASTE, EditKeys.menuFor(EditAction.PASTE))
        for (action in listOf(EditAction.SELECT_ALL, EditAction.COPY, EditAction.CUT, EditAction.PASTE, EditAction.SELECT)) {
            assertNull(action.name, EditKeys.keyFor(action, selecting = false))
        }
    }

    @Test
    fun `every button either sends a key, runs a command, or is Select`() {
        for (action in EditAction.entries) {
            val key = EditKeys.keyFor(action, selecting = false)
            val menu = EditKeys.menuFor(action)
            assertTrue(action.name, (key != null) xor (menu != null) || action == EditAction.SELECT)
        }
    }

    @Test
    fun `a plain key is one down and one up`() {
        val key = EditKey(KeyEvent.KEYCODE_DPAD_LEFT)
        assertEquals(
            listOf(KeyStroke(true, KeyEvent.KEYCODE_DPAD_LEFT, 0), KeyStroke(false, KeyEvent.KEYCODE_DPAD_LEFT, 0)),
            EditKeys.strokes(key),
        )
    }

    @Test
    fun `Shift goes down before the key and comes up after it`() {
        val key = EditKey(KeyEvent.KEYCODE_DPAD_RIGHT, shift)
        assertEquals(
            listOf(
                KeyStroke(true, KeyEvent.KEYCODE_SHIFT_LEFT, shift),
                KeyStroke(true, KeyEvent.KEYCODE_DPAD_RIGHT, shift),
                KeyStroke(false, KeyEvent.KEYCODE_DPAD_RIGHT, shift),
                KeyStroke(false, KeyEvent.KEYCODE_SHIFT_LEFT, 0),
            ),
            EditKeys.strokes(key),
        )
    }

    @Test
    fun `redo presses Ctrl then Shift and lets them go in reverse`() {
        val both = ctrl or shift
        assertEquals(
            listOf(
                KeyStroke(true, KeyEvent.KEYCODE_CTRL_LEFT, ctrl),
                KeyStroke(true, KeyEvent.KEYCODE_SHIFT_LEFT, both),
                KeyStroke(true, KeyEvent.KEYCODE_Z, both),
                KeyStroke(false, KeyEvent.KEYCODE_Z, both),
                KeyStroke(false, KeyEvent.KEYCODE_SHIFT_LEFT, ctrl),
                KeyStroke(false, KeyEvent.KEYCODE_CTRL_LEFT, 0),
            ),
            EditKeys.strokes(EditKeys.keyFor(EditAction.REDO, selecting = false)!!),
        )
    }

    @Test
    fun `Select switches, Select all turns it on, edits turn it off`() {
        assertTrue(EditKeys.selectingAfter(EditAction.SELECT, false))
        assertFalse(EditKeys.selectingAfter(EditAction.SELECT, true))
        assertTrue(EditKeys.selectingAfter(EditAction.SELECT_ALL, false))
        for (action in listOf(EditAction.CUT, EditAction.PASTE, EditAction.BACKSPACE, EditAction.UNDO, EditAction.REDO)) {
            assertFalse(action.name, EditKeys.selectingAfter(action, true))
        }
    }

    @Test
    fun `arrows and Copy keep Select as it is`() {
        for (selecting in listOf(false, true)) {
            for (action in listOf(EditAction.LEFT, EditAction.DOWN, EditAction.HOME, EditAction.END, EditAction.COPY)) {
                assertEquals(action.name, selecting, EditKeys.selectingAfter(action, selecting))
            }
        }
    }

    @Test
    fun `arrows and Backspace repeat, the other buttons do not`() {
        val repeating = EditAction.entries.filter { it.repeats }.toSet()
        assertEquals(
            setOf(EditAction.LEFT, EditAction.RIGHT, EditAction.UP, EditAction.DOWN, EditAction.BACKSPACE),
            repeating,
        )
    }

    @Test
    fun `a held button waits, then repeats, then speeds up`() {
        assertEquals(EditKeys.FIRST_REPEAT_MS, EditKeys.repeatDelayMs(0))
        assertEquals(EditKeys.REPEAT_MS, EditKeys.repeatDelayMs(1))
        assertEquals(EditKeys.REPEAT_MS, EditKeys.repeatDelayMs(EditKeys.FAST_AFTER - 1))
        assertEquals(EditKeys.FAST_REPEAT_MS, EditKeys.repeatDelayMs(EditKeys.FAST_AFTER))
        assertTrue(EditKeys.FIRST_REPEAT_MS > EditKeys.REPEAT_MS && EditKeys.REPEAT_MS > EditKeys.FAST_REPEAT_MS)
    }
}
