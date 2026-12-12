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
import com.github.dm17ryk.smartaikeyboard.llm.ModelCheck
import com.github.dm17ryk.smartaikeyboard.llm.ModelRegistry
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm
import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.StylePrompt

/**
 * On-device AI (#131): whether this phone can run the model, the model in use (#341: the default or one
 * of the user's own, chosen on Models), and a Try it box that runs a style or translation on it exactly
 * as the keyboard panel will (#127): the same file, chat format and context ([ModelRegistry.runOf]).
 * The default's Download and Delete are on its card on Models.
 */
fun aiPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    val store = ModelStore(ctx)
    val registry = ModelRegistry(ctx)
    val client = LlmClient(ctx)

    val phone = ctx.note("Checking this phone…")
    val modelTitle = TextView(ctx).apply { setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f) }
    // English data with numbers: kept left to right on a right-to-left screen, as on the Models cards.
    val modelInfo = ctx.dataLine("")
    /** The backend the model process last loaded the model [deviceOf] on ("HTP0"); empty until it is known. */
    var lastDevice = ""
    var deviceOf: String? = null
    var requestId = 0
    var running = false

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
        // The model the keyboard runs now: the chosen one while its file is there, else the default.
        val entry = registry.active()
        val ready = registry.ready(entry)
        val defaultState = store.state(LlmModel.GEMMA4_E4B)
        val lines = modelInUseLines(entry, modelReadiness(entry, ready, defaultState), if (deviceOf == entry.id) lastDevice else "")
        modelTitle.text = lines.first()
        modelInfo.text = lines.drop(1).joinToString("\n")
        run.isEnabled = ready && !running
        stop.isEnabled = running
        // The default's download ended while it shows here: the one check Models and Downloads share,
        // never two reads of the gigabytes at once.
        if (entry.builtIn) {
            ModelCheck.whenChecking(store, defaultState, LlmModel.GEMMA4_E4B) { ok ->
                ctx.runOnUiThread { if (ok) showModel() else modelInfo.text = DAMAGED_DEFAULT }
            }
        }
    }

    run.setOnClickListener {
        val text = input.text.toString()
        if (text.isBlank()) return@setOnClickListener
        val style = styles[styleSpinner.selectedItemPosition]
        val target = targetSpinner.selectedItemPosition.takeIf { it > 0 }?.let { targets[it] }
        // Read once per run, as the panel does: the file, chat format and context it would use.
        val model = registry.activeRun()
        val runOn = device
        val prompt = StylePrompt.prompt(model.format, style, target, text)
        val answer = StringBuilder()
        var loadNote = ""
        output.text = ""
        info.text = "Starting ${model.entry.displayName}…"
        running = true
        showModel()
        requestId = client.generate(model.path, runOn, prompt, maxTokens = 256, temperature = 0.7f, contextTokens = model.contextTokens,
            listener = object : LlmClient.Listener {
                override fun onLoading() { info.text = "Loading ${model.entry.displayName}…" }
                override fun onLoaded(device: String, millis: Long) {
                    lastDevice = device
                    deviceOf = model.entry.id
                    loadNote = " · loaded in %.1f s".format(millis / 1000.0)
                    info.text = tryItInfo(model.entry, device, loadNote)
                }
                override fun onPiece(text: String) {
                    answer.append(text)
                    output.text = model.format.clean(answer.toString())
                }
                override fun onDone(stats: NativeLlm.Stats?) {
                    running = false
                    showModel()
                    client.status { s ->
                        if (s.loadedDevice.isNotEmpty()) {
                            lastDevice = s.loadedDevice
                            deviceOf = model.entry.id
                        }
                        val answerNote = stats?.let {
                            " · answer in %.1f s, %.0f tokens/s".format((it.promptMs + it.outputMs) / 1000.0, it.outputPerSecond)
                        }.orEmpty()
                        info.text = tryItInfo(model.entry, s.loadedDevice, loadNote + answerNote)
                        showModel()
                    }
                }
                override fun onError(message: String) {
                    running = false
                    showModel()
                    info.text = message
                }

                /**
                 * An experiment's failure stays here (#342 review): the keyboard's model is left as it is.
                 * The panel asks for Auto with its own limits and falls back on its own failures.
                 */
                override fun onModelFailed(message: String) = onError(tryItFailure(model.entry, runOn, message))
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
        addView(modelTitle)
        addView(modelInfo)
        // Models (#327, #341): the default (its Download and Delete), your own, the catalogue, and Use.
        addView(
            ctx.navRow(SettingsPage.MODELS.glyph, "Change model", "Use another model, download the default or add your own") {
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
                // What the model process holds now: the model in use, as Use on Models unloads the one before.
                if (s.loadedDevice.isNotEmpty()) {
                    lastDevice = s.loadedDevice
                    deviceOf = registry.active().id
                    showModel()
                }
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
