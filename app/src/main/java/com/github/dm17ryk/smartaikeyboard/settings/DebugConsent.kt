package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Debug mode asks before it starts recording and before it deletes (#231). Plain words: a tester
// should know what is recorded, what never is, where it goes, and how to stop it.

/** What Debug mode records, what it never records, where it goes, and how to stop it. */
internal const val DEBUG_CONSENT_TEXT =
    "While Debug mode is on, the keyboard keeps a log on this phone of:\n" +
        "• the keys you press, with where you touched them\n" +
        "• the suggestions and corrections it shows\n" +
        "• the name of the app you type in, and the kind of field\n" +
        "• the text of fields where it may learn, when you close the keyboard\n\n" +
        "It never records password, e-mail or web address fields, fields that ask not to be learned from, " +
        "incognito fields, or anything while learning from typing is off.\n\n" +
        "The log stays on this phone. It leaves only when you tap Share logs and pick an app, or, if a GitHub " +
        "token is saved, when it is uploaded to the developer's private debug repository. Crash reports kept " +
        "on the phone go with it.\n\n" +
        "You can turn Debug mode off at any time. Turning it off deletes the logs waiting on the phone."

/** What turning Debug mode off does. */
internal const val DEBUG_OFF_TEXT =
    "Recording stops, and the logs waiting on this phone are deleted. Logs you already shared or uploaded " +
        "are not deleted from where they went. Crash reports stay on the crash card."

/** Asks before Debug mode starts recording; [onYes] only when the user agrees. Cancel leaves it off. */
internal fun Activity.confirmDebugOn(onYes: () -> Unit) {
    MaterialAlertDialogBuilder(this)
        .setTitle("Turn on Debug mode?")
        .setMessage(DEBUG_CONSENT_TEXT)
        .setPositiveButton("Turn on") { _, _ -> onYes() }
        .setNegativeButton("Cancel", null)
        .show()
}

/** Asks before Debug mode stops and deletes the waiting logs; [onYes] only when the user agrees. */
internal fun Activity.confirmDebugOff(onYes: () -> Unit) {
    MaterialAlertDialogBuilder(this)
        .setTitle("Turn off Debug mode?")
        .setMessage(DEBUG_OFF_TEXT)
        .setPositiveButton("Turn off and delete") { _, _ -> onYes() }
        .setNegativeButton("Cancel", null)
        .show()
}
