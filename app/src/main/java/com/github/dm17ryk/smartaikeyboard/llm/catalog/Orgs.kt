package com.github.dm17ryk.smartaikeyboard.llm.catalog

/**
 * The model makers' names on Hugging Face and the names the Org filter shows for them (#327). The
 * filter's list itself comes from the catalogue ([CatalogQuery.orgOptions]); this only spells the
 * well-known makers the way people know them. An unknown maker shows as its Hugging Face name.
 */
object Orgs {
    private val LABELS = mapOf(
        "openbmb" to "OpenBMB",
        "qwen" to "Qwen",
        "meta-llama" to "Llama (Meta)",
        "google" to "Google",
        "microsoft" to "Microsoft",
        "mistralai" to "Mistral",
        "deepseek-ai" to "DeepSeek",
        "huggingfacetb" to "Hugging Face",
        "nvidia" to "NVIDIA",
        "liquidai" to "Liquid AI",
        "ibm-granite" to "IBM Granite",
        "allenai" to "Allen AI",
        "zai-org" to "Z.ai",
        "thudm" to "Z.ai",
        "tiiuae" to "TII Falcon",
    )

    fun label(maker: String): String = LABELS[maker.lowercase()] ?: maker

    /** Whether [author] is a known model maker: its own repository of GGUF files is an official one. */
    fun isMaker(author: String): Boolean = author.lowercase() in LABELS
}
