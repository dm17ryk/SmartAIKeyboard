package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.llm.LlmClient
import com.github.dm17ryk.smartaikeyboard.llm.LlmModel
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm
import com.github.dm17ryk.smartaikeyboard.llm.OwnPrompt
import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.StylePrompt
import com.github.dm17ryk.smartaikeyboard.llm.ThermalPolicy
import com.github.dm17ryk.smartaikeyboard.llm.ThermalWatch

/** What runs a Fix & style task: [StyleRunner] on the phone, or a stand-in in tests. */
interface StyleEngine {
    val model: LlmModel

    /** The model is downloaded and checked. */
    val modelReady: Boolean

    /** Whether [run] (from [start]) is still the latest run: nothing was started or stopped since. */
    fun isCurrent(run: Int): Boolean

    /**
     * Starts [style] on [text], into the language [into] (null: the text's own language). Returns the
     * run's number, or null when the phone is too hot to start (nothing runs and [listener] hears
     * nothing; the caller shows ThermalPolicy.HOT_MESSAGE). [listener] hears only this run, and only
     * while it is [isCurrent]. It may hear the end of the run (onError) before this returns, when the
     * model process cannot be reached: callers set their running state before calling this.
     * [tool] names the one-tap tool that asked, for the log; null for the panel.
     */
    fun start(style: Style, into: String?, text: String, listener: LlmClient.Listener, tool: String? = null): Int?

    /** Starts the user's own [instruction] (#328) on [text], as [start] does a style ([OwnPrompt]). */
    fun startOwn(instruction: String, into: String?, text: String, listener: LlmClient.Listener): Int?

    /** Stops the running task: its callbacks are not passed on any more. */
    fun stop()

    /** What the model process reports (the device the model loaded on); needs a run first. */
    fun status(callback: (LlmClient.Status) -> Unit)

    /** The keyboard hid: on a warm or hot phone the model is unloaded now, so it holds no memory or power. */
    fun keyboardHidden()

    fun destroy()
}

/**
 * Runs a Fix & style task on the on-device model, one at a time (#127, #133): the heat check (#148),
 * the `llm_run` and `llm_end` events, and the run numbers that drop the callbacks of a stopped run.
 * The Fix & style panel and the one-tap Fix errors and Punctuation tools (#289) both run through it.
 */
class StyleRunner(private val context: Context) : StyleEngine {

    override val model = LlmModel.GEMMA4_E4B
    private val store by lazy { ModelStore(context) }
    private var client: LlmClient? = null
    private val thermal = ThermalWatch.create(context)
    private var requestId = 0
    /** Bumped for every run and stop, so the callbacks of an older run are not passed on. */
    private var generation = 0

    override val modelReady: Boolean get() = store.state(model) == ModelStore.State.Ready

    override fun isCurrent(run: Int) = run == generation

    override fun start(style: Style, into: String?, text: String, listener: LlmClient.Listener, tool: String?): Int? =
        run(style.name, into, text, listener, tool) { StylePrompt.prompt(model.format, style, into, text) }

    /** Its `llm_run` names the style OWN; the instruction's words are never logged. */
    override fun startOwn(instruction: String, into: String?, text: String, listener: LlmClient.Listener): Int? =
        run(OWN, into, text, listener, null) { OwnPrompt.prompt(model.format, instruction, into, text) }

    /** [styleName] is for the log; [prompt] is built only when the run may start. */
    private fun run(
        styleName: String, into: String?, text: String, listener: LlmClient.Listener, tool: String?, prompt: () -> String,
    ): Int? {
        // The model process applies the limits, read again when the model has loaded; checking here too
        // keeps a hot phone from even starting it. The request asks for the full answer, so the service
        // can give it if the phone cooled down meanwhile; these limits are only this check and the log.
        val heat = thermal.status()
        val maxTokens = StylePanelLogic.maxTokens(text)
        val limits = ThermalPolicy.limits(heat, maxTokens)
        DebugLog.event(
            "llm_run", "tool" to tool, "style" to styleName, "translate" to (into != null),
            "chars" to text.length, "thermal" to ThermalPolicy.name(heat),
            "threads" to limits.threads, "maxTokens" to limits.maxTokens,
        )
        // Also when it does not start: a late status line of the last answer must not replace the warning.
        val run = ++generation
        if (!limits.allowed) {
            logEnd("hot", null, tool)
            return null
        }
        val c = client ?: LlmClient(context).also { client = it }
        requestId = c.generate(
            store.file(model).path, NativeLlm.Device.AUTO, prompt(), maxTokens, TEMPERATURE,
            object : LlmClient.Listener {
                override fun onLoading() {
                    if (isCurrent(run)) listener.onLoading()
                }

                override fun onLoaded(device: String, millis: Long) {
                    if (isCurrent(run)) listener.onLoaded(device, millis)
                }

                override fun onPiece(text: String) {
                    if (isCurrent(run)) listener.onPiece(text)
                }

                /**
                 * [slowed] is what the service applied, not this check before the model loaded; [cutOff]
                 * when the answer stopped at its length limit (it is incomplete).
                 */
                override fun onDone(stats: NativeLlm.Stats?, slowed: Boolean, cutOff: Boolean) {
                    val end = when {
                        !isCurrent(run) -> "stopped"
                        cutOff -> "cut_off"
                        else -> "done"
                    }
                    logEnd(end, stats, tool)
                    if (isCurrent(run)) listener.onDone(stats, slowed, cutOff)
                }

                override fun onError(message: String) {
                    logEnd("error", null, tool)
                    if (isCurrent(run)) listener.onError(message)
                }

                /** The service flags a heat stop (LlmProtocol.KEY_HOT); the caller chooses the words. */
                override fun onHot() {
                    logEnd("hot", null, tool)
                    if (isCurrent(run)) listener.onHot()
                }
            },
        )
        return run
    }

    /** Its `llm_end` says "stopped". */
    override fun stop() {
        client?.cancel(requestId)
        generation++
    }

    override fun status(callback: (LlmClient.Status) -> Unit) {
        client?.status(callback)
    }

    override fun keyboardHidden() {
        val c = client ?: return
        val status = thermal.status()
        if (!ThermalPolicy.unloadWhenHidden(status)) return
        DebugLog.event("llm_unload", "thermal" to ThermalPolicy.name(status))
        c.unload()
    }

    override fun destroy() {
        stop()
        client?.close()
        client = null
    }

    /** Debug mode: how a run ended and the thermal status then, so heat can be traced to a run (#148). */
    private fun logEnd(outcome: String, stats: NativeLlm.Stats?, tool: String?) {
        DebugLog.event(
            "llm_end", "tool" to tool, "outcome" to outcome, "thermal" to ThermalPolicy.name(thermal.status()),
            "tokens" to stats?.outputTokens, "ms" to stats?.let { it.promptMs + it.outputMs },
        )
    }

    private companion object {
        /** Varied enough for styles, steady enough for translation (the bake-off of #127 ran at 0.7). */
        const val TEMPERATURE = 0.7f

        /** The `style` of an own instruction's `llm_run` (#328). */
        const val OWN = "OWN"
    }
}
