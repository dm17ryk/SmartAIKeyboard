package com.github.dm17ryk.smartaikeyboard.settings

import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.github.dm17ryk.smartaikeyboard.llm.ModelImporter
import com.github.dm17ryk.smartaikeyboard.llm.ModelLimits
import com.github.dm17ryk.smartaikeyboard.llm.ModelRegistry
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogModel
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HfApi
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelDetails
import com.github.dm17ryk.smartaikeyboard.llm.catalog.ModelFile
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadQueue
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java.util.concurrent.Executors

// Downloading a catalogue model's file (#327): from its page, or in one tap from "For this phone".

/** Why [file] cannot be downloaded to this phone (room, memory), or null. */
internal fun fileProblem(host: SettingsHost, file: ModelFile): String? {
    val phone = ModelImporter.phone(host.activity)
    return ModelLimits.problem(file.sizeBytes, phone.freeBytes, phone.totalRamBytes)
}

/** Whether [details]' [file] is already a model on the phone (it was downloaded from that repository). */
internal fun onPhone(registry: ModelRegistry, details: ModelDetails, file: ModelFile): Boolean =
    registry.users().any { it.source.contains("/${details.repo}/resolve/") && it.source.endsWith("/${file.path}") }

/** Queues [file] of [details], after checking it fits; [model] gives its name and tags. */
internal fun downloadFile(host: SettingsHost, model: CatalogModel?, details: ModelDetails, file: ModelFile) {
    fileProblem(host, file)?.let { problem ->
        MaterialAlertDialogBuilder(host.activity).setTitle("It would not fit").setMessage(problem).setPositiveButton("OK", null).show()
        return
    }
    startDownload(host, DownloadQueue.Request(
        name = model?.name ?: com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogModel.displayName(details.repo.substringAfter('/')),
        fileName = file.path.substringAfterLast('/'),
        url = details.url(file),
        totalBytes = file.sizeBytes,
        sha256 = file.sha256,
        quant = file.quant,
        tags = model?.tags.orEmpty(),
    ))
}

/** One tap from "For this phone": the model's files are read, then its smallest [quant] file is queued. */
internal fun downloadQuant(host: SettingsHost, model: CatalogModel, quant: String) {
    val ctx = host.activity
    val main = Handler(Looper.getMainLooper())
    Toast.makeText(ctx, "Getting ${model.name}'s files…", Toast.LENGTH_SHORT).show()
    pickWorker.execute {
        val details = try {
            HfApi.details(CatalogStore.client(ctx), model.repo)
        } catch (e: IOException) {
            null
        }
        main.post {
            if (ctx.isDestroyed) return@post
            val file = details?.files?.filter { it.quant == quant }?.minByOrNull { it.sizeBytes }
            if (details == null || file == null) {
                Toast.makeText(ctx, "Hugging Face did not answer. Open the model to try again.", Toast.LENGTH_LONG).show()
            } else {
                downloadFile(host, model, details, file)
            }
        }
    }
}

private val pickWorker = Executors.newSingleThreadExecutor { r -> Thread(r, "model-pick").apply { isDaemon = true } }
