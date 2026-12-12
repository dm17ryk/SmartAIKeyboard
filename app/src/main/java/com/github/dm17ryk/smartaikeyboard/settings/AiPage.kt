package com.github.dm17ryk.smartaikeyboard.settings

import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.llm.LlmClient
import com.github.dm17ryk.smartaikeyboard.llm.LlmModel
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm
import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.StylePrompt
import java.util.concurrent.Executors

/**
 * On-device AI (#131): whether this phone can run the model, the model download, and a Try it box that
 * runs a style or translation exactly as the keyboard panel will (#127).
 */
fun aiPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val model = LlmModel.GEMMA4_E4B
    val store = ModelStore(ctx)
    val client = LlmClient(ctx)

    val phone = ctx.note("Checking this phone…")
    val modelState = TextView(ctx).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f) }
    val download = ctx.button("Download") {}
    val delete = ctx.button("Delete") {}
    var requestId = 0
    var running = false
    var verifying = false

    val input = EditText(ctx).typedText().apply {
        setText("Yesterday I went to a party, it was a lot of fun, but later I felt ashamed of what I did.")
        minLines = 2
    }
    val styles = Style.entries
    val styleSpinner = Spinner(ctx).apply {
        adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, styles.map { it.label })
        setSelection(styles.indexOf(Style.GEN_Z))
    }
    val targets = listOf("Same language", "English", "Russian", "Hebrew")
    val targetSpinner = Spinner(ctx).apply {
        adapter = ArrayAdapter(ctx, android.R.layout.simple_spinner_dropdown_item, targets)
    }
    var device = NativeLlm.Device.AUTO
    val deviceRow = ctx.choiceRow(listOf("Auto", "NPU", "GPU", "CPU"), 0) { device = NativeLlm.Device.entries[it] }
    val output = TextView(ctx).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
        setTextIsSelectable(true)
        setPadding(0, ctx.dp(8), 0, ctx.dp(4))
    }
    val info = ctx.note("")
    val run = ctx.button("Run") {}
    val stop = ctx.button("Stop") { client.cancel(requestId) }

    fun showModel() {
        val state = store.state(model)
        modelState.text = "${model.title} · ${ModelStore.gb(model.sizeBytes)} · ${model.license}\n" + when (state) {
            ModelStore.State.Missing -> "Not downloaded"
            is ModelStore.State.Downloading -> "Downloading: ${ModelStore.gb(state.done)} of ${ModelStore.gb(state.total)}"
            ModelStore.State.Checking -> "Checking the download…"
            ModelStore.State.Ready -> "Ready"
            is ModelStore.State.Failed -> state.reason
        }
        download.isEnabled = state is ModelStore.State.Missing || state is ModelStore.State.Failed
        delete.isEnabled = state !is ModelStore.State.Missing
        run.isEnabled = state is ModelStore.State.Ready && !running
        stop.isEnabled = running
        if (state is ModelStore.State.Checking && !verifying) {
            verifying = true
            verifier.execute {
                val ok = store.verify(model)
                ctx.runOnUiThread {
                    verifying = false
                    if (ok) showModel() else modelState.text = "The download was damaged and was deleted. Download it again."
                }
            }
        }
    }

    download.setOnClickListener {
        val state = store.download(model)
        if (state is ModelStore.State.Failed) modelState.text = state.reason else showModel()
    }
    delete.setOnClickListener {
        client.unload()
        store.delete(model)
        showModel()
    }
    run.setOnClickListener {
        val text = input.text.toString()
        if (text.isBlank()) return@setOnClickListener
        val style = styles[styleSpinner.selectedItemPosition]
        val target = targetSpinner.selectedItemPosition.takeIf { it > 0 }?.let { targets[it] }
        val prompt = StylePrompt.prompt(model.format, style, target, text)
        val answer = StringBuilder()
        var loadNote = ""
        output.text = ""
        info.text = "Starting…"
        running = true
        showModel()
        requestId = client.generate(store.file(model).path, device, prompt, maxTokens = 256, temperature = 0.7f,
            listener = object : LlmClient.Listener {
                override fun onLoading() { info.text = "Loading the model…" }
                override fun onLoaded(device: String, millis: Long) {
                    loadNote = " · loaded in %.1f s".format(millis / 1000.0)
                    info.text = "$device$loadNote"
                }
                override fun onPiece(text: String) {
                    answer.append(text)
                    output.text = model.format.clean(answer.toString())
                }
                override fun onDone(stats: NativeLlm.Stats?) {
                    running = false
                    showModel()
                    client.status { s ->
                        info.text = buildString {
                            append(s.loadedDevice.ifEmpty { "Done" })
                            append(loadNote)
                            stats?.let {
                                append(" · answer in %.1f s, %.0f tokens/s".format((it.promptMs + it.outputMs) / 1000.0, it.outputPerSecond))
                            }
                        }
                    }
                }
                override fun onError(message: String) {
                    running = false
                    showModel()
                    info.text = message
                }
            })
    }

    val root = ctx.column {
        addView(ctx.section("On-device AI"))
        addView(ctx.note(
            "Styles run on the phone with a language model, on the NPU when the phone has one. The Translate " +
                "panel uses it for languages Google's packs do not cover, or when you pick AI. " +
                "Nothing you write leaves the phone."
        ))
        addView(phone)
        addView(ctx.section("Model"))
        addView(modelState)
        addView(ctx.row(download, delete))
        addView(ctx.note("Downloaded once into the app's own storage. Use Wi-Fi: it is large."))
        // Your own models (#327): which one the panel runs, and adding a GGUF file.
        addView(
            ctx.navRow(SettingsPage.MODELS.glyph, SettingsPage.MODELS.title, SettingsPage.MODELS.description) {
                host.open(SettingsPage.MODELS)
            },
            navRowParams(ctx),
        )
        addView(ctx.section("Try it"))
        addView(input, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.subheading("Style"))
        addView(styleSpinner)
        addView(ctx.subheading("Language"))
        addView(targetSpinner)
        addView(ctx.subheading("Run on"))
        addView(deviceRow)
        addView(ctx.row(run, stop))
        addView(output)
        addView(info)
        addView(ctx.translatePacksSection())
    }

    val poll = object : Runnable {
        override fun run() {
            showModel()
            root.postDelayed(this, POLL_MS)
        }
    }
    root.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
        override fun onViewAttachedToWindow(v: View) {
            poll.run()
            client.status { s ->
                phone.text = if (s.available) {
                    "This phone: " + describeDevices(s.devices)
                } else {
                    "This phone cannot run the on-device model: it needs Android 14 or newer and a 64-bit ARM processor."
                }
            }
        }

        override fun onViewDetachedFromWindow(v: View) {
            root.removeCallbacks(poll)
            if (running) client.cancel(requestId)
            client.close()
        }
    })
    return PageContent(root)
}

/** "NPU (HTP0), GPU (GPUOpenCL), CPU" from the backend list "name<TAB>description". */
internal fun describeDevices(devices: List<String>): String {
    val names = devices.map { it.substringBefore('\t') }
    val parts = mutableListOf<String>()
    names.filter { it.startsWith("HTP") }.takeIf { it.isNotEmpty() }?.let { parts += "NPU (${it.joinToString()})" }
    names.filter { !it.startsWith("HTP") && it != "CPU" }.takeIf { it.isNotEmpty() }?.let { parts += "GPU (${it.joinToString()})" }
    parts += "CPU"
    return parts.joinToString(", ")
}

private const val POLL_MS = 1000L
private val verifier = Executors.newSingleThreadExecutor { r -> Thread(r, "llm-verify").apply { isDaemon = true } }
