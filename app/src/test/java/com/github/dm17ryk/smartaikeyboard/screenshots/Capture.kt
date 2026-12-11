package com.github.dm17ryk.smartaikeyboard.screenshots

import android.app.Activity
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import com.dropbox.differ.SimpleImageComparator
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureRoboImage
import org.robolectric.Shadows.shadowOf

/**
 * How the images are kept and compared (#261). Half size: the images stay small in the repository
 * and easy to review, and text is still readable. A small tolerance covers anti-aliasing that differs
 * between machines (images recorded on Windows or macOS, compared on CI's Linux); a moved or resized
 * view changes far more pixels than that.
 */
val screenshotOptions = RoborazziOptions(
    recordOptions = RoborazziOptions.RecordOptions(resizeScale = 0.5),
    compareOptions = RoborazziOptions.CompareOptions(
        changeThreshold = 0.002F,
        imageComparator = SimpleImageComparator(maxDistance = 0.007F, hShift = 1, vShift = 1),
    ),
)

/** Runs what is due on the main thread: posted layout work, page builds, results of background loads. */
fun idle() = shadowOf(Looper.getMainLooper()).idle()

/** Runs the main thread until [done], for work that ends on a background thread; fails after [timeoutMs]. */
fun idleUntil(what: String, timeoutMs: Long = 20_000, done: () -> Boolean) {
    val end = System.currentTimeMillis() + timeoutMs
    while (true) {
        idle()
        if (done()) return
        check(System.currentTimeMillis() < end) { "timed out waiting for $what" }
        Thread.sleep(10)
    }
}

/** Draws the whole window of [activity] into the image [name] (a path under app/src/test/screenshots). */
fun capture(activity: Activity, name: String) {
    val decor = activity.window.decorView
    stabilizeTexts(decor)
    idle()
    decor.captureRoboImage("$name.png", screenshotOptions)
}

/**
 * Text that changes with every build, not with the layout: the build time and commit on About, and
 * the number of change notes (every PR adds one). Each is replaced by a fixed placeholder of the same
 * kind, so the images change only when the screens do.
 */
private val volatileTexts = listOf(
    Regex("""Built .*?, (on CI|locally on a PC)""") to "Built 2026-01-01 12:00, on CI",
    Regex("""Commit \S+ on [^\s,]+(, with uncommitted changes)?""") to "Commit 0000000 on master",
    Regex("""\d+ changes, \d+ new with this update""") to "99 changes, 9 new with this update",
    Regex("""\d+ to test, untried first""") to "9 to test, untried first",
    Regex("""🧪 \d+ to test · """) to "🧪 9 to test · ",
)

private fun stabilizeTexts(view: View) {
    if (view is TextView && view !is android.widget.EditText) {
        val text = view.text?.toString().orEmpty()
        val fixed = volatileTexts.fold(text) { t, (pattern, placeholder) -> pattern.replace(t, placeholder) }
        if (fixed != text) view.text = fixed
    }
    if (view is ViewGroup) for (i in 0 until view.childCount) stabilizeTexts(view.getChildAt(i))
}

/** Every view under [root], depth first. */
fun descendants(root: View): Sequence<View> = sequence {
    yield(root)
    if (root is ViewGroup) for (i in 0 until root.childCount) yieldAll(descendants(root.getChildAt(i)))
}
