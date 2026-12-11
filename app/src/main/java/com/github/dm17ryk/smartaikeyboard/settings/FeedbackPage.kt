package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.widget.LinearLayout
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.R
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackDevice
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackKind
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackMessage
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackOutbox
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackPayload
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackRelay
import com.github.dm17ryk.smartaikeyboard.feedback.FeedbackResult
import com.github.dm17ryk.smartaikeyboard.feedback.QueuedFeedback
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout

/**
 * The form's state while the app runs (#278): kept in memory so a rebuilt page (the phone turned,
 * a send finished) shows what was typed, and never written to disk. Main thread only.
 */
internal object FeedbackDraft {
    var kind = FeedbackKind.BUG
    var title = ""
    var text = ""
    var contact = ""
    /** "Add the build, phone model and Android version": on by default, for bugs only. */
    var addDevice = true
    /** What the page shows in place of the form after a send ([title] and [text]); null for the form. */
    var result: Pair<String, String>? = null

    /** The form for [kind], opened from a feedback row: what was typed stays, an old result goes. */
    fun startWith(kind: FeedbackKind) {
        this.kind = kind
        result = null
    }

    /** After a message went (or was kept to go later): an empty form for the next one. */
    fun clearMessage() {
        title = ""
        text = ""
        contact = ""
        addDevice = true
    }

    /** The message as the form holds it, with [device] only for a bug with the switch on. */
    fun message(device: FeedbackDevice): FeedbackMessage = message(kind, title, text, contact, addDevice, device)

    /** [FeedbackMessage] from the form's fields: the phone details only for a bug, and only when [addDevice]. */
    fun message(kind: FeedbackKind, title: String, text: String, contact: String, addDevice: Boolean, device: FeedbackDevice) =
        FeedbackMessage(kind, title, text, contact.ifBlank { null }, device.takeIf { kind == FeedbackKind.BUG && addDevice })
}

/**
 * The text fields' IME options: never learn from them (#278). Typegrain then also pauses DebugLog,
 * so neither their key events nor their text are logged (LlmKeyboardService.applyLearning); other
 * keyboards that honour the flag do not learn either.
 */
internal const val FEEDBACK_FIELD_IME_OPTIONS = EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING

/** Opens the feedback form for [kind] (#278). */
internal fun SettingsHost.openFeedback(kind: FeedbackKind) {
    FeedbackDraft.startWith(kind)
    open(SettingsPage.FEEDBACK)
}

/**
 * Send feedback (#278): a bug, a feature request, an idea or a question, sent privately to the
 * developer through the crash relay, no GitHub account needed. The user picks the kind (preselected
 * from the row tapped), writes a title, the text and an optional contact; for a bug, the build, the
 * phone model and the Android version are added unless switched off, and the page shows exactly
 * what they are. Preview shows the whole message as it will go, and Send sends it. A message that
 * cannot go now is kept on the phone and goes later ([FeedbackOutbox]); every outcome is said.
 * Open on GitHub stays as the other way. In a build without the relay, only that way is offered.
 */
