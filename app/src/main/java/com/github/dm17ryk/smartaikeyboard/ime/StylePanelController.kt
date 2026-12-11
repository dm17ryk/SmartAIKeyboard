package com.github.dm17ryk.smartaikeyboard.ime

import android.content.Context
import android.view.View
import android.view.inputmethod.InputConnection
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.debug.DebugLog
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Edit
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Pick
import com.github.dm17ryk.smartaikeyboard.ime.RewriteEdit.Scope
import com.github.dm17ryk.smartaikeyboard.llm.LlmClient
import com.github.dm17ryk.smartaikeyboard.llm.LlmModel
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm
import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.StylePrompt
import com.github.dm17ryk.smartaikeyboard.llm.ThermalPolicy
import com.github.dm17ryk.smartaikeyboard.llm.ThermalWatch
import com.github.dm17ryk.smartaikeyboard.translate.TranslateLogic
import com.github.dm17ryk.smartaikeyboard.ui.StylePanelView
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyboardTheme

/**
 * Runs the Fix & style panel (#127, #133): reads the selection or the whole field, runs the chosen
 * style on the on-device model, streams the answer into the panel, and puts it into the field (Insert
 * replaces the text, Add goes after it, Undo takes the last one back). Everything runs on the phone.
 * A hot phone (#148, ThermalPolicy) slows the model down or pauses it. The answer language and the style
 * are chosen in two drop-down menus (#207, [StylePanelMenus]).
 */
class StylePanelController(private val context: Context, private val host: Host) {

    /** What the panel needs from the keyboard service. */
    interface Host {
        val inputConnection: InputConnection?
        /** The selection as the editor last reported it (absolute; -1 when unknown). */
        val selStart: Int
        val selEnd: Int
        /** Whether the field takes line breaks ([RewriteEdit.isMultiLine]); a poem goes on one line otherwise. */
        val multiLine: Boolean
        /** Ends the word being typed, so the field holds plain text. */
        fun finishWord()
        /** Opens Settings → On-device AI (the model is not downloaded yet). */
        fun openAiSettings()
        fun feedback(v: View)
        fun close()
        /** Shows the keys with the menus' search line above them; until [stopTyping], keys type the search. */
        fun startTyping()
        /** Puts the panel back in place of the keys, as it was. */
        fun stopTyping()
    }

    private class Applied(val edit: Edit, val original: String, val scopeBefore: Scope)

    private val model = LlmModel.GEMMA4_E4B
    private val store by lazy { ModelStore(context) }
    private var client: LlmClient? = null
    private val thermal = ThermalWatch.create(context)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private var targets = listOf(StylePanelLogic.SAME_LANGUAGE)
    private var target = 0
    private var style = Style.DEFAULT
    private var scope: Scope? = null
    private var answer = ""
    private var running = false
    private var requestId = 0
    /** Bumped for every run and stop, so the callbacks of an older run are ignored. */
    private var generation = 0
    private var applied: Applied? = null

    val view = StylePanelView(context).also { v ->
        v.onAbc = { host.close() }
        v.onAction = { if (running) stop("Stopped") else run() }
        v.onInsert = { put { s, text -> RewriteEdit.insert(s, text) } }
        v.onAdd = { put { s, text -> RewriteEdit.add(s, text) } }
        v.onUndo = { undo() }
        v.feedback = { host.feedback(it) }
    }

    /** The language and style drop-downs (#207). */
    private val menus = StylePanelMenus(context, view, object : StylePanelMenus.Host {
        override fun startTyping() = host.startTyping()
        override fun stopTyping() = host.stopTyping()
        override fun feedback(v: View) = host.feedback(v)
    }).also { m ->
        m.currentTarget = { targets[target] }
        m.currentStyle = { style }
        m.onTarget = { t -> chooseTarget(t) }
        m.onStyle = { s -> chooseStyle(s) }
    }

    /** The line the menus' search is typed into, over the suggestions while the keys type it. */
    val inputBar get() = menus.inputBar

    /** The keys type into the language search (see [StylePanelMenus]). */
    val searching get() = menus.searching

