package com.github.dm17ryk.smartaikeyboard.translate

/**
 * The exact encoders as a [Translator] (#150): the answer comes at once, in the same call, from a plain
 * table. Nothing is loaded, downloaded or sent. [note] is what the status line shows next to the answer.
 */
class EncoderTranslator(private val note: String) : Translator {
    override fun translate(from: String?, to: String, text: String, listener: Translator.Listener) {
        val encoder = Encoder.of(to)
        if (encoder == null) {
            listener.onError("$to is not an encoder.")
            return
        }
        listener.onDone(encoder.encode(text.trim()), note)
    }

    /** Each run ends within its own call, so there is never one to stop. */
    override fun cancel() = Unit

    override fun close() = Unit
}
