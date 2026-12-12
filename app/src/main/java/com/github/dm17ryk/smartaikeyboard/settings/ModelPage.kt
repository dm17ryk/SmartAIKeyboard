package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import com.github.dm17ryk.smartaikeyboard.llm.ModelRegistry
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogModel
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HfApi
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HfToken
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelDetails
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelFile
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem
import com.github.dm17ryk.smartaikeyboard.llm.download.ModelDownloads

// A catalogue model's page (#327): what it is, its license, its page on Hugging Face, and its files
// (one per quantisation) with their exact sizes, each downloaded in a tap when it fits.

fun modelPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val repo = CatalogUi.openRepo.orEmpty()
    val model = CatalogStore.view?.models?.firstOrNull { it.repo == repo }
    val registry = ModelRegistry(ctx)
    val files = ctx.column()
    val root = ctx.column {
        addView(ctx.cardTitle(model?.name ?: CatalogModel.displayName(repo.substringAfter('/'))))
        addView(ctx.dataLine(repo))
        if (model != null) aboutModel(ctx, model).forEach { addView(it) }
        addView(ctx.button("Open on Hugging Face") { host.activity.openLink(model?.pageUrl ?: "${HfApi.SITE}/$repo") })
        addView(ctx.section("Files"))
        addView(ctx.note("Each file is the same model at another quantisation: smaller files run faster, larger ones write better."))
        addView(files, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }

    fun render(retry: Boolean = false) {
        files.removeAllViews()
        when (val state = CatalogStore.details(ctx, repo, retry)) {
            CatalogStore.Details.Loading -> files.addView(ctx.note("Getting the files from Hugging Face…"))
            is CatalogStore.Details.Failed -> {
                files.addView(ctx.note(if (state.offline) "Offline. Connect to the internet to see the files." else "Hugging Face did not answer."))
                files.addView(ctx.button("Retry") { render(retry = true) })
            }
            is CatalogStore.Details.Ready -> showFiles(host, registry, model, state.details, files)
        }
    }

    var seenCatalog = -1
    var seenDownloads = -1
    val poll = object : Runnable {
        override fun run() {
            val downloads = ModelDownloads.queue(ctx).version
            if (CatalogStore.version != seenCatalog || downloads != seenDownloads) {
                seenCatalog = CatalogStore.version
                seenDownloads = downloads
                render()
            }
            root.postDelayed(this, POLL_MS)
        }
    }
    render()
    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) = poll.run()

        override fun onViewDetachedFromWindow(v: View) {
            root.removeCallbacks(poll)
        }
    })
    return PageContent(root)
}

/** The lines about [model]: maker, size, source and tags, license, and a note when it is gated. */
private fun aboutModel(ctx: Context, model: CatalogModel): List<View> = buildList {
    add(ctx.cardMarks(catalogMarks(model)))
    add(ctx.dataLine(catalogDescription(model)))
    add(ctx.dataLine("${countLabel(model.downloads)} downloads · ${countLabel(model.likes)} likes"))
    add(ctx.note("License: " + model.license.ifEmpty { "not given; read the model's page before you use it" }))
    if (model.gated) {
        val token = if (HfToken(ctx).isSaved()) "Your token is saved." else "Add a token on the Downloads page."
        add(ctx.note("Its maker asks you to accept their terms on Hugging Face before you download it. $token"))
    }
}

/** One card per file, smallest first: its quantisation and size, and what can be done with it. */
private fun showFiles(host: SettingsHost, registry: ModelRegistry, model: CatalogModel?, details: ModelDetails, box: LinearLayout) {
    val ctx = host.activity
    if (details.files.isEmpty()) {
        box.addView(ctx.note("This model has no file the keyboard can run."))
        return
    }
    val queue = ModelDownloads.queue(ctx).items()
    details.files.sortedBy { it.sizeBytes }.forEach { file ->
        val download = queue.firstOrNull { it.url == details.url(file) && it.state != DownloadItem.State.DONE }
        box.addView(fileCard(host, model, details, file, onPhone(registry, details, file), download), navRowParams(ctx))
    }
}

private fun fileCard(
    host: SettingsHost, model: CatalogModel?, details: ModelDetails, file: ModelFile, here: Boolean, download: DownloadItem?,
): View {
    val ctx = host.activity
    val problem = if (here || download != null) null else fileProblem(host, file)
    return ctx.card {
        addView(ctx.cardTitle(file.quant.ifEmpty { "GGUF" }))
        addView(ctx.dataLine("${ModelStore.size(file.sizeBytes)} · ${file.path}"))
        when {
            here -> addView(ctx.cardMarks("On this phone"))
            // Left to right, as the label is English: a Hebrew page would put the " %" in front.
            download != null -> addView(ctx.button(downloadLabel(download)) { host.open(SettingsPage.DOWNLOADS) }
                .apply { textDirection = View.TEXT_DIRECTION_LTR })
            problem != null -> {
                addView(ctx.note(problem))
                alpha = GREYED
            }
            else -> addView(ctx.button("Download ${ModelStore.size(file.sizeBytes)}") { downloadFile(host, model, details, file) })
        }
    }
}

/** "Downloading 45 %", "Paused", "Failed": a file's download, on its card (it opens Downloads). */
private fun downloadLabel(item: DownloadItem): String = when (item.state) {
    DownloadItem.State.RUNNING -> if (item.percent >= 0) "Downloading ${item.percent} %" else "Downloading"
    DownloadItem.State.PAUSED -> "Paused"
    DownloadItem.State.FAILED -> "Failed: see Downloads"
    DownloadItem.State.CHECKING -> "Checking"
    else -> "Waiting to download"
}

private const val GREYED = 0.5f
private const val POLL_MS = 500L
