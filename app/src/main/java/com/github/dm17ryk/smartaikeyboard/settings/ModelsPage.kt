package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.llm.LlmClient
import com.github.dm17ryk.smartaikeyboard.llm.ModelEntry
import com.github.dm17ryk.smartaikeyboard.llm.ModelImporter
import com.github.dm17ryk.smartaikeyboard.llm.ModelRegistry
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// "Models" (#327): the default model, the user's own, which one the panel runs, and adding a GGUF file.

fun modelsPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val registry = ModelRegistry(ctx)
    // Lets the model process drop the old model at once (its memory, a deleted file); closed with the page.
    val client = LlmClient(ctx)
    val list = ctx.column()
    val notice = ctx.note("")
    val importState = ctx.note("")
    val progress = ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
    val cancel = ctx.button("Cancel") { ModelImporter.cancel() }
    val add = ctx.button("Add a model file") { host.pickModelFile() }
    var shownImport: ModelImporter.State? = null

    fun render() {
        notice.text = registry.notice.orEmpty()
        notice.visibility = if (registry.notice == null) View.GONE else View.VISIBLE
        list.removeAllViews()
        val active = registry.active()
        registry.all().forEach { entry ->
            list.addView(modelCard(ctx, registry, entry, inUse = entry.id == active.id, onChange = { client.unload(); render() }) {
                host.open(SettingsPage.AI)
            }, navRowParams(ctx))
        }
    }

    fun showImport() {
        val state = ModelImporter.state
        if (state == shownImport) return
        shownImport = state
        when (state) {
            ModelImporter.State.Idle -> {
                importState.visibility = View.GONE
                progress.visibility = View.GONE
                cancel.visibility = View.GONE
                add.isEnabled = true
            }
            is ModelImporter.State.Copying -> {
                importState.visibility = View.VISIBLE
                importState.text = if (state.total > 0) {
                    "Copying ${state.name}: ${ModelStore.size(state.done)} of ${ModelStore.size(state.total)}"
                } else {
                    "Copying ${state.name}: ${ModelStore.size(state.done)}"
                }
                progress.visibility = if (state.total > 0) View.VISIBLE else View.GONE
                if (state.total > 0) progress.progress = (state.done * 1000 / state.total).toInt()
                cancel.visibility = View.VISIBLE
                add.isEnabled = false
            }
            is ModelImporter.State.Ended -> {
                importState.visibility = View.VISIBLE
                importState.text = state.message
                progress.visibility = View.GONE
                cancel.visibility = View.GONE
                add.isEnabled = true
                if (state.added) render()
            }
        }
    }

    render()
    showImport()
    val root = ctx.column {
        addView(ctx.note(
            "The Fix & style panel, the one-tap tools and AI translation run the model chosen here. " +
                "${ModelEntry.DEFAULT.name} is the default: the keyboard's styles were tuned on it. " +
                "Every model runs on this phone; nothing you write leaves it."
        ))
        addView(notice)
        addView(ctx.section("Models"))
        addView(list, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.button("Reset to default") {
            registry.resetToDefault()
            client.unload()
            render()
        })
        addView(ctx.section("Add your own"))
        addView(ctx.note(
            "Pick a .gguf file on this phone: an instruct or chat model with a chat template, such as a small " +
                "Qwen, Llama or Phi. It is copied into the app; you can delete the file you picked afterwards."
        ))
        addView(add)
        addView(importState)
        addView(progress, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(cancel)
        addView(ctx.note(
            "The NPU runs Q4_0 and Q8_0 files; other quantisations run on the GPU or CPU, slower. A model must " +
                "fit in the phone's memory and leave 1 GB of storage free."
        ))
    }

    val poll = object : Runnable {
        override fun run() {
            showImport()
            root.postDelayed(this, POLL_MS)
        }
    }
    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = poll.run()

        override fun onViewDetachedFromWindow(v: View) {
            root.removeCallbacks(poll)
            ModelImporter.dismiss()
            client.close()
        }
    })
    return PageContent(root, onStart = { render() })
}

/** "386 MB · Q8_0 · ChatML · trained for 8,192 tokens": what the Models page says about [entry]. */
internal fun modelDetails(entry: ModelEntry): String = buildList {
    add(ModelStore.size(entry.sizeBytes))
    add(entry.quantisation)
    add(entry.format.label)
    if (entry.contextLength > 0) add("trained for %,d tokens".format(entry.contextLength))
}.joinToString(" · ")

/** One model: its name, marks, details and source; Use, and Delete for the user's own. */
private fun modelCard(
    ctx: Context, registry: ModelRegistry, entry: ModelEntry, inUse: Boolean, onChange: () -> Unit, openAi: () -> Unit,
): View {
    val ready = registry.ready(entry)
    val marks = listOfNotNull("Default".takeIf { entry.builtIn }, "In use".takeIf { inUse }).joinToString(" · ")
    return ctx.column {
        setPadding(ctx.dp(14), ctx.dp(12), ctx.dp(14), ctx.dp(8))
        background = ctx.outline()
        addView(TextView(ctx).apply {
            text = entry.name
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        })
        if (marks.isNotEmpty()) addView(TextView(ctx).apply {
            text = marks
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
        })
        val from = if (entry.builtIn) "From ${entry.source}, ${entry.license}" else "From ${entry.source}"
        // Sizes, names and file names in their own order also on a right-to-left screen: "4.8 GB" must
        // not become "GB … 4.8". They still start at the screen's start side.
        listOf(modelDetails(entry), if (ready) from else if (entry.builtIn) "$from. Not downloaded yet." else "$from. The file is missing.")
            .forEach { line ->
                addView(ctx.note(line).apply {
                    textDirection = View.TEXT_DIRECTION_LTR
                    textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                })
            }
        val use = ctx.button(if (inUse) "In use" else "Use") {
            registry.choose(entry.id)
            onChange()
        }.apply { isEnabled = ready && !inUse }
        val buttons = if (entry.builtIn) {
            if (ready) listOf(use) else listOf(ctx.button("Download") { openAi() })
        } else {
            listOf(use, ctx.button("Delete") { confirmDelete(ctx, registry, entry, onChange) })
        }
        addView(ctx.row(*buttons.toTypedArray()))
    }
}

private fun confirmDelete(ctx: Context, registry: ModelRegistry, entry: ModelEntry, onDone: () -> Unit) {
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Delete ${entry.name}?")
        .setMessage("Its file (${ModelStore.size(entry.sizeBytes)}) is deleted from this phone. If the panel uses it, ${ModelEntry.DEFAULT.name} comes back.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Delete") { _, _ ->
            registry.delete(entry.id)
            onDone()
        }
        .show()
}

private const val POLL_MS = 500L
