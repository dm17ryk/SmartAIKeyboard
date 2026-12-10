package com.github.dm17ryk.smartaikeyboard.ime

import android.text.InputType
import androidx.annotation.XmlRes
import com.github.dm17ryk.smartaikeyboard.R

/** The digit pad a field asks for (#146): number, phone or date fields open with digits, not letters. */
enum class PadKind(@XmlRes val layout: Int) {
    NUMBER(R.xml.pad_number),
    PHONE(R.xml.pad_phone),
    DATETIME(R.xml.pad_datetime);

    companion object {
        /** The pad for a field of [inputType] (EditorInfo.inputType), or null for a text field. */
        fun forInputType(inputType: Int): PadKind? = when (inputType and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER -> NUMBER
            InputType.TYPE_CLASS_PHONE -> PHONE
            InputType.TYPE_CLASS_DATETIME -> DATETIME
            else -> null
        }
    }
}
