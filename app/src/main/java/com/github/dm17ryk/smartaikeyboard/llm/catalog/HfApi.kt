package com.github.dm17ryk.smartaikeyboard.llm.catalog

import com.github.dm17ryk.smartaikeyboard.llm.Gguf
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Hugging Face's public API, as Off Grid AI uses it (#327): the models list call for public GGUF text
 * models, and the per-model call that gives each file's size and SHA-256. No account is needed; the
 * optional token ([HfToken]) only opens gated models. Nothing about the user is sent: the requests
 * carry fixed parameters and the name of the model looked at.
 */
object HfApi {
    const val SITE = "https://huggingface.co"
    private const val API = "$SITE/api/models"

    /** How many models the catalogue keeps: the most downloaded ones. */
    const val LIST_LIMIT = 150

    /** The fields the list call returns for each model (`expand[]`). */
    private val LIST_FIELDS = listOf("downloads", "likes", "createdAt", "tags", "gguf", "siblings", "gated", "cardData")

    /** The list call: public GGUF text-generation models, most downloaded first. */
    val listUrl: String = "$API?filter=gguf&pipeline_tag=text-generation&sort=downloads&direction=-1&limit=$LIST_LIMIT&" +
        LIST_FIELDS.joinToString("&") { "expand%5B%5D=$it" }

    /** The per-model call, with file sizes and hashes. */
    fun detailsUrl(repo: String): String = "$API/${path(repo)}?blobs=true"

    /** A file's download link at [revision]. */
    fun fileUrl(repo: String, revision: String, path: String): String = "$SITE/${path(repo)}/resolve/$revision/${path(path)}"

    fun list(client: HttpClient): List<CatalogModel> = parseList(get(client, listUrl))

    fun details(client: HttpClient, repo: String): ModelDetails =
        parseDetails(repo, get(client, detailsUrl(repo))) ?: throw IOException("unreadable model page")

    /** The body of a successful GET; an [IOException] for any other answer. */
    fun get(client: HttpClient, url: String): String = client.open(HttpRequest(url, mapOf("Accept" to "application/json"))).use { r ->
        if (r.code != 200) throw IOException("HTTP ${r.code}")
        r.text()
    }

    /** The models list call's answer, read; models it cannot read are left out. Throws on a broken body. */
    fun parseList(body: String): List<CatalogModel> {
        val array = try {
            JSONArray(body)
        } catch (e: JSONException) {
            throw IOException("unreadable list", e)
        }
        return (0 until array.length()).mapNotNull { array.optJSONObject(it)?.let(::parseModel) }
    }

    /** One model of the list, or null when it has no name or no GGUF model file. */
    internal fun parseModel(o: JSONObject): CatalogModel? {
        val repo = o.optString("id").takeIf { '/' in it } ?: return null
        val files = strings(o.optJSONArray("siblings")) { it.optString("rfilename") }
        val modelFiles = files.filter(::isModelFile)
        if (modelFiles.isEmpty()) return null
        val gguf = o.optJSONObject("gguf")
        val template = gguf?.optString("chat_template").orEmpty()
        val tags = strings(o.optJSONArray("tags"))
        val card = o.optJSONObject("cardData")
        val capabilities = capabilities(tags, template, files)
        return CatalogModel(
            repo = repo,
            downloads = o.optLong("downloads"),
            likes = o.optLong("likes"),
            createdAt = time(o.optString("createdAt")),
            parameters = gguf?.optLong("total") ?: 0,
            architecture = gguf?.optString("architecture").orEmpty(),
            contextLength = gguf?.optLong("context_length") ?: 0,
            hasChatTemplate = template.isNotBlank(),
            quants = modelFiles.mapNotNull(Gguf::quantInName).distinct(),
            maker = baseOwner(card) ?: repo.substringBefore('/'),
            license = license(card, tags),
            gated = gated(o),
            kind = when {
                "vision" in capabilities -> ModelKind.VISION
                CODE.containsMatchIn(repo.substringAfter('/')) -> ModelKind.CODE
                else -> ModelKind.TEXT
            },
            tags = capabilities,
        )
    }

    /** The per-model call's answer: its revision, license and model files; null when unreadable. */
    fun parseDetails(repo: String, body: String): ModelDetails? {
        val o = try {
            JSONObject(body)
        } catch (e: JSONException) {
            return null
        }
        val revision = o.optString("sha").takeIf { REVISION.matches(it) } ?: return null
        val siblings = o.optJSONArray("siblings") ?: JSONArray()
        val files = (0 until siblings.length()).mapNotNull { siblings.optJSONObject(it)?.let(::parseFile) }
        return ModelDetails(repo, revision, license(o.optJSONObject("cardData"), strings(o.optJSONArray("tags"))), gated(o), files)
    }

