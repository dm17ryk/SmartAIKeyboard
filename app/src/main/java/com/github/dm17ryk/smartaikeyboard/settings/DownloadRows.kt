package com.github.dm17ryk.smartaikeyboard.settings

import android.content.Context
import android.text.InputType
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Toast
import com.github.dm17ryk.smartaikeyboard.llm.LlmModel
import com.github.dm17ryk.smartaikeyboard.llm.ModelEntry
import com.github.dm17ryk.smartaikeyboard.llm.ModelImport
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.catalog.HfToken
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadItem.State
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadNotice
import com.github.dm17ryk.smartaikeyboard.llm.download.DownloadPrefs
import com.github.dm17ryk.smartaikeyboard.llm.download.ModelDownloads
import java.text.DateFormat
import java.util.Date

// The rows of the Downloads page (#327): a download with its progress and buttons, a finished one,
// the default model's own download, and the download settings.

/** What [item]'s row says under its progress: where it stands, or why it stopped. */
internal fun downloadStateText(item: DownloadItem): String = when (item.state) {
    State.QUEUED -> "Queued"
    State.RUNNING -> ""
    State.PAUSED -> "Paused"
    State.WAITING_WIFI -> "Waiting for Wi-Fi. Allow mobile data below to download now."
    State.WAITING_NETWORK -> "Waiting for a connection."
    State.CHECKING -> "Checking the file before it is listed…"
    State.FAILED -> item.message.ifEmpty { item.failure?.message.orEmpty() }
    State.DONE -> "Added as ${item.message}"
}

/** The buttons [item] has: Pause and Cancel while it goes, Resume or Retry when it stopped. */
internal fun downloadActions(item: DownloadItem): List<String> = when (item.state) {
    State.QUEUED, State.RUNNING, State.WAITING_WIFI, State.WAITING_NETWORK -> listOf(PAUSE, CANCEL)
    State.PAUSED -> listOf(RESUME, CANCEL)
    State.FAILED -> listOf(RETRY, CANCEL)
    State.CHECKING, State.DONE -> emptyList()
}

/** A download not finished: name, file, progress bar, figures, state, buttons. */
internal fun downloadRow(ctx: Context, item: DownloadItem): View = ctx.card {
    addView(ctx.cardTitle(item.name))
    addView(ctx.dataLine(listOf(item.fileName, item.quant).filter { it.isNotEmpty() }.distinct().joinToString(" · ")))
    if (item.state != State.FAILED) addView(progressBar(ctx, item.percent, item.state == State.RUNNING || item.state == State.CHECKING))
    if (item.doneBytes > 0 || item.totalBytes > 0) addView(ctx.dataLine(DownloadNotice.progressText(item)))
    downloadStateText(item).takeIf { it.isNotEmpty() }?.let { addView(ctx.note(it)) }
    val queue = ModelDownloads.queue(ctx)
    val buttons = downloadActions(item).map { action ->
        ctx.button(action) {
            when (action) {
                PAUSE -> queue.pause(item.id)
                RESUME, RETRY -> if (!ModelDownloads.resume(ctx, item.id)) {
                    // Its file came meanwhile another way: Cancel takes it off the list.
                    Toast.makeText(ctx, ModelImport.ALREADY, Toast.LENGTH_LONG).show()
                }
                CANCEL -> queue.cancel(item.id)
            }
        }
    }
    if (buttons.isNotEmpty()) addView(ctx.row(*buttons.toTypedArray()))
    contentDescription = listOf(item.name, DownloadNotice.progressText(item), downloadStateText(item)).filter { it.isNotEmpty() }.joinToString(". ")
}

/** A finished download: the model it became, and when. */
internal fun finishedRow(ctx: Context, item: DownloadItem): View = ctx.card {
    addView(ctx.cardTitle(item.name))
    addView(ctx.dataLine("${ModelStore.size(item.totalBytes)} · ${item.fileName}"))
    // The date on its own line, in the phone's language and direction: inside an English sentence, or a
    // left-to-right data line, a Hebrew date breaks its order.
    addView(ctx.note(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(item.finishedAt))))
    addView(ctx.note("Done. It is on this phone; choose it on the Models page."))
}

/**
 * The default model's own download (the system's download manager): its progress and Cancel, the
 * check of a whole file, or why it failed with Retry. Null when it is not downloading.
 */
