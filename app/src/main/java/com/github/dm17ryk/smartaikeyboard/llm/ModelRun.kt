package com.github.dm17ryk.smartaikeyboard.llm

/**
 * One model, ready to be asked (#341): [entry], its file's [path], the [format] its prompts are written
 * in and the [contextTokens] it was trained for (0: unknown; LlmService caps it). From
 * [ModelRegistry.runOf], so every caller runs a model the same way.
 */
data class ModelRun(
    val entry: ModelEntry,
    val path: String,
    val format: ChatFormat,
    val contextTokens: Int,
)