fun feedbackPage(host: SettingsHost): PageContent {
    val ctx = host.activity
    if (!FeedbackRelay.available) return PageContent(unavailable(ctx))
    FeedbackDraft.result?.let { (title, text) -> return PageContent(resultView(host, title, text)) }

    val draft = FeedbackDraft
    val device = FeedbackRelay.device(ctx)
    val waiting = ctx.column()
    val showWaiting = { list: List<QueuedFeedback> -> ctx.onUi { fillWaiting(ctx, waiting, list) } }

    lateinit var deviceSwitch: View
    lateinit var deviceNote: TextView
    fun updateDevice() {
        val bug = draft.kind == FeedbackKind.BUG
        deviceSwitch.visibility = if (bug) View.VISIBLE else View.GONE
        deviceNote.visibility = if (bug) View.VISIBLE else View.GONE
        val sent = FeedbackPayload.clean(draft.message(device)).device
        deviceNote.text = if (sent != null) {
            ctx.getString(R.string.feedback_form_device_adds, sent.build, sent.model, sent.android)
        } else {
            ctx.getString(R.string.feedback_form_device_none)
        }
    }

    val status = ctx.note("").apply { visibility = View.GONE }
    val root = ctx.column {
        addView(ctx.note(ctx.getString(R.string.feedback_form_intro)))
        addView(ctx.subheading(ctx.getString(R.string.feedback_form_kind)))
        val kinds = FeedbackKind.entries
        addView(ctx.choiceRow(kinds.map { kindLabel(ctx, it) }, kinds.indexOf(draft.kind)) { i ->
            draft.kind = kinds[i]
            updateDevice()
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        val title = ctx.formField(
            ctx.getString(R.string.feedback_form_title_hint), draft.title, FeedbackPayload.MAX_TITLE_CHARS,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, multiLine = false,
        ) { draft.title = it }
        val text = ctx.formField(
            ctx.getString(R.string.feedback_form_text_hint), draft.text, FeedbackPayload.MAX_TEXT_CHARS,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE, multiLine = true,
        ) { draft.text = it }
        val contact = ctx.formField(
            ctx.getString(R.string.feedback_form_contact_hint), draft.contact, FeedbackPayload.MAX_CONTACT_CHARS,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, multiLine = false,
        ) { draft.contact = it }.apply { helperText = ctx.getString(R.string.feedback_form_contact_help) }
        listOf(title, text, contact).forEach { addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(8) }) }

        deviceSwitch = ctx.switch(ctx.getString(R.string.feedback_form_device_switch), draft.addDevice) {
            draft.addDevice = it
            updateDevice()
        }
        addView(deviceSwitch, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(8) })
        deviceNote = ctx.note("")
        addView(deviceNote)
        updateDevice()

        addView(ctx.note(ctx.getString(R.string.feedback_form_privacy)))
        addView(status)
        addView(ctx.button(ctx.getString(R.string.feedback_form_preview)) {
            val message = draft.message(device)
            if (!FeedbackPayload.isComplete(message)) {
                if (FeedbackPayload.clean(message).title.isEmpty()) title.error = ctx.getString(R.string.feedback_form_incomplete)
                if (FeedbackPayload.clean(message).text.isEmpty()) text.error = ctx.getString(R.string.feedback_form_incomplete)
                return@button
            }
            title.error = null
            text.error = null
            preview(host, message, status)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(8) })

        addView(ctx.navRow("🐙", ctx.getString(R.string.feedback_form_open_github), ctx.getString(R.string.feedback_form_open_github_desc)) {
            openOnGithub(ctx, draft.kind)
        }, navRowParams(ctx).apply { topMargin = ctx.dp(16) })

        addView(waiting)
    }
    // Opening the form tries the messages still waiting, then lists what is left.
    FeedbackRelay.flush(ctx, showWaiting)
    return PageContent(root, onStart = { FeedbackRelay.pending(ctx, showWaiting) })
}

/** The preview: exactly what will be sent, where it goes, then Send or Edit. */
private fun preview(host: SettingsHost, message: FeedbackMessage, status: TextView) {
    val ctx = host.activity
    val id = FeedbackRelay.formId(ctx)
    val json = FeedbackPayload.json(message, id) ?: return
    val sent = FeedbackPayload.clean(message)
    MaterialAlertDialogBuilder(ctx)
        .setTitle(R.string.feedback_preview_title)
        .setMessage(previewText(ctx, sent, id))
        .setPositiveButton(R.string.feedback_preview_send) { _, _ -> send(host, sent, json, status) }
        .setNegativeButton(R.string.feedback_preview_edit, null)
        .show()
}

