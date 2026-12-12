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
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm
import com.github.dm17ryk.smartaikeyboard.llm.Style
import com.github.dm17ryk.smartaikeyboard.llm.ThermalPolicy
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
class StylePanelController(
    private val context: Context,
    private val host: Host,
    /** The model runs, shared in code with the one-tap tools (#289). */
    private val runner: StyleEngine = StyleRunner(context),
) {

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

    /** The model of the answer on screen: its format cleans the answer, its name is shown (#327). */
    private var model = runner.model
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private var targets = listOf(StylePanelLogic.SAME_LANGUAGE)
    private var target = 0
    private var style = Style.DEFAULT
    private var scope: Scope? = null
    private var answer = ""
    /** The model writes an answer now; the main button shows Stop. */
    var running = false
        private set
    private var applied: Applied? = null

    val view = StylePanelView(context).also { v ->
        v.onAbc = { host.close() }
        v.onAction = { if (running) stop("Stopped") else run() }
        v.onInsert = { put("insert") { s, text -> RewriteEdit.insert(s, text) } }
        v.onAdd = { put("add") { s, text -> RewriteEdit.add(s, text) } }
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
        model = runner.model
        view.showStatus(
            if (runner.modelReady) "Runs on this phone with ${model.name}. Nothing leaves it."
            else "Download the model first: Settings → On-device AI. The ${actionLabel()} button opens it."
        )
        refresh()
    }

    /** The panel is going away: stop a running style, close the menus. */
    fun close() {
        if (running) stop(null)
        // An answer left on screen unused (Debug mode only, #327).
        if (answer.isNotEmpty() && !answerUsed) logAction("close")
        answerUsed = true
        menus.close()
    }

    /** The answer on screen was inserted, added, replaced or closed: recorded once (#327). */
    private var answerUsed = false

    /**
     * Debug mode only (#327): what the user did with an answer (insert, add, regenerate, undo, close),
     * which model wrote it, the style and the languages; never the text.
     */
    private fun logAction(action: String) {
        DebugLog.event(
            "llm_result", "action" to action, "model" to model.id, "sha" to model.shaPrefix,
            "quant" to model.quantisation, "style" to style.name, "into" to promptTarget(scope?.text),
            "from" to StylePanelLogic.guessLanguage(scope?.text),
        )
    }

    /** The keyboard hid: on a warm or hot phone the model is unloaded now, so it holds no memory or power. */
    fun keyboardHidden() {
        close()
        runner.keyboardHidden()
    }

    fun applyTheme(theme: KeyboardTheme) {
        view.applyTheme(theme)
        menus.inputBar.applyTheme(theme)
    }

    fun destroy() {
        close()
        runner.destroy()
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
    private fun readField(window: Int = RewriteEdit.WINDOW): RewriteEdit.Field? =
        RewriteEdit.read(host.inputConnection, host.selStart, host.selEnd, window)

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
        if (!runner.modelReady) {
            host.openAiSettings()
            return
        }
        if (running) stop(null)
        if (answer.isNotEmpty() && !answerUsed) logAction("regenerate")
        val into = promptTarget(text)
        // Running before the start: when the model process cannot be reached, the runner ends the run
        // (onError) before start returns, and nothing after it may show the panel running again.
        val previous = answer
        val previousModel = model
        model = runner.model
        answerUsed = false
        answer = ""
        running = true
        view.showAnswer("")
        view.showStatus("Starting…")
        refresh()
        // The runner sees only the latest run's callbacks: a stopped one is never shown here.
        var run = 0
        val started = runner.start(chosen, into, text, object : LlmClient.Listener {
            override fun onLoading() = view.showStatus("Loading the model…")

            override fun onLoaded(device: String, millis: Long) = view.showStatus(StylePanelLogic.onPhone(device, model.name))

            override fun onPiece(text: String) {
                answer += text
                view.showAnswer(model.format.clean(answer))
            }

            /**
             * [slowed] is what the service applied, not this panel's reading before the model loaded. An
             * answer [cutOff] at its length limit stays on screen to check before Insert, with a note.
             */
            override fun onDone(stats: NativeLlm.Stats?, slowed: Boolean, cutOff: Boolean) {
                running = false
                refresh()
                runner.status { s ->
                    if (!runner.isCurrent(run)) return@status
                    val seconds = stats?.let { " · %.1f s".format((it.promptMs + it.outputMs) / 1000.0) }.orEmpty()
                    val warm = if (slowed) " · slower: the phone is warm" else ""
                    val cut = if (cutOff) " · cut short: the answer reached its length limit" else ""
                    // A playful style or slang (#150): a small model knows it poorly, so say so.
                    val funNote = if (chosen.forFun) "${context.getString(R.string.fun_note)} · " else ""
                    view.showStatus(funNote + StylePanelLogic.onPhone(s.loadedDevice, model.name) + seconds + warm + cut)
                }
            }

            override fun onError(message: String) = failed(message)

            /** The service flags a heat stop (LlmProtocol.KEY_HOT); the panel chooses the words. */
            override fun onHot() = failed(ThermalPolicy.HOT_MESSAGE)

            private fun failed(message: String) {
                running = false
                view.showStatus(message)
                refresh()
            }
        })
        if (started == null) {
            // Too hot to start: nothing runs, and the listener hears nothing. The panel shows what it
            // showed before, and a new target or style must still show its own button label.
            running = false
            answer = previous
            model = previousModel
            if (previous.isEmpty()) view.showAnswer(text, hint = true) else view.showAnswer(model.format.clean(previous))
            view.showStatus(ThermalPolicy.HOT_MESSAGE)
            refresh()
            return
        }
        run = started    }

    /** Stops the running style; [note] replaces the status line when given. */
    private fun stop(note: String?) {
        runner.stop()
        running = false
        note?.let { view.showStatus(it) }
        refresh()
    }

    private fun put(action: String, make: (Scope, String) -> Edit) {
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
        logAction(action)
        answerUsed = true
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
            logAction("undo")
            scope = last.scopeBefore
            view.showStatus("Undone")
        }
        refresh()
    }

    private fun write(edit: Edit): Boolean {
        val ic = host.inputConnection ?: return false
        host.finishWord()
        RewriteEdit.write(ic, edit)
        return true
    }

    private fun refresh() = view.setActions(
        running = running,
        actionLabel = actionLabel(),
        canApply = scope != null && model.format.clean(answer).isNotBlank(),
        canUndo = applied != null,
    )

    private fun actionLabel() = style.action(translating = promptTarget(scope?.text) != null)

    companion object {
        /** The panel's last target language and style; Restore defaults keeps the language (see SettingsReset). */
        const val PREFS = "style_panel"
        const val KEY_TARGET = "target"
        const val KEY_STYLE = "style"
    }
}
