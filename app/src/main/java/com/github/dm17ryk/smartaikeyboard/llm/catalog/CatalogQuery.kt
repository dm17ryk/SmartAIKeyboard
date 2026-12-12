package com.github.dm17ryk.smartaikeyboard.llm.catalog

/** The Size filter's bands, by parameter count, as Off Grid AI splits them. */
enum class SizeBand(val label: String, private val minBillions: Double, private val maxBillions: Double) {
    TINY("< 1B", 0.0, 1.0),
    SMALL("1-3B", 1.0, 3.0),
    MEDIUM("3-8B", 3.0, 8.0),
    LARGE("8B+", 8.0, Double.MAX_VALUE);

    /** Whether a model of [parameters] is in this band; a model of unknown size is in none. */
    fun holds(parameters: Long): Boolean {
        if (parameters <= 0) return false
        val billions = parameters / BILLION
        return billions >= minBillions && billions < maxBillions
    }

    private companion object {
        const val BILLION = 1e9
    }
}

/** The Sort choices. */
enum class SortBy(val label: String) {
    DOWNLOADS("Downloads"),
    LIKES("Likes"),
    NEWEST("Newest"),
    /** Smallest first: what runs fastest on a phone. */
    SIZE("Size"),
    NAME("Name"),
}

/** The filter buttons of the Filters row, in their order. */
enum class FilterDimension(val label: String) { ORG("Org"), TYPE("Type"), SOURCE("Source"), SIZE("Size"), QUANT("Quant") }

/**
 * What the Filters row has chosen; null (or empty, for [orgs]) is "All". The filters combine: a model
 * shows when it passes every one.
 */
data class CatalogFilters(
    val orgs: Set<String> = emptySet(),
    val type: ModelKind? = null,
    val source: Source? = null,
    val size: SizeBand? = null,
    val quant: String? = null,
) {
    val active: Boolean get() = this != CatalogFilters()

    /** Whether [dimension] has a choice other than "All": its button shows as active. */
    fun isSet(dimension: FilterDimension): Boolean = when (dimension) {
        FilterDimension.ORG -> orgs.isNotEmpty()
        FilterDimension.TYPE -> type != null
        FilterDimension.SOURCE -> source != null
        FilterDimension.SIZE -> size != null
        FilterDimension.QUANT -> quant != null
    }

    fun toggleOrg(maker: String) = copy(orgs = if (maker in orgs) orgs - maker else orgs + maker)

    fun accepts(model: CatalogModel): Boolean =
        (orgs.isEmpty() || orgs.any { it.equals(model.maker, ignoreCase = true) }) &&
            (type == null || model.kind == type) &&
            (source == null || model.source == source) &&
            (size == null || size.holds(model.parameters)) &&
            (quant == null || quant in model.quants)
}

/** An Org filter choice: the maker's Hugging Face name and the name it shows as. */
data class OrgOption(val maker: String, val label: String)

/** Search, filters and sort over the catalogue (#327), and the choices its filters offer. */
object CatalogQuery {
    /** The quantisations the Quant filter offers, in this order, when the catalogue has them. */
    val QUANT_CHOICES = listOf("Q4_K_M", "Q4_K_S", "Q4_0", "Q5_K_M", "Q6_K", "Q8_0")

    /** At most this many makers in the Org filter: those with the most models. */
    const val MAX_ORGS = 12

    /** The models that match [query] (in the name, the repository or the maker) and [filters], in [sort]'s order. */
    fun apply(models: List<CatalogModel>, query: String, filters: CatalogFilters, sort: SortBy): List<CatalogModel> {
        val needle = query.trim().lowercase()
        return models
            .filter { needle.isEmpty() || matches(it, needle) }
            .filter(filters::accepts)
            .sortedWith(comparator(sort))
    }

    private fun matches(model: CatalogModel, needle: String): Boolean =
        listOf(model.repo, model.name, model.makerLabel).any { it.lowercase().contains(needle) }

    fun comparator(sort: SortBy): Comparator<CatalogModel> = when (sort) {
        SortBy.DOWNLOADS -> compareByDescending<CatalogModel> { it.downloads }
        SortBy.LIKES -> compareByDescending { it.likes }
        SortBy.NEWEST -> compareByDescending { it.createdAt }
        // A model of unknown size goes last.
        SortBy.SIZE -> compareBy { if (it.parameters > 0) it.parameters else Long.MAX_VALUE }
        SortBy.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }
    }.thenBy { it.repo }

    /** The makers in the catalogue, those with the most models first (at most [MAX_ORGS]). */
    fun orgOptions(models: List<CatalogModel>): List<OrgOption> =
        models.groupBy { it.maker.lowercase() }.values
            .sortedWith(compareByDescending<List<CatalogModel>> { it.size }.thenBy { Orgs.label(it.first().maker).lowercase() })
            .take(MAX_ORGS)
            .map { OrgOption(it.first().maker, Orgs.label(it.first().maker)) }

    /** The [QUANT_CHOICES] some model of the catalogue has. */
    fun quantOptions(models: List<CatalogModel>): List<String> {
        val present = models.flatMapTo(HashSet()) { it.quants }
        return QUANT_CHOICES.filter { it in present }
    }
}
