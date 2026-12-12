package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.view.View
import com.github.dm17ryk.smartaikeyboard.llm.LlmModel
import com.github.dm17ryk.smartaikeyboard.llm.ModelEntry
import com.github.dm17ryk.smartaikeyboard.llm.ModelRegistry
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.text.DateFormat
import java.util.Date

// The models on this phone (#327): the default and the user's own, with Use and Delete. Shown on the
// Models page and on the Downloads page ("On this phone").

/** "386 MB · Q8_0 · ChatML · trained for 8,192 tokens": what the Models page says about [entry]. */
internal fun modelDetails(entry: ModelEntry): String = buildList {
    add(ModelStore.size(entry.sizeBytes))
    add(entry.quantisation)
    add(entry.format.label)
    if (entry.contextLength > 0) add("trained for %,d tokens".format(entry.contextLength))
}.joinToString(" · ")

/** "Name in the file: MiniCPM5-15B-A2.5B-job1616654-iter000164": the GGUF's own name, as a detail (#341). */
internal fun nameInFileLine(name: String) = "Name in the file: $name"

/** When [entry] came to the phone: its own date, else its file's (the default's download). */
internal fun addedOn(registry: ModelRegistry, entry: ModelEntry): Long =
    entry.addedAt.takeIf { it > 0 } ?: if (entry.builtIn && registry.ready(entry)) registry.file(entry).lastModified() else 0

/**
 * What the default's card says in place of Download while its own download runs or is checked: a
 * second Download would delete it and start the gigabytes again. Null when Download is offered.
 */
internal fun defaultDownloadNote(state: ModelStore.State): String? = when (state) {
    is ModelStore.State.Downloading -> "Downloading now. Its progress, and Cancel, are on the Downloads page."
    ModelStore.State.Checking -> "Downloaded. Checking the file before it is used…"
    else -> null
}

/**
 * One model on the phone: its name, marks, details, date, tags and source; Use; Delete for every
 * model (the default too: it can be downloaded again), and Download for the default when it is not here
 * and not already downloading ([defaultState]: the default's download, read from the phone when null).
 */
internal fun installedCard(
    ctx: Context, registry: ModelRegistry, entry: ModelEntry, inUse: Boolean, onChange: () -> Unit, downloadDefault: () -> Unit,
    defaultState: ModelStore.State? = null,
): View {
    val ready = registry.ready(entry)
    val downloading = if (entry.builtIn && !ready) defaultDownloadNote(defaultState ?: ModelStore(ctx).state(LlmModel.GEMMA4_E4B)) else null
    val marks = listOfNotNull("Default".takeIf { entry.builtIn }, "In use".takeIf { inUse && ready }).joinToString(" · ")
    return ctx.card {
        addView(ctx.cardTitle(entry.displayName))
        if (marks.isNotEmpty()) addView(ctx.cardMarks(marks))
        val from = if (entry.builtIn) "From ${entry.source}, ${entry.license}" else "From ${entry.source}"
        addView(ctx.dataLine(modelDetails(entry)))
        // A download is titled by its repository (#341); the name its file gives stays here.
        entry.nameInFile?.let { addView(ctx.dataLine(nameInFileLine(it))) }
        val added = addedOn(registry, entry)
        if (added > 0) addView(ctx.note("Added " + DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(added))))
        if (entry.tags.isNotEmpty()) addView(ctx.dataLine(entry.tags.joinToString(" · ")))
        addView(ctx.dataLine(when {
            ready || downloading != null -> from
            entry.builtIn -> "$from. Not downloaded yet."
            else -> "$from. The file is missing."
        }))
        if (downloading != null) {
            addView(ctx.note(downloading))
            return@card
        }
        val use = ctx.button(if (inUse && ready) "In use" else "Use") {
            registry.choose(entry.id)
            onChange()
        }.apply { isEnabled = ready && !(inUse && ready) }
        val delete = ctx.button("Delete") { confirmDelete(ctx, registry, entry, onChange) }
        val buttons = when {
            entry.builtIn && !ready -> listOf(ctx.button("Download ${ModelStore.size(entry.sizeBytes)}") { downloadDefault() })
            else -> listOf(use, delete)
        }
        addView(ctx.row(*buttons.toTypedArray()))
    }
}

private fun confirmDelete(ctx: Context, registry: ModelRegistry, entry: ModelEntry, onDone: () -> Unit) {
    val back = if (entry.builtIn) "You can download it again here." else "If the panel uses it, ${ModelEntry.DEFAULT.name} comes back."
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Delete ${entry.displayName}?")
        .setMessage("Its file (${ModelStore.size(entry.sizeBytes)}) is deleted from this phone. $back")
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Delete") { _, _ ->
            if (entry.builtIn) ModelStore(ctx).delete(LlmModel.GEMMA4_E4B) else registry.delete(entry.id)
            onDone()
        }
        .show()
}
