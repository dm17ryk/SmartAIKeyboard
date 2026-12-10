package com.github.dm17ryk.smartaikeyboard.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent
import com.google.android.material.dialog.MaterialAlertDialogBuilder

// Opening GitHub pages from Settings, and copying text, with the no-browser case handled.

// Opening a page and the no-browser dialog take an Activity: a dialog needs one, and starting a
// browser from any other context would need FLAG_ACTIVITY_NEW_TASK.

/** Opens [url] in the browser. Without one, says so and offers to copy the link. True when it opened. */
internal fun Activity.openLink(url: String): Boolean = try {
    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addCategory(Intent.CATEGORY_BROWSABLE))
    true
} catch (e: ActivityNotFoundException) {
    noBrowser(url)
    false
}

/**
 * Opens [url] in a Custom Tab, so a help page reads like part of the app (the browser's own tab
 * when it has no Custom Tabs). Without a browser, says so and offers to copy the link.
 */
internal fun Activity.openInTab(url: String): Boolean = try {
    CustomTabsIntent.Builder().setShowTitle(true).build().launchUrl(this, Uri.parse(url))
    true
} catch (e: ActivityNotFoundException) {
    noBrowser(url)
    false
}

/** There is no app to open [url]: say so, and offer to copy it. */
internal fun Activity.noBrowser(url: String) {
    MaterialAlertDialogBuilder(this)
        .setTitle("No browser")
        .setMessage("There is no browser on this phone to open the link. Copy it and open it on another device.")
        .setPositiveButton("Copy link") { _, _ -> copyText("Link", url) }
        .setNegativeButton("Close", null)
        .show()
}

/**
 * Puts [text] on the clipboard. Android 13+ confirms on its own; older versions get a short note.
 * Without a clipboard nothing is copied, and the note says so on every version.
 */
internal fun Context.copyText(label: String, text: String) {
    val clipboard = getSystemService(ClipboardManager::class.java)
    if (clipboard == null) {
        Toast.makeText(this, "Could not copy", Toast.LENGTH_SHORT).show()
        return
    }
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
}
