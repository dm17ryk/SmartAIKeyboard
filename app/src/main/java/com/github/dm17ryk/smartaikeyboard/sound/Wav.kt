package com.github.dm17ryk.smartaikeyboard.sound

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.roundToInt

/** Writes key sounds as WAV files (16-bit mono PCM), the form the sound player loads. */
object Wav {
    const val HEADER_BYTES = 44
    private const val BYTES_PER_SAMPLE = 2

    /** [samples] in -1..1 (anything beyond is clipped) as a complete WAV file at [rate]. */
    fun encode(samples: FloatArray, rate: Int = SAMPLE_RATE): ByteArray {
        val data = samples.size * BYTES_PER_SAMPLE
        val b = ByteBuffer.allocate(HEADER_BYTES + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1) // PCM, mono
            .putInt(rate).putInt(rate * BYTES_PER_SAMPLE).putShort(BYTES_PER_SAMPLE.toShort()).putShort(16)
        b.put("data".toByteArray()).putInt(data)
        for (s in samples) b.putShort((s.coerceIn(-1f, 1f) * Short.MAX_VALUE).roundToInt().toShort())
        return b.array()
    }
}