internal fun defaultDownloadRow(ctx: Context, state: ModelStore.State, cancel: () -> Unit, retry: () -> Unit): View? {
    val total = LlmModel.GEMMA4_E4B.sizeBytes
    val (figures, text) = when (state) {
        is ModelStore.State.Downloading -> {
            val percent = if (state.total > 0) (state.done * PERCENT / state.total).toInt() else 0
            "${ModelStore.size(state.done)} of ${ModelStore.size(state.total)} · $percent %" to ""
        }
        ModelStore.State.Checking -> "${ModelStore.size(total)} · 100 %" to "Checking the file before it is listed…"
        is ModelStore.State.Failed -> "" to state.reason
        else -> return null
    }
    return ctx.card {
        addView(ctx.cardTitle(ModelEntry.DEFAULT.name))
        addView(ctx.cardMarks("Default"))
        if (state is ModelStore.State.Downloading) {
            val percent = if (state.total > 0) (state.done * PERCENT / state.total).toInt() else -1
            addView(progressBar(ctx, percent, running = true))
        }
        if (figures.isNotEmpty()) addView(ctx.dataLine(figures))
        if (text.isNotEmpty()) addView(ctx.note(text))
        when (state) {
            is ModelStore.State.Downloading -> addView(ctx.row(ctx.button(CANCEL) { cancel() }))
            is ModelStore.State.Failed -> addView(ctx.row(ctx.button(RETRY) { retry() }))
            else -> Unit
        }
    }
}

/** The download settings: mobile data, and the optional Hugging Face token. */
internal fun downloadSettings(ctx: Context): View = ctx.column {
    addView(ctx.switch("Use mobile data", DownloadPrefs.allowMobileData(ctx)) { allowed ->
        DownloadPrefs.setAllowMobileData(ctx, allowed)
        ModelDownloads.queue(ctx).kick()
        ModelDownloads.keepRunning(ctx)
    })
    addView(ctx.note("Off: models download only over Wi-Fi, as they are gigabytes. On: also over mobile data, which may cost money."))
    addView(ctx.note(mobileDataNote(ModelStore(ctx).state(LlmModel.GEMMA4_E4B) is ModelStore.State.Downloading)))
    addView(ctx.subheading("Hugging Face token"))
    addView(ctx.note(
        "Only for models whose maker asks you to accept their terms first. Make a read token on huggingface.co " +
            "(Settings, Access Tokens). It is kept encrypted on this phone and sent only to huggingface.co."
    ))
    val tokenBox = ctx.column()
    addView(tokenBox, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    showToken(ctx, tokenBox)
}

/**
 * What the mobile data switch cannot change: the default model downloads through Android's download
 * manager, which takes the choice once, when the download starts, and cannot resume a new request from
 * the bytes already there. [defaultDownloading]: that download runs now.
 */
internal fun mobileDataNote(defaultDownloading: Boolean): String {
    val name = ModelEntry.DEFAULT.name
    return if (defaultDownloading) {
        "$name is downloading with the choice it started with; Android cannot change it now. To change it, " +
            "cancel it on this page and download it again (it starts from the beginning)."
    } else {
        "$name, the default, takes this choice when its download starts."
    }
}

/** The token's part: Delete when one is saved, else a hidden field and Save. The token is never shown. */
private fun showToken(ctx: Context, box: LinearLayout) {
    box.removeAllViews()
    val token = HfToken(ctx)
    if (token.isSaved()) {
        box.addView(ctx.note("A token is saved."))
        box.addView(ctx.button("Delete the token") {
            token.write("")
            showToken(ctx, box)
        })
        return
    }
    val field = EditText(ctx).apply {
        hint = "hf_…"
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        textDirection = View.TEXT_DIRECTION_LTR
        textAlignment = View.TEXT_ALIGNMENT_VIEW_START
    }
    box.addView(field, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    box.addView(ctx.button("Save the token") {
        val typed = field.text.toString().trim()
        if (typed.isEmpty()) return@button
        val saved = token.write(typed)
        field.setText("")
        if (!saved) Toast.makeText(ctx, "The token could not be stored on this phone.", Toast.LENGTH_LONG).show()
        showToken(ctx, box)
    })
}

/** A horizontal bar: [percent] filled, or moving while the size is not known and it [running]. */
private fun progressBar(ctx: Context, percent: Int, running: Boolean) =
    ProgressBar(ctx, null, android.R.attr.progressBarStyleHorizontal).apply {
        max = PERCENT
        isIndeterminate = percent < 0 && running
        progress = percent.coerceAtLeast(0)
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

internal const val PAUSE = "Pause"
internal const val RESUME = "Resume"
internal const val RETRY = "Retry"
internal const val CANCEL = "Cancel"
private const val PERCENT = 100
