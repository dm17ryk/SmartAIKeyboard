package com.github.dm17ryk.smartaikeyboard.llm

/**
 * How a model expects a conversation to be written. The native engine takes the finished text, so
 * the format lives here, per model, where it can be tested. The engine adds the start-of-text token.
 *
 * Gemma 4 (the default model) has its own; a model the user adds (#327) gets the format its GGUF's
 * chat template names ([forTemplate]). The prebuilt native libraries have no chat-template call, so
 * the template is recognised by its markers here, and a model whose template is none of these is
 * refused with a message instead of being fed text it cannot read.
 */
enum class ChatFormat(
    /** Shown on the Models page. */
    val label: String,
    /** End-of-turn marks a model may still write before the engine stops; [clean] removes them. */
    private val ends: List<String>,
) {
    /** Gemma 4: `<|turn>role\n…<turn|>\n`, answer after `<|turn>model\n`. No thinking token, so no reasoning pass. */
    GEMMA4("Gemma 4", listOf("<turn|>")) {
        override fun prompt(system: String, user: String) =
            "<|turn>system\n${system.trim()}<turn|>\n<|turn>user\n${user.trim()}<turn|>\n<|turn>model\n"
    },

    /** Gemma 2 and 3: no system turn, so the instructions open the user's turn. */
    GEMMA("Gemma", listOf("<end_of_turn>")) {
        override fun prompt(system: String, user: String) =
            "<start_of_turn>user\n${system.trim()}\n\n${user.trim()}<end_of_turn>\n<start_of_turn>model\n"
    },

    /** ChatML: Qwen, SmolLM, many fine-tunes. */
    CHATML("ChatML", listOf("<|im_end|>", "<|endoftext|>")) {
        override fun prompt(system: String, user: String) = chatMl(system, user)
    },

    /**
     * ChatML with a thinking pass (Qwen 3 and the like): the empty thought their own template writes
     * when thinking is off, so the answer comes at once and the length limit is not spent on reasoning.
     */
    CHATML_NO_THINK("ChatML, thinking off", listOf("<|im_end|>", "<|endoftext|>")) {
        override fun prompt(system: String, user: String) = chatMl(system, user) + "<think>\n\n</think>\n\n"
    },

    /** Llama 3.x. */
    LLAMA3("Llama 3", listOf("<|eot_id|>", "<|end_of_text|>")) {
        override fun prompt(system: String, user: String) =
            "<|start_header_id|>system<|end_header_id|>\n\n${system.trim()}<|eot_id|>" +
                "<|start_header_id|>user<|end_header_id|>\n\n${user.trim()}<|eot_id|>" +
                "<|start_header_id|>assistant<|end_header_id|>\n\n"
    },

    /** Phi-3, Phi-3.5 and Phi-4-mini. */
    PHI3("Phi 3", listOf("<|end|>", "<|endoftext|>")) {
        override fun prompt(system: String, user: String) =
            "<|system|>\n${system.trim()}<|end|>\n<|user|>\n${user.trim()}<|end|>\n<|assistant|>\n"
    },

    /** Phi-4: ChatML with `<|im_sep|>` after the role. */
    PHI4("Phi 4", listOf("<|im_end|>", "<|endoftext|>")) {
        override fun prompt(system: String, user: String) =
            "<|im_start|>system<|im_sep|>${system.trim()}<|im_end|>" +
                "<|im_start|>user<|im_sep|>${user.trim()}<|im_end|><|im_start|>assistant<|im_sep|>"
    },

    /** Mistral's `[INST]`: no system turn, so the instructions open the user's. */
    MISTRAL("Mistral", listOf("</s>")) {
        override fun prompt(system: String, user: String) = "[INST] ${system.trim()}\n\n${user.trim()}[/INST]"
    },

    /** Llama 2: `[INST]` with a `<<SYS>>` block. */
    LLAMA2("Llama 2", listOf("</s>")) {
        override fun prompt(system: String, user: String) =
            "[INST] <<SYS>>\n${system.trim()}\n<</SYS>>\n\n${user.trim()} [/INST]"
    },

    /** DeepSeek (V3, R1 and its distills): full-width bars in the markers. */
    DEEPSEEK("DeepSeek", listOf("<｜end▁of▁sentence｜>")) {
        override fun prompt(system: String, user: String) = "${system.trim()}<｜User｜>${user.trim()}<｜Assistant｜>"
    };

    abstract fun prompt(system: String, user: String): String

    /**
     * The answer without any thinking block a model may still write, without the end-of-turn marks, and
     * without the blank around it ([tidy]): the line breaks and indents of a poem (#282) stay.
     */
    fun clean(answer: String): String {
        var text = answer.replace(THOUGHT, "").replace(THINK, "")
        ends.forEach { text = text.replace(it, "") }
        return tidy(text)
    }

    companion object {
        private val THOUGHT = Regex("<\\|channel>.*?(<channel\\|>|$)", RegexOption.DOT_MATCHES_ALL)
        private val THINK = Regex("<think>.*?(</think>|$)", RegexOption.DOT_MATCHES_ALL)

        private fun chatMl(system: String, user: String) =
            "<|im_start|>system\n${system.trim()}<|im_end|>\n<|im_start|>user\n${user.trim()}<|im_end|>\n<|im_start|>assistant\n"

        /**
         * The format for a model whose GGUF says [architecture] and holds [template] (its
         * `tokenizer.chat_template`, a Jinja text), or null when it is none the keyboard can write:
         * running such a model would only give garbage. Recognised by the template's own markers, the way
         * llama.cpp's template detection does; Gemma 4 by its architecture too.
         */
        fun forTemplate(architecture: String?, template: String?): ChatFormat? {
            val arch = architecture.orEmpty().lowercase()
            val t = template.orEmpty()
            return when {
                arch.startsWith("gemma4") || "<|turn>" in t -> GEMMA4
                t.isBlank() -> null
                "<start_of_turn>" in t -> GEMMA
                "<|start_header_id|>" in t && "<|end_header_id|>" in t -> LLAMA3
                "<|im_sep|>" in t -> PHI4
                "<|im_start|>" in t -> if ("<think>" in t) CHATML_NO_THINK else CHATML
                "<|assistant|>" in t && "<|end|>" in t -> PHI3
                "<｜Assistant｜>" in t || "<｜User｜>" in t -> DEEPSEEK
                "[INST]" in t && "<<SYS>>" in t -> LLAMA2
                "[INST]" in t -> MISTRAL
                else -> null
            }
        }

        fun byName(name: String?): ChatFormat? = entries.firstOrNull { it.name == name }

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
