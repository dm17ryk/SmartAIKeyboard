package com.github.dm17ryk.smartaikeyboard.sound

import org.junit.Assert.assertEquals
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

class WavTest {

    @Test
    fun `header describes 16-bit mono PCM at the given rate`() {
        val bytes = Wav.encode(FloatArray(10), 48_000)
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals("RIFF", String(bytes, 0, 4))
        assertEquals(bytes.size - 8, b.getInt(4))
        assertEquals("WAVEfmt ", String(bytes, 8, 8))
        assertEquals(1, b.getShort(20).toInt()) // PCM
        assertEquals(1, b.getShort(22).toInt()) // mono
        assertEquals(48_000, b.getInt(24))
        assertEquals(96_000, b.getInt(28))
        assertEquals(16, b.getShort(34).toInt())
        assertEquals("data", String(bytes, 36, 4))
        assertEquals(20, b.getInt(40))
        assertEquals(Wav.HEADER_BYTES + 20, bytes.size)
    }

    @Test
    fun `samples are scaled and anything beyond full scale is clipped`() {
        val b = ByteBuffer.wrap(Wav.encode(floatArrayOf(0f, 1f, -1f, 2f, -3f, 0.5f))).order(ByteOrder.LITTLE_ENDIAN)
        val s = (0 until 6).map { b.getShort(Wav.HEADER_BYTES + 2 * it).toInt() }
        assertEquals(listOf(0, 32767, -32767, 32767, -32767, 16384), s)
    }
}
