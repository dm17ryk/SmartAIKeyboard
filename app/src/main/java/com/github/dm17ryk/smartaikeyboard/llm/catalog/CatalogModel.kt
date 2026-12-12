package com.github.dm17ryk.smartaikeyboard.llm.catalog

/**
 * One model of the Hugging Face catalogue (#327): a public repository of GGUF text model files, as
 * the models list call describes it. The files and their exact sizes come later, from the model's
 * own call ([ModelDetails]).
 */
data class CatalogModel(
    /** "bartowski/Qwen2.5-1.5B-Instruct-GGUF". */
    val repo: String,
    val downloads: Long,
    val likes: Long,
    /** When the repository was made, ms since 1970; 0 when not known. */
    val createdAt: Long,
    /** The parameter count from the GGUF header Hugging Face read; 0 when not known. */
    val parameters: Long,
    val architecture: String,
    val contextLength: Long,
    /** Whether its GGUF has a chat template: without one it is a base model the keyboard cannot talk to. */
    val hasChatTemplate: Boolean,
    /** The quantisations its files come in, in the order the repository lists them. */
    val quants: List<String>,
    /** The maker's Hugging Face name: the base model's owner, else the repository's ("Qwen", "meta-llama"). */
    val maker: String,
    val license: String,
    /** Hugging Face asks for an account (and the maker's terms) before it hands out the files. */
    val gated: Boolean,
    val kind: ModelKind,
    /** "vision", "tools", "thinking": what the model can do besides text. */
    val tags: List<String>,
) {
    /** The repository's owner ("bartowski"). */
    val author: String get() = repo.substringBefore('/')

    /** The name a person reads: the repository's name without "-GGUF" and dashes ("Qwen2.5 1.5B Instruct"). */
    val name: String get() = displayName(repo.substringAfter('/'))

    val source: Source get() = Source.of(author, maker, repo)

    /** The maker as the Org filter names it ("Llama (Meta)"). */
    val makerLabel: String get() = Orgs.label(maker)

    val pageUrl: String get() = "${HfApi.SITE}/$repo"

    companion object {
        private val GGUF_SUFFIX = Regex("(?i)[-_.]?gguf$")

        /** A re-uploader's "<maker's org>_" in front of the name, as in "microsoft_Phi-4-mini-instruct". */
        private val ORG_PREFIX = Regex("^[a-z]+(?:-[a-z]+)*_(?=[A-Za-z])")

        /** "Qwen2.5-1.5B-Instruct-GGUF" to "Qwen2.5 1.5B Instruct"; "microsoft_Phi-4-mini" to "Phi 4 mini". */
        fun displayName(repoName: String): String =
            repoName.replace(GGUF_SUFFIX, "").replace(ORG_PREFIX, "").replace('-', ' ').replace('_', ' ').trim()
                .ifEmpty { repoName }
    }
}

/** What a model is for, as the Type filter splits them. Text models only run in the keyboard. */
enum class ModelKind(val label: String) {
    TEXT("Text"),
    /** It also reads pictures (it ships a vision projector); the keyboard runs only its text part. */
    VISION("Vision"),
    CODE("Code"),
}

/**
 * Who made the files, as Off Grid AI tells them apart: LM Studio's own quantisations, the model
 * maker's own repository, a repository we tested, and everyone else.
 */
enum class Source(val label: String) {
    LM_STUDIO("LM Studio"),
    OFFICIAL("Official"),
    VERIFIED("Verified"),
    COMMUNITY("Community");

    companion object {
        /** LM Studio's repositories of GGUF files. */
        val LM_STUDIO_AUTHORS = setOf("lmstudio-community", "lmstudio-ai")

        /**
         * Repositories whose files the keyboard was tested with. Only the default model's so far; a
         * repository joins once its model ran the styles and translation well on a phone.
         */
        val TESTED_REPOS = setOf("unsloth/gemma-4-E4B-it-GGUF")

        fun of(author: String, maker: String, repo: String): Source = when {
            repo in TESTED_REPOS -> VERIFIED
            author in LM_STUDIO_AUTHORS -> LM_STUDIO
            author.equals(maker, ignoreCase = true) || Orgs.isMaker(author) -> OFFICIAL
            else -> COMMUNITY
        }
    }
}

/** A downloadable file of a model: one quantisation. */
data class ModelFile(
    /** Its path in the repository ("Qwen2.5-1.5B-Instruct-Q4_K_M.gguf"). */
    val path: String,
    val sizeBytes: Long,
    val quant: String,
    /** Its SHA-256 from Hugging Face's large-file storage, lowercase hex; null when not given. */
    val sha256: String?,
)

/** A model's own page: its revision, license and files, from the per-model call. */
data class ModelDetails(
    val repo: String,
    /** The commit the files are read at: downloads are pinned to it, so a file cannot change under a resume. */
    val revision: String,
    val license: String,
    val gated: Boolean,
    val files: List<ModelFile>,
) {
    /** The link a file downloads from, at [revision]. */
    fun url(file: ModelFile): String = HfApi.fileUrl(repo, revision, file.path)
}