/** The message as it will go, field by field, with where it goes and the form's id. */
private fun previewText(ctx: Context, sent: FeedbackMessage, id: String): String = buildString {
    append(ctx.getString(R.string.feedback_preview_private)).append("\n\n")
    append(ctx.getString(R.string.feedback_preview_kind, kindLabel(ctx, sent.kind))).append('\n')
    append(ctx.getString(R.string.feedback_preview_title_line, sent.title)).append("\n\n")
    append(ctx.getString(R.string.feedback_preview_text)).append('\n').append(sent.text).append("\n\n")
    append(sent.contact?.let { ctx.getString(R.string.feedback_preview_contact, it) } ?: ctx.getString(R.string.feedback_preview_no_contact))
    append('\n')
    append(sent.device?.let { ctx.getString(R.string.feedback_preview_device, it.build, it.model, it.android) }
        ?: ctx.getString(R.string.feedback_preview_no_device))
    append("\n\n").append(ctx.getString(R.string.feedback_preview_id, id))
}

/** Sends [json] (the preview's message [sent]) and shows the outcome: a thank-you, kept for later, or why not. */
private fun send(host: SettingsHost, sent: FeedbackMessage, json: String, status: TextView) {
    val ctx = host.activity
    status.visibility = View.VISIBLE
    status.text = ctx.getString(R.string.feedback_sending)
    FeedbackRelay.submit(ctx, sent.kind, sent.title, json) { outcome ->
        // On the main thread even when the screen was rebuilt meanwhile (the phone turned): a message
        // that went or was kept leaves the draft, so the new screen never offers to send it twice.
        Handler(Looper.getMainLooper()).post {
            when (outcome) {
                FeedbackOutbox.Outcome.Sent -> showResult(host, R.string.feedback_thanks_title, ctx.getString(R.string.feedback_thanks_text))
                is FeedbackOutbox.Outcome.Queued -> showResult(host, R.string.feedback_kept_title, queuedText(ctx, outcome.result))
                is FeedbackOutbox.Outcome.Rejected -> status.text = ctx.getString(R.string.feedback_rejected, outcome.result.reason)
                is FeedbackOutbox.Outcome.NotQueued -> status.text = if (outcome.queueFull) {
                    ctx.getString(R.string.feedback_not_queued_full, FeedbackOutbox.MAX_QUEUED)
                } else {
                    ctx.getString(R.string.feedback_not_queued, reasonOf(outcome.result))
                }
            }
        }
    }
}

/**
 * The message went or is kept to go later: an empty form next time, and the result in its place.
 * A screen rebuilt meanwhile shows the result the next time the form opens.
 */
private fun showResult(host: SettingsHost, title: Int, text: String) {
    FeedbackDraft.clearMessage()
    FeedbackDraft.result = host.activity.getString(title) to text
    if (!host.activity.isDestroyed) host.open(SettingsPage.FEEDBACK)
}

/** Why a message is kept for later: a limit (and when a place frees) or no connection. */
internal fun queuedText(ctx: Context, result: FeedbackResult): String {
    if (result !is FeedbackResult.RateLimited) return ctx.getString(R.string.feedback_queued_offline)
    val after = result.retryAfterSeconds?.let { seconds ->
        android.text.format.DateFormat.getTimeFormat(ctx).format(java.util.Date(System.currentTimeMillis() + seconds * 1000))
    } ?: ctx.getString(R.string.feedback_queued_later)
    return when (result.code) {
        FeedbackResult.DAILY_CAP -> ctx.getString(R.string.feedback_queued_daily_cap, after)
        else -> ctx.getString(R.string.feedback_queued_install_limit, after)
    }
}

private fun reasonOf(result: FeedbackResult): String = when (result) {
    is FeedbackResult.Failed -> result.reason
    is FeedbackResult.Rejected -> result.reason
    is FeedbackResult.RateLimited -> result.code ?: "429"
    FeedbackResult.Sent -> ""
}

/** After a send: thank you (or kept for later), then Done or Send another. */
private fun resultView(host: SettingsHost, title: String, text: String): View {
    val ctx = host.activity
    return ctx.column {
        addView(TextView(ctx).apply {
            this.text = title
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 22f)
            setTypeface(typeface, Typeface.BOLD)
            setPadding(0, ctx.dp(16), 0, ctx.dp(8))
        })
        addView(TextView(ctx).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, 0, 0, ctx.dp(16))
        })
        addView(ctx.button(ctx.getString(R.string.feedback_done)) {
            FeedbackDraft.result = null
            ctx.onBackPressedDispatcher.onBackPressed()
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        addView(ctx.button(ctx.getString(R.string.feedback_send_another)) {
            FeedbackDraft.result = null
            host.open(SettingsPage.FEEDBACK)
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = ctx.dp(8) })
    }
}

