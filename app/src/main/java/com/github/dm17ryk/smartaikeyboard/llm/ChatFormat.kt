package com.github.dm17ryk.smartaikeyboard.llm

/**
 * How a model expects a conversation to be written. The native engine takes the finished text, so
 * the format lives here, per model, where it can be tested. The engine adds the start-of-text token.
 */
enum class ChatFormat {
    /** Gemma 4: `<|turn>role\n…<turn|>\n`, answer after `<|turn>model\n`. No thinking token, so no reasoning pass. */
    GEMMA4 {
        override fun prompt(system: String, user: String) =
            "<|turn>system\n${system.trim()}<turn|>\n<|turn>user\n${user.trim()}<turn|>\n<|turn>model\n"
    };

    abstract fun prompt(system: String, user: String): String

    /** The answer without any thinking block a model may still write, and without the end-of-turn marks. */
    fun clean(answer: String): String = answer
        .replace(THOUGHT, "")
        .replace("<turn|>", "")
        .trim()

    private companion object {
        val THOUGHT = Regex("<\\|channel>.*?(<channel\\|>|$)", RegexOption.DOT_MATCHES_ALL)
    }
}