    fun type(text: String) = menus.type(text)
    fun backspace() = menus.backspace()
    fun deleteWord() = menus.deleteWord()
    fun doneTyping() = menus.doneTyping()

    /** Back: ends the search or closes an open menu; false when there was none. */
    fun back(): Boolean = menus.back()

    /** Whether Back has something to close here: the search or an open menu. */
    val canGoBack get() = menus.searching || view.openMenu != null

    /** Called each time the panel opens: [keyboardCodes] are the keyboard's languages ("en", "ru"…). */
    fun open(keyboardCodes: List<String>) {
        targets = StylePanelLogic.targets(keyboardCodes)
        menus.targets = targets
        menus.close()
        // Saved as the code; older versions saved the English name.
        val saved = prefs.getString(KEY_TARGET, null)
        target = targets.indexOfFirst { it.code == saved || (it.code != null && it.language == saved) }.coerceAtLeast(0)
        val savedStyle = Style.entries.firstOrNull { it.name == prefs.getString(KEY_STYLE, null) } ?: Style.DEFAULT
        style = StyleMenu.styleAfterTarget(savedStyle, targets[target].code)
        showChoices()
        answer = ""
        applied = null
        host.finishWord()
        readScope()
        view.showStatus(
            if (store.state(model) == ModelStore.State.Ready) "Runs on this phone. Nothing leaves it."
            else "Download the model first: Settings → On-device AI. The ${actionLabel()} button opens it."
        )
        refresh()
    }

    /** The panel is going away: stop a running style, close the menus. */
    fun close() {
        if (running) stop(null)
        menus.close()
    }

    /** The keyboard hid: on a warm or hot phone the model is unloaded now, so it holds no memory or power. */
    fun keyboardHidden() {
        close()
        val c = client ?: return
        val status = thermal.status()
        if (!ThermalPolicy.unloadWhenHidden(status)) return
        DebugLog.event("llm_unload", "thermal" to ThermalPolicy.name(status))
        c.unload()
    }

    fun applyTheme(theme: KeyboardTheme) {
        view.applyTheme(theme)
        menus.inputBar.applyTheme(theme)
    }

    fun destroy() {
        close()
        client?.close()
        client = null
    }

    private fun readScope() {
        scope = null
        val field = readField()
        if (field == null) {
            view.showAnswer("This field's text cannot be read.", hint = true)
            return
        }
        when (val pick = RewriteEdit.pick(field)) {
            is Pick.Ok -> {
                scope = pick.scope
                view.showAnswer(pick.scope.text, hint = true)
            }
            Pick.Empty -> view.showAnswer("Type or select some text first.", hint = true)
            Pick.TooLong -> view.showAnswer(
                "The text is too long. Select a part of it, up to ${RewriteEdit.MAX_CHARS} characters.", hint = true,
            )
        }
    }

