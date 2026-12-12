package com.github.dm17ryk.smartaikeyboard.llm.catalog

import java.io.ByteArrayInputStream

/** Catalogue models, answers and a fake network for the tests (#327). Nothing here goes on the network. */
internal object CatalogFixtures {
    const val BILLION = 1_000_000_000L
    const val GB = 1L shl 30

    fun model(
        repo: String,
        downloads: Long = 100,
        likes: Long = 10,
        createdAt: Long = 0,
        parameters: Long = BILLION,
        template: Boolean = true,
        quants: List<String> = listOf("Q4_K_M", "Q8_0"),
        maker: String = repo.substringBefore('/'),
        gated: Boolean = false,
        kind: ModelKind = ModelKind.TEXT,
        tags: List<String> = emptyList(),
    ) = CatalogModel(
        repo = repo, downloads = downloads, likes = likes, createdAt = createdAt, parameters = parameters,
        architecture = "llama", contextLength = 4096, hasChatTemplate = template, quants = quants, maker = maker,
        license = "apache-2.0", gated = gated, kind = kind, tags = tags,
    )

    /** A fake answer: [code], [body] and lower-case [headers]. */
    fun response(code: Int, body: ByteArray = ByteArray(0), headers: Map<String, String> = emptyMap()) =
        HttpResponse(code, headers.mapKeys { it.key.lowercase() }, ByteArrayInputStream(body))

    fun response(code: Int, body: String) = response(code, body.toByteArray())

    /** The models list call's answer with one entry per JSON object in [models]. */
    fun listBody(vararg models: String) = models.joinToString(",", "[", "]")

    /** One list entry: a Qwen GGUF repository with a chat template and two quantisations. */
    fun qwenEntry(id: String = "bartowski/Qwen2.5-1.5B-Instruct-GGUF", downloads: Long = 5000) = """
        {"id":"$id","downloads":$downloads,"likes":42,"createdAt":"2024-09-19T10:20:30.000Z",
         "tags":["gguf","text-generation","license:apache-2.0"],
         "gguf":{"total":1543714304,"architecture":"qwen2","context_length":32768,"chat_template":"{% for m in messages %}<|im_start|>{{ m.role }}{% endfor %}"},
         "siblings":[{"rfilename":"README.md"},{"rfilename":"Qwen2.5-1.5B-Instruct-Q4_K_M.gguf"},{"rfilename":"Qwen2.5-1.5B-Instruct-Q8_0.gguf"}],
         "gated":false,"cardData":{"license":"apache-2.0","base_model":"Qwen/Qwen2.5-1.5B-Instruct"}}
    """.trimIndent()
}
