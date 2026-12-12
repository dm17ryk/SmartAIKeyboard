package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.settings.FontPreviews.Status
import org.junit.Assert.assertEquals
import org.junit.Test

/** What a font card draws its letters in (#324): its own font, a preview, or a placeholder, never another font. */
class CardLettersTest {

    @Test
    fun `a font on the phone draws itself, whatever its preview`() {
        listOf(null, Status.LOADING, Status.READY, Status.FAILED).forEach {
            assertEquals(CardLetters.OWN, CardLetters.of(onPhone = true, preview = it))
        }
    }

    @Test
    fun `a cloud font draws its preview once it is there`() {
        assertEquals(CardLetters.PREVIEW, CardLetters.of(onPhone = false, preview = Status.READY))
    }

    @Test
    fun `a cloud font shows a placeholder while its preview is on its way`() {
        assertEquals(CardLetters.LOADING, CardLetters.of(onPhone = false, preview = null))
        assertEquals(CardLetters.LOADING, CardLetters.of(onPhone = false, preview = Status.LOADING))
    }

    @Test
    fun `a cloud font without a preview shows the cloud placeholder`() {
        assertEquals(CardLetters.NO_PREVIEW, CardLetters.of(onPhone = false, preview = Status.FAILED))
    }
}
