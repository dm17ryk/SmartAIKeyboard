package com.github.dm17ryk.smartaikeyboard.settings

import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.Toast
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.CatalogStore
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadQueue
import com.github.dm17ryk.smartaikeyboard.llm.download.LinkDownload
import com.github.dm17ryk.smartaikeyboard.llm.download.ModelDownloads
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.io.IOException
import java.util.concurrent.Executors

// "Add your own" (#327): a .gguf file on the phone (part 1's import), or a download link.

/** Asks where the model comes from: a file on the phone, or a link. */
internal fun addYourOwn(host: SettingsHost) {
    val ctx = host.activity
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Add your own model")
        .setItems(arrayOf("A .gguf file on this phone", "A download link")) { _, which ->
            if (which == 0) host.pickModelFile() else askForLink(host)
        }
        .setNegativeButton("Cancel", null)
        .show()
}

private fun askForLink(host: SettingsHost) {
    val ctx = host.activity
    val field = EditText(ctx).typedText().apply {
        hint = "https://huggingface.co/…/model-Q4_K_M.gguf"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        textDirection = android.view.View.TEXT_DIRECTION_LTR
    }
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Download from a link")
        .setMessage("A link to an instruct or chat model in GGUF form, over https. Its size is shown before it downloads.")
        .setView(ctx.column {
            setPadding(ctx.dp(20), 0, ctx.dp(20), 0)
            addView(field)
        })
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Next") { _, _ ->
            val url = LinkDownload.normalize(field.text.toString())
            val problem = LinkDownload.problem(url)
            if (problem != null) Toast.makeText(ctx, problem, Toast.LENGTH_LONG).show() else askSize(host, url)
        }
        .show()
}

/** Asks the server for the file's size, then shows it and asks to download. */
private fun askSize(host: SettingsHost, url: String) {
    val ctx = host.activity
    val main = Handler(Looper.getMainLooper())
    linkWorker.execute {
        val size = try {
            LinkDownload.size(CatalogStore.client(ctx), url)
        } catch (e: IOException) {
            null
        }
        main.post {
            if (ctx.isDestroyed) return@post
            if (size == null) {
                Toast.makeText(ctx, "The link did not answer. Check it and the connection, then try again.", Toast.LENGTH_LONG).show()
            } else {
                confirmLink(host, url, size)
            }
        }
    }
}

private fun confirmLink(host: SettingsHost, url: String, size: Long) {
    val ctx = host.activity
    val request = LinkDownload.request(url, size)
    val sizeText = if (size > 0) ModelStore.size(size) else "size not known"
    MaterialAlertDialogBuilder(ctx)
        .setTitle("Download ${request.fileName}?")
        .setMessage("$sizeText, from ${java.net.URL(url).host}. When it is whole, it is checked like a file you pick, then listed.")
        .setNegativeButton("Cancel", null)
        .setPositiveButton("Download") { _, _ -> startDownload(host, request) }
        .show()
}

/** Queues [request], asks for the notification once, and opens Downloads. */
internal fun startDownload(host: SettingsHost, request: DownloadQueue.Request) {
    host.askForNotifications()
    if (ModelDownloads.add(host.activity, request) == null) {
        Toast.makeText(host.activity, "Only https links can be used.", Toast.LENGTH_LONG).show()
        return
    }
    host.open(SettingsPage.DOWNLOADS)
}

private val linkWorker = Executors.newSingleThreadExecutor { r -> Thread(r, "model-link").apply { isDaemon = true } }