/** A build without the relay: only GitHub. */
private fun unavailable(ctx: Activity): View = ctx.column {
    addView(ctx.note(ctx.getString(R.string.feedback_form_unavailable)))
    addView(ctx.navRow("🐙", ctx.getString(R.string.feedback_form_open_github), ctx.getString(R.string.feedback_form_open_github_desc)) {
        openOnGithub(ctx, FeedbackDraft.kind)
    }, navRowParams(ctx))
}

/** The messages kept on the phone: each with its title, why it waits (if refused), and Delete. */
private fun fillWaiting(ctx: Activity, box: LinearLayout, list: List<QueuedFeedback>) {
    box.removeAllViews()
    if (list.isEmpty()) return
    box.addView(ctx.section(ctx.getString(R.string.feedback_waiting_section)))
    box.addView(ctx.note(ctx.getString(R.string.feedback_waiting_note)))
    val refill = { left: List<QueuedFeedback> -> ctx.onUi { fillWaiting(ctx, box, left) } }
    list.forEach { item ->
        val label = item.kind?.let { "${kindLabel(ctx, it)}: ${item.title}" } ?: item.title
        box.addView(LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(ctx.column {
                addView(TextView(ctx).apply { text = label; setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f) })
                item.refused?.let { addView(ctx.note(ctx.getString(R.string.feedback_waiting_refused, it))) }
            }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(MaterialButton(ctx, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
                text = ctx.getString(R.string.feedback_waiting_delete)
                contentDescription = ctx.getString(R.string.feedback_waiting_delete_desc, item.title)
                setOnClickListener { FeedbackRelay.delete(ctx, item.id, refill) }
            })
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
    if (list.any { it.refused == null }) {
        box.addView(ctx.button(ctx.getString(R.string.feedback_waiting_try)) { FeedbackRelay.flush(ctx, refill) },
            LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    }
}

/** The kind's short name: Bug, Feature, Idea, Question. */
private fun kindLabel(ctx: Context, kind: FeedbackKind): String = ctx.getString(
    when (kind) {
        FeedbackKind.BUG -> R.string.feedback_kind_bug
        FeedbackKind.FEATURE -> R.string.feedback_kind_feature
        FeedbackKind.IDEA -> R.string.feedback_kind_idea
        FeedbackKind.QUESTION -> R.string.feedback_kind_question
    },
)

/**
 * A text field of the form: [hint] above, at most [max] characters with a counter, never learned
 * from or logged ([FEEDBACK_FIELD_IME_OPTIONS]) and left out of autofill. [onChange] gets each edit.
 */
private fun Context.formField(
    hint: String, value: String, max: Int, inputType: Int, multiLine: Boolean, onChange: (String) -> Unit,
): TextInputLayout {
    val layout = TextInputLayout(this).apply {
        this.hint = hint
        isCounterEnabled = true
        counterMaxLength = max
    }
    val edit = TextInputEditText(layout.context).apply {
        this.inputType = inputType
        imeOptions = FEEDBACK_FIELD_IME_OPTIONS or (if (multiLine) EditorInfo.IME_ACTION_NONE else EditorInfo.IME_ACTION_NEXT)
        filters = arrayOf(InputFilter.LengthFilter(max))
        if (multiLine) {
            minLines = 4
            maxLines = 12
            isSingleLine = false
        } else {
            isSingleLine = true
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        setText(value)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                onChange(s?.toString().orEmpty())
                layout.error = null
            }
        })
    }
    layout.addView(edit, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
    return layout
}

/** Runs [block] on the main thread unless the screen is gone. */
private fun Activity.onUi(block: () -> Unit) = runOnUiThread { if (!isDestroyed) block() }