    /** The field around the cursor, [window] characters on each side (more when checking a long answer). */
    private fun readField(window: Int = RewriteEdit.WINDOW): RewriteEdit.Field? {
        val ic = host.inputConnection ?: return null
        val start = minOf(host.selStart, host.selEnd)
        if (start < 0) return null
        val before = ic.getTextBeforeCursor(window, 0)?.toString() ?: return null
        val selected = ic.getSelectedText(0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(window, 0)?.toString().orEmpty()
        return RewriteEdit.Field(before, selected, after, start, start + selected.length)
    }

    /** Another answer language: a slang that does not write it gives way to the default style (#207). */
    private fun chooseTarget(chosen: StylePanelLogic.Target) {
        target = targets.indexOf(chosen).coerceAtLeast(0)
        style = StyleMenu.styleAfterTarget(style, targets[target].code)
        saveChoices()
        rerunIfShown()
    }

    /** A pick only selects; the main button runs it. A slang brings its own answer language (#207). */
    private fun chooseStyle(chosen: Style) {
        style = chosen
        val code = StyleMenu.targetAfterStyle(chosen, targets[target].code)
        if (code != targets[target].code) {
            target = targets.indexOfFirst { it.code == code }.takeIf { it >= 0 } ?: target
        }
        saveChoices()
        rerunIfShown()
    }

    private fun saveChoices() {
        prefs.edit().putString(KEY_TARGET, targets[target].code).putString(KEY_STYLE, style.name).apply()
        showChoices()
    }

    /** The two drop-down buttons: "Same language ▾" or "🇷🇺 Русский ▾", and "Fix errors ▾". */
    private fun showChoices() {
        val t = targets[target]
        val language = t.code?.let { "${TranslateLogic.flag(it)} ${t.label}" } ?: t.label
        view.setChoices(language, StylePanelLogic.chipLabel(style))
    }

    /** The language the prompt asks for (null: a rewrite in the text's language); see [StylePanelLogic.promptTarget]. */
    private fun promptTarget(text: String?): String? =
        StylePanelLogic.promptTarget(style, targets[target], StylePanelLogic.guessLanguage(text))

    /** With an answer on screen (or on its way), a new choice runs at once, so answers are easy to compare. */
    private fun rerunIfShown() {
        if (running || answer.isNotEmpty()) run() else refresh()
    }

    private fun run() {
        // No usable text when the panel opened (empty, or too long): the user may have selected a part since.
        if (scope == null) readScope()
        val chosen = style
        val text = scope?.text ?: return
        if (store.state(model) != ModelStore.State.Ready) {
            host.openAiSettings()
            return
        }
        if (running) stop(null)
        // The model process applies the limits, read again when the model has loaded; checking here too
        // keeps a hot phone from even starting it. The request asks for the full answer, so the service
        // can give it if the phone cooled down meanwhile; these limits are only this check and the log.
        val heat = thermal.status()
        val maxTokens = StylePanelLogic.maxTokens(text)
        val limits = ThermalPolicy.limits(heat, maxTokens)
        val into = promptTarget(text)
        DebugLog.event(
            "llm_run", "style" to chosen.name, "translate" to (into != null),
            "chars" to text.length, "thermal" to ThermalPolicy.name(heat),
            "threads" to limits.threads, "maxTokens" to limits.maxTokens,
        )
        if (!limits.allowed) {
            // A late status line of the last answer must not replace the warning, and a new target or
            // style must still show its own button label.
            generation++
            logEnd("hot", null)
            view.showStatus(ThermalPolicy.HOT_MESSAGE)
            refresh()
            return
        }
        val run = ++generation
        answer = ""
        running = true
        view.showAnswer("")
        view.showStatus("Starting…")
        refresh()
        val prompt = StylePrompt.prompt(model.format, chosen, into, text)
        val c = client ?: LlmClient(context).also { client = it }
        requestId = c.generate(
            store.file(model).path, NativeLlm.Device.AUTO, prompt, maxTokens, TEMPERATURE,
            object : LlmClient.Listener {
                override fun onLoading() {
                    if (run == generation) view.showStatus("Loading the model…")
                }

                override fun onLoaded(device: String, millis: Long) {
                    if (run == generation) view.showStatus(onPhone(device))
                }

                override fun onPiece(text: String) {
                    if (run != generation) return
                    answer += text
                    view.showAnswer(model.format.clean(answer))
                }

                /** [slowed] is what the service applied, not this panel's reading before the model loaded. */
                override fun onDone(stats: NativeLlm.Stats?, slowed: Boolean) {
                    logEnd(if (run == generation) "done" else "stopped", stats)
                    if (run != generation) return
                    running = false
                    refresh()
                    c.status { s ->
                        if (run != generation) return@status
                        val seconds = stats?.let { " · %.1f s".format((it.promptMs + it.outputMs) / 1000.0) }.orEmpty()
                        val warm = if (slowed) " · slower: the phone is warm" else ""
                        // A playful style or slang (#150): a small model knows it poorly, so say so.
                        val funNote = if (chosen.forFun) "${context.getString(R.string.fun_note)} · " else ""
                        view.showStatus(funNote + onPhone(s.loadedDevice) + seconds + warm)
                    }
                }

                override fun onError(message: String) = failed("error", message)

                /** The service flags a heat stop (LlmProtocol.KEY_HOT); the panel chooses the words. */
                override fun onHot() = failed("hot", ThermalPolicy.HOT_MESSAGE)

                private fun failed(outcome: String, message: String) {
                    logEnd(outcome, null)
                    if (run != generation) return
                    running = false
                    view.showStatus(message)
                    refresh()
                }
            },
        )
    }

    /** Debug mode: how a run ended and the thermal status then, so heat can be traced to a run (#148). */
    private fun logEnd(outcome: String, stats: NativeLlm.Stats?) {
        DebugLog.event(
            "llm_end", "outcome" to outcome, "thermal" to ThermalPolicy.name(thermal.status()),
            "tokens" to stats?.outputTokens, "ms" to stats?.let { it.promptMs + it.outputMs },
        )
    }

    /** Stops the running style; [note] replaces the status line when given. */
    private fun stop(note: String?) {
        client?.cancel(requestId)
        generation++
        running = false
        note?.let { view.showStatus(it) }
        refresh()
    }

    private fun put(make: (Scope, String) -> Edit) {
        val s = scope ?: return
        // A poem keeps its line breaks and indents (#282), unless the field has one line.
        val text = RewriteEdit.forField(model.format.clean(answer), host.multiLine)
        if (text.isEmpty() || running) return
        // The field may have changed since the panel read it (a paste from the toolbar, another app):
        // write only over the text the answer was made from.
        val field = readField(RewriteEdit.windowFor(s.text.length))
        if (field == null || !RewriteEdit.stillHolds(field, s)) {
            answer = ""
            applied = null
            readScope()
            view.showStatus("The text has changed. Pick a style again.")
            refresh()
            return
        }
        val edit = make(s, text)
        // A second Insert of the same answer changes nothing; keep the undo record of the first.
        if (RewriteEdit.changesNothing(s, edit)) {
            view.showStatus("Already inserted")
            return
        }
        if (!write(edit)) return
        applied = Applied(edit, RewriteEdit.replaced(s, edit), s)
        // After Insert the answer is the text the next style works on (if it is not too long for one);
        // after Add the text stays.
        if (edit.start != edit.end) {
            scope = Scope(edit.start, edit.start + edit.replacement.length, edit.replacement)
                .takeIf { edit.replacement.length <= RewriteEdit.MAX_CHARS }
        }
        view.showStatus(if (edit.start == edit.end) "Added after the text" else "Inserted")
        refresh()
    }

    private fun undo() {
        val last = applied ?: return
        applied = null
        val field = readField(RewriteEdit.windowFor(last.edit.replacement.length))
        if (field == null || !RewriteEdit.canUndo(field, last.edit)) {
            view.showStatus("The text has changed since, so there is nothing to undo.")
        } else if (write(RewriteEdit.undo(last.edit, last.original))) {
            scope = last.scopeBefore
            view.showStatus("Undone")
        }
        refresh()
    }

    private fun write(edit: Edit): Boolean {
        val ic = host.inputConnection ?: return false
        host.finishWord()
        ic.beginBatchEdit()
        ic.setSelection(edit.start, edit.end)
        ic.commitText(edit.replacement, 1)
        ic.endBatchEdit()
        return true
    }

    private fun refresh() = view.setActions(
        running = running,
        actionLabel = actionLabel(),
        canApply = scope != null && model.format.clean(answer).isNotBlank(),
        canUndo = applied != null,
    )

    private fun actionLabel() = style.action(translating = promptTarget(scope?.text) != null)

    private fun onPhone(device: String): String {
        val engine = StylePanelLogic.engineName(device)
        return if (engine.isEmpty()) "On this phone" else "On this phone · $engine"
    }

    companion object {
        /** The panel's last target language and style; Restore defaults keeps the language (see SettingsReset). */
        const val PREFS = "style_panel"
        const val KEY_TARGET = "target"
        const val KEY_STYLE = "style"
        /** Varied enough for styles, steady enough for translation (the bake-off of #127 ran at 0.7). */
        private const val TEMPERATURE = 0.7f
    }
}
