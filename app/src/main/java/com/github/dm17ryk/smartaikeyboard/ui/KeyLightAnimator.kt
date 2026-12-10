package com.github.dm17ryk.smartaikeyboard.ui

import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.widget.TextView
import com.github.dm17ryk.smartaikeyboard.ui.theme.Backlight
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyLights
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeyPalette
import com.github.dm17ryk.smartaikeyboard.ui.theme.KeycapDrawable
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightEffect
import com.github.dm17ryk.smartaikeyboard.ui.theme.LightPress

/**
 * Runs the key lights: every frame (about 30 per second) it asks [KeyLights] for the light under
 * each key and hands it to the key's [KeycapDrawable]; letter legends take on the light while staying
 * readable, and stay dimmed when the backlight is down. It runs only while the keyboard is shown and the effect moves or a press still glows.
 */
class KeyLightAnimator {

    private class Lit(val cap: KeycapDrawable, val label: TextView?, val palette: KeyPalette) {
        var x = -1f
        var y = -1f
    }

    var effect: LightEffect = LightEffect.NONE
    /** 0..1 scale of every light. */
    var brightness = 0.8f
    /** The legend backlight (#161), applied to lit legends too; registered palettes hold the theme's own legend. */
    var backlightPct = Backlight.NEUTRAL

    private var root: View? = null
    private val keys = mutableListOf<Lit>()
    private val presses = ArrayList<LightPress>()
    private var running = false
    private var lastFrameMs = 0L
    private var frames = 0
    private var laidOutW = 0
    private var laidOutH = 0

    private val frame = Choreographer.FrameCallback { tick() }

    /** Starts over for a freshly built keyboard in [root]. */
    fun reset(root: View) {
        stop()
        clearLights()
        this.root = root
        keys.clear()
        presses.clear()
        laidOutW = 0; laidOutH = 0
    }

    /** Adds a key; its legend [label], if given, is tinted by the light. */
    fun register(cap: KeycapDrawable, palette: KeyPalette, label: TextView? = null) {
        val lit = Lit(cap, label, palette)
        keys += lit
        cap.onPress = {
            if (effect.reactive) {
                locate()
                if (lit.x >= 0f) presses += LightPress(lit.x, lit.y, SystemClock.uptimeMillis())
                start()
            }
        }
    }

    /** Begins drawing; call after the keys are laid out or when the keyboard is shown again. */
    fun start() {
        if (effect == LightEffect.NONE) { clearLights(); return }
        if (running || root == null) return
        running = true
        lastFrameMs = 0L
        frames = 0
        Choreographer.getInstance().postFrameCallback(frame)
    }

    fun stop() {
        if (!running) return
        running = false
        Choreographer.getInstance().removeFrameCallback(frame)
    }

    private fun tick() {
        if (!running) return
        val r = root
        if (r == null || !r.isShown) { running = false; return }
        val now = SystemClock.uptimeMillis()
        if (now - lastFrameMs >= FRAME_MS) {
            lastFrameMs = now
            draw(now)
        }
        // Layout may not be done on the first frames: keep going until every key has a place.
        val unplaced = ++frames < PLACE_FRAMES && keys.any { it.x < 0f }
        val keepGoing = unplaced || effect.animated || (effect.reactive && KeyLights.anyAlive(presses, now))
        if (keepGoing) {
            Choreographer.getInstance().postFrameCallback(frame)
        } else {
            running = false
            presses.clear()
            if (effect.reactive) draw(now)
        }
    }

    private fun draw(now: Long) {
        locate()
        presses.removeAll { now - it.atMs > KeyLights.PRESS_LIFE_MS }
        for (k in keys) {
            if (k.x < 0f) continue
            val raw = KeyLights.light(effect, k.x, k.y, now, presses)
            val a = ((raw ushr 24) * brightness).toInt()
            val light = if (a == 0) 0 else (raw and 0x00FFFFFF) or (a shl 24)
            k.cap.light = light
            k.label?.setTextColor(KeyLights.backlitLegend(k.palette, light, backlightPct))
        }
    }

    /** Finds each key's center as a share of the keyboard, again whenever the keyboard is resized. */
    private fun locate() {
        val r = root ?: return
        if (r.width == 0 || r.height == 0) return
        if (r.width == laidOutW && r.height == laidOutH && keys.none { it.x < 0f }) return
        laidOutW = r.width; laidOutH = r.height
        val rootPos = IntArray(2).also { r.getLocationInWindow(it) }
        val pos = IntArray(2)
        for (k in keys) {
            val v = k.cap.callback as? View ?: continue
            if (v.width == 0) continue
            v.getLocationInWindow(pos)
            k.x = ((pos[0] - rootPos[0] + v.width / 2f) / r.width).coerceIn(0f, 1f)
            k.y = ((pos[1] - rootPos[1] + v.height / 2f) / r.height).coerceIn(0f, 1f)
        }
    }

    private fun clearLights() {
        for (k in keys) {
            k.cap.light = 0
            k.label?.setTextColor(KeyLights.backlitLegend(k.palette, 0, backlightPct))
        }
    }

    private companion object {
        const val FRAME_MS = 33L
        /** Frames to wait for layout before giving up on keys that never get a size. */
        const val PLACE_FRAMES = 60
    }
}
