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

    /**
     * The answer without any thinking block a model may still write, without the end-of-turn marks, and
     * without the blank around it ([tidy]): the line breaks and indents of a poem (#282) stay.
     */
    fun clean(answer: String): String = tidy(answer.replace(THOUGHT, "").replace("<turn|>", ""))

    companion object {
        private val THOUGHT = Regex("<\\|channel>.*?(<channel\\|>|$)", RegexOption.DOT_MATCHES_ALL)

        /**
         * [text] without the blank around it. One line is trimmed. Several lines (ASCII art #217, a poem
         * #282) keep their line breaks and the spaces before each line, the first one too, so rows stay
         * lined up and a stepped verse keeps its steps: only the blank lines before and the whitespace
         * after go.
         */
        fun tidy(text: String): String {
            val lines = text.replace("\r\n", "\n").trimEnd().split('\n')
            val first = lines.indexOfFirst { it.isNotBlank() }
            if (first < 0) return ""
            val kept = lines.drop(first)
            return if (kept.size == 1) kept[0].trim() else kept.joinToString("\n")
        }
    }
}
