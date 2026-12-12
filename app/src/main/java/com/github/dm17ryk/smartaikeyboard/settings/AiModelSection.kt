package com.github.dm17ryk.smartaikeyboard.settings

import com.github.dm17ryk.smartaikeyboard.ime.StylePanelLogic
import com.github.dm17ryk.smartaikeyboard.llm.ModelEntry
import com.github.dm17ryk.smartaikeyboard.llm.ModelStore
import com.github.dm17ryk.smartaikeyboard.llm.NativeLlm

// The On-device AI page's Model section (#341): the model the keyboard runs now, the default or one of
// the user's own, as the Models page chose it.

/** Which panels run the model in use. */
internal const val MODEL_USED_BY = "Used by Fix & style and the one-tap tools, and by Translate when AI is picked"

/**
 * The Model section's lines for [entry]: its name, its details with Default or Your own, the name in
 * its file when it is shown by another, [readiness] with where it last ran ([device], the backend the
 * model process loaded it on; empty when not known), and the panels that run it.
 */
internal fun modelInUseLines(entry: ModelEntry, readiness: String, device: String): List<String> = buildList {
    add(entry.displayName)
    add(
        listOf(ModelStore.size(entry.sizeBytes), entry.quantisation, entry.format.label, entry.license, if (entry.builtIn) "Default" else "Your own")
            .filter { it.isNotBlank() }
            .joinToString(" · "),
    )
    entry.nameInFile?.let { add(nameInFileLine(it)) }
    val engine = StylePanelLogic.engineName(device)
    add(if (engine.isEmpty()) readiness else "$readiness · last ran on the $engine")
    add(MODEL_USED_BY)
}

/**
 * Whether [entry] can run: [ready] is the Models page's check (ModelRegistry.ready); the default not
 * ready says where its own download stands ([defaultState]).
 */
internal fun modelReadiness(entry: ModelEntry, ready: Boolean, defaultState: ModelStore.State): String = when {
    ready -> "Ready"
    !entry.builtIn -> "The file is missing"
    else -> when (defaultState) {
        ModelStore.State.Missing -> "Not downloaded: download it on Models"
        is ModelStore.State.Downloading -> "Downloading: ${ModelStore.gb(defaultState.done)} of ${ModelStore.gb(defaultState.total)}"
        ModelStore.State.Checking -> "Checking the download…"
        ModelStore.State.Ready -> "Ready"
        is ModelStore.State.Failed -> defaultState.reason
    }
}

/**
 * What Try it says when [entry] failed to load or stopped the model process on [device]. A forced
 * backend may simply be missing on this phone (the engine tries only that one), so it is named and Auto
 * suggested. Try it never changes the keyboard's model for a failure: the panel's own run decides that.
 */
internal fun tryItFailure(entry: ModelEntry, device: NativeLlm.Device, message: String): String =
    if (device == NativeLlm.Device.AUTO) message else "${entry.displayName} did not run on the ${device.name}; it may run on Auto. $message"

/** Try it's info line: the model that answered, where ([device]; "Done" when not known), then [tail]. */
internal fun tryItInfo(entry: ModelEntry, device: String, tail: String): String =
    "${entry.displayName} · ${StylePanelLogic.engineName(device).ifEmpty { "Done" }}$tail"
