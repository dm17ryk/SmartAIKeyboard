package com.github.dm17ryk.smartaikeyboard.llm

/**
 * A model the phone can download. The URL names a fixed revision and the checksum is checked after the
 * download, so the file cannot change under us. Q4_0 because the NPU only runs Q4_0 and Q8_0 (#131).
 */
data class LlmModel(
    val id: String,
    val title: String,
    val url: String,
    val fileName: String,
    val sizeBytes: Long,
    val sha256: String,
    val format: ChatFormat,
    val license: String,
) {
    companion object {
        /** Gemma 4 E4B: the bake-off winner for styles and translation on the phone (#127). */
        val GEMMA4_E4B = LlmModel(
            id = "gemma-4-e4b-q4_0",
            title = "Gemma 4 E4B",
            url = "https://huggingface.co/unsloth/gemma-4-E4B-it-GGUF/resolve/" +
                "bfc15c382204943c3a8fff0c750b94ae2364d7a3/gemma-4-E4B-it-Q4_0.gguf",
            fileName = "gemma-4-E4B-it-Q4_0.gguf",
            sizeBytes = 4_836_002_944L,
            sha256 = "4a403d2e4d80281063e4f517b1c061ded8476b4011a4fc2ba7dbff707075547e",
            format = ChatFormat.GEMMA4,
            license = "Apache 2.0",
        )

        val ALL = listOf(GEMMA4_E4B)

        fun byId(id: String?) = ALL.firstOrNull { it.id == id }
    }
}
