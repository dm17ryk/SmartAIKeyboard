package com.github.dm17ryk.smartaikeyboard.ime

import android.text.InputType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PadKindTest {

    @Test
    fun `number phone and date fields get their digit pad`() {
        assertEquals(PadKind.NUMBER, PadKind.forInputType(InputType.TYPE_CLASS_NUMBER))
        assertEquals(
            PadKind.NUMBER,
            PadKind.forInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL or InputType.TYPE_NUMBER_FLAG_SIGNED),
        )
        // A PIN: a number field with the password variation still gets the pad.
        assertEquals(PadKind.NUMBER, PadKind.forInputType(InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD))
        assertEquals(PadKind.PHONE, PadKind.forInputType(InputType.TYPE_CLASS_PHONE))
        assertEquals(PadKind.DATETIME, PadKind.forInputType(InputType.TYPE_CLASS_DATETIME))
        assertEquals(PadKind.DATETIME, PadKind.forInputType(InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME))
    }

    @Test
    fun `text fields keep the letters`() {
        assertNull(PadKind.forInputType(InputType.TYPE_CLASS_TEXT))
        assertNull(PadKind.forInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD))
        assertNull(PadKind.forInputType(InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS))
        assertNull(PadKind.forInputType(InputType.TYPE_NULL))
    }
}
