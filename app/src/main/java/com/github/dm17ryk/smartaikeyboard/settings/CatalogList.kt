package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.llm.ModelImport
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogModel
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelCatalog
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelFit
import com.github.dm17ryk.smartaikeyboard.llm.catalog.Pick

// The catalogue's parts on the Models page (#327): where the list stands, "For this phone", and the
// model cards.

/** How long ago [then] was, from [now]: "just now", "5 minutes ago", "2 hours ago", "3 days ago". */
internal fun ageText(now: Long, then: Long): String {
    val minutes = ((now - then) / MINUTE_MS).coerceAtLeast(0)
    fun plural(n: Long, unit: String) = if (n == 1L) "1 $unit ago" else "$n ${unit}s ago"
    return when {
        minutes < 1 -> "just now"
        minutes < MINUTES_PER_HOUR -> plural(minutes, "minute")
        minutes < MINUTES_PER_DAY -> plural(minutes / MINUTES_PER_HOUR, "hour")
        else -> plural(minutes / MINUTES_PER_DAY, "day")
    }
}

/** What the page says about the list: loading, how new it is, or why it is not new (offline). */
internal fun catalogStatus(view: ModelCatalog.View?, loading: Boolean, now: Long): String {
    if (view == null || (view.empty && loading)) return "Loading the list from Hugging Face…"
    val age = if (view.fetchedAt > 0) ageText(now, view.fetchedAt) else ""
    return when (view.problem) {
        ModelCatalog.Problem.OFFLINE ->
            if (view.empty) "Offline. Connect to the internet to see the models on Hugging Face."
            else "Offline: this is the list saved $age."
        ModelCatalog.Problem.UNREACHABLE ->
            if (view.empty) "Hugging Face did not answer. Tap ⟳ to try again."
            else "Hugging Face did not answer: this is the list saved $age. Tap ⟳ to try again."
        null -> if (loading) "Updating the list from Hugging Face…" else "Public GGUF text models from Hugging Face, updated $age."
    }
}

/** A catalogue model's card: name, source and tags, a line about it, its size and counts; greyed with the reason when it would not run. */
internal fun catalogCard(ctx: Context, model: CatalogModel, quant: String?, problem: String?, onOpen: () -> Unit): View = ctx.card(onOpen) {
    addView(ctx.cardTitle(model.name))
    addView(ctx.cardMarks(catalogMarks(model)))
    addView(ctx.dataLine(catalogDescription(model)))
    addView(ctx.dataLine(catalogFacts(model, quant)))
    if (problem != null) {
        addView(ctx.note(problem))
        alpha = GREYED
    }
    contentDescription = listOfNotNull(model.name, catalogMarks(model), problem).joinToString(". ")
}

/**
 * "For this phone": the picks with their size and a Download button, or "On this phone" for a pick
 * [installed] already (as a model's page marks its file); or why there are none.
 */
internal fun picksSection(
    ctx: Context, picks: List<Pick>, phone: ModelImport.Phone, empty: Boolean,
    installed: (Pick) -> Boolean = { false }, download: (Pick) -> Unit,
): View = ctx.column {
    addView(ctx.section("For this phone"))
    val memory = if (phone.totalRamBytes > 0) "${ModelStore.gb(phone.totalRamBytes)} of memory and " else ""
    addView(ctx.note("Chosen for this phone's ${memory}${ModelStore.gb(phone.freeBytes)} free, among the models below."))
    if (picks.isEmpty()) {
        addView(ctx.note(if (empty) "The list is not here yet." else "None of these models fits this phone. Try other filters."))
        return@column
    }
    picks.forEach { pick ->
        addView(ctx.card {
            addView(ctx.cardMarks(pick.tier.label))
            addView(ctx.cardTitle(pick.model.name))
            addView(ctx.dataLine("about ${ModelStore.size(pick.sizeBytes)} · ${pick.quant} · ${parametersLabel(pick.model.parameters)}"))
            if (installed(pick)) addView(ctx.cardMarks(ON_PHONE)) else addView(ctx.button("Download") { download(pick) })
        }, navRowParams(ctx))
    }
}

/** The model cards, [CatalogUi.shown] of them, with Show more when there are more. */
internal fun modelCards(
    ctx: Context, models: List<CatalogModel>, phone: ModelImport.Phone, onOpen: (CatalogModel) -> Unit, onMore: () -> Unit,
): View = ctx.column {
    if (models.isEmpty()) {
        addView(ctx.note("No model matches. Change the search or the filters."))
        return@column
    }
    models.take(CatalogUi.shown).forEach { model ->
        val quant = ModelFit.quantFor(model, CatalogUi.filters.quant)
        addView(catalogCard(ctx, model, quant, ModelFit.problem(model, quant, phone)) { onOpen(model) }, navRowParams(ctx))
    }
    if (models.size > CatalogUi.shown) {
        addView(ctx.button("Show more (${models.size - CatalogUi.shown} left)") { onMore() }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT,
        ))
    }
}

/** A catalogue file or pick that is a model on the phone already: shown instead of its Download button. */
internal const val ON_PHONE = "On this phone"
private const val GREYED = 0.5f
private const val MINUTE_MS = 60_000L
private const val MINUTES_PER_HOUR = 60L
private const val MINUTES_PER_DAY = 24L * 60