    /** One file of the per-model call, or null when it is not a whole model file with a size. */
    private fun parseFile(s: JSONObject): ModelFile? {
        val path = s.optString("rfilename").takeIf(::isModelFile) ?: return null
        val lfs = s.optJSONObject("lfs")
        val size = lfs?.optLong("size")?.takeIf { it > 0 } ?: s.optLong("size")
        if (size <= 0) return null
        return ModelFile(path, size, Gguf.quantInName(path) ?: "unknown", lfs?.optString("sha256")?.takeIf { SHA256.matches(it) })
    }

    /** A whole model file: a .gguf that is not a vision projector or one part of a split model. */
    fun isModelFile(path: String): Boolean =
        path.endsWith(".gguf", ignoreCase = true) && !path.contains("mmproj", ignoreCase = true) && !SPLIT_PART.containsMatchIn(path)

    /** What the model can do besides text, from its tags, its chat template and its files. */
    private fun capabilities(tags: List<String>, template: String, files: List<String>): List<String> = buildList {
        if (files.any { it.contains("mmproj", ignoreCase = true) } || tags.any { it in VISION_TAGS }) add("vision")
        if (tags.any { it in TOOL_TAGS } || TOOLS_IN_TEMPLATE.containsMatchIn(template)) add("tools")
        if (tags.any { it in THINKING_TAGS } || THINKING_IN_TEMPLATE.containsMatchIn(template)) add("thinking")
    }

    /** The base model's owner ("Qwen" of "Qwen/Qwen2.5-1.5B-Instruct"), from the model card. */
    private fun baseOwner(card: JSONObject?): String? {
        val base = card?.opt("base_model") ?: return null
        val first = (base as? JSONArray)?.optString(0) ?: base as? String ?: return null
        return first.substringBefore('/', "").takeIf { it.isNotEmpty() }
    }

    private fun license(card: JSONObject?, tags: List<String>): String =
        card?.optString("license")?.takeIf { it.isNotBlank() }
            ?: tags.firstOrNull { it.startsWith("license:") }?.removePrefix("license:").orEmpty()

    /** Hugging Face says `false`, or "auto" / "manual" for a model behind its maker's terms. */
    private fun gated(o: JSONObject): Boolean = when (val g = o.opt("gated")) {
        is Boolean -> g
        is String -> g.isNotEmpty() && g != "false"
        else -> false
    }

    private fun strings(array: JSONArray?, read: (JSONObject) -> String? = { null }): List<String> {
        array ?: return emptyList()
        return (0 until array.length()).mapNotNull { i ->
            when (val v = array.opt(i)) {
                is JSONObject -> read(v)
                is String -> v
                else -> null
            }?.takeIf { it.isNotEmpty() }
        }
    }

    /** "2026-08-19T00:02:44.000Z" in ms; 0 when unreadable. */
    internal fun time(iso: String): Long {
        if (iso.length < ISO_LENGTH) return 0
        return try {
            SimpleDateFormat(ISO_SECONDS, Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
                .parse(iso.take(ISO_LENGTH))?.time ?: 0
        } catch (e: ParseException) {
            0
        }
    }

    /** A repository or file path for a link: each part encoded, the slashes kept. */
    private fun path(p: String) = p.split('/').joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    private const val ISO_SECONDS = "yyyy-MM-dd'T'HH:mm:ss"
    /** The characters of "2026-08-19T00:02:44" read: the date and time to the second. */
    private const val ISO_LENGTH = 19
    private val SPLIT_PART = Regex("-\\d{5}-of-\\d{5}\\.gguf$", RegexOption.IGNORE_CASE)
    private val CODE = Regex("(?i)(^|[^a-z])cod(e|er|estral)([^a-z]|$)")
    private val REVISION = Regex("[0-9a-f]{40}")
    private val SHA256 = Regex("[0-9a-f]{64}")
    private val VISION_TAGS = setOf("vision", "image-text-to-text", "multimodal")
    private val TOOL_TAGS = setOf("tool-use", "function-calling", "tools")
    private val THINKING_TAGS = setOf("reasoning", "thinking")
    private val TOOLS_IN_TEMPLATE = Regex("\\btools\\b")
    private val THINKING_IN_TEMPLATE = Regex("enable_thinking|<think>")
}
