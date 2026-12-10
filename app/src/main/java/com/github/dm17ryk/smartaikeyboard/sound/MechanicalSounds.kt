package com.github.dm17ryk.smartaikeyboard.sound

import com.github.dm17ryk.smartaikeyboard.sound.SoundSynth.jitter

/**
 * Mechanical keyboard sounds (#20). A press is what the switch does on the way down (a click, a bump)
 * and the clack of the keycap bottoming out, which sets the keycap and the case ringing; a release is
 * the stem hitting the top. Long keys (space, Enter, Delete) also rattle their stabilizer wire.
 */
internal object MechanicalSounds {

    /** One switch: its hits going down, when it bottoms out ([bottomMs]), and its hits coming up. */
    private class Switch(val down: List<Hit>, val bottomMs: Double, val up: List<Hit>)

    /** A blue-style switch: a click jacket snapping, then the bottom; it clicks again coming up. */
    private val CLICKY = Switch(
        down = listOf(
            Hit(0.0, 1.0, 0.7, 1.2, 4200.0, 1.2, listOf(Mode(3900.0, 0.5, 6.0), Mode(5600.0, 0.3, 4.0), Mode(7300.0, 0.2, 3.0))),
            Hit(7.0, 0.8, 0.5, 4.0, 1800.0, 0.9, listOf(Mode(620.0, 0.6, 28.0), Mode(1150.0, 0.45, 18.0), Mode(2300.0, 0.3, 10.0))),
        ),
        bottomMs = 7.0,
        up = listOf(
            Hit(0.0, 0.6, 0.7, 1.0, 4600.0, 1.3, listOf(Mode(3500.0, 0.4, 5.0))),
            Hit(5.0, 0.45, 0.6, 2.0, 2400.0, 0.9, listOf(Mode(800.0, 0.4, 14.0), Mode(1500.0, 0.3, 8.0))),
        ),
    )

    /** A tactile switch: the soft scratch of the bump, then the bottom. */
    private val TACTILE = Switch(
        down = listOf(
            Hit(0.0, 0.3, 0.95, 3.0, 2600.0, 0.7),
            Hit(9.0, 1.0, 0.5, 4.0, 1600.0, 0.8, listOf(Mode(560.0, 0.6, 30.0), Mode(1050.0, 0.45, 18.0), Mode(2100.0, 0.25, 9.0))),
        ),
        bottomMs = 9.0,
        up = listOf(Hit(0.0, 0.6, 0.6, 2.5, 2000.0, 0.9, listOf(Mode(700.0, 0.45, 16.0), Mode(1400.0, 0.3, 9.0)))),
    )

    /** A linear switch: only the bottom, with the faint ping of its spring. */
    private val LINEAR = Switch(
        down = listOf(
            Hit(0.0, 1.0, 0.55, 3.5, 2000.0, 0.8,
                listOf(Mode(650.0, 0.55, 26.0), Mode(1250.0, 0.4, 16.0), Mode(2600.0, 0.25, 8.0), Mode(5200.0, 0.05, 70.0))),
        ),
        bottomMs = 0.0,
        up = listOf(Hit(0.0, 0.6, 0.6, 2.0, 2300.0, 0.9, listOf(Mode(750.0, 0.45, 15.0), Mode(1500.0, 0.3, 8.0)))),
    )

    /** A dampened board with thick keycaps: low, round and short on highs. */
    private val THOCK = Switch(
        down = listOf(
            Hit(0.0, 1.0, 0.4, 5.0, 900.0, 0.7,
                listOf(Mode(210.0, 0.7, 45.0), Mode(430.0, 0.6, 32.0), Mode(780.0, 0.4, 18.0), Mode(1500.0, 0.15, 8.0))),
        ),
        bottomMs = 0.0,
        up = listOf(Hit(0.0, 0.55, 0.5, 3.0, 1100.0, 0.8, listOf(Mode(320.0, 0.5, 22.0), Mode(650.0, 0.35, 12.0)))),
    )

    /** The wire of a long key's stabilizer ticking against its housing. */
    private fun stabilizer(atMs: Double) =
        Hit(atMs, 0.22, 0.75, 1.2, 3200.0, 2.0, listOf(Mode(2400.0, 0.3, 12.0), Mode(3300.0, 0.2, 8.0)))

    /** A keycap pushed onto its stem: a bright plastic snap and the knock of it seating. */
    private val SNAP = listOf(
        Hit(0.0, 0.8, 0.7, 1.0, 3800.0, 1.0, listOf(Mode(2400.0, 0.35, 9.0), Mode(3600.0, 0.25, 6.0))),
        Hit(3.0, 0.4, 0.6, 1.5, 1500.0, 0.9, listOf(Mode(900.0, 0.3, 10.0))),
    )

    private fun switchOf(profile: SoundProfile): Switch = when (profile) {
        SoundProfile.CLICKY -> CLICKY
        SoundProfile.TACTILE -> TACTILE
        SoundProfile.THOCK -> THOCK
        else -> LINEAR
    }

    fun layers(profile: SoundProfile, kind: KeySound, d: Dsp): List<Layer> {
        val sw = switchOf(profile)
        val size = SoundSynth.size(kind)
        val pitch = d.vary(size.pitch, 0.015)
        return when (kind) {
            KeySound.RELEASE -> sw.up.map { d.hit(d.jitter(it), pitch, size.decay) }
            KeySound.SNAP -> SNAP.map { d.hit(d.jitter(it), d.vary(1.0, 0.03)) }
            else -> {
                val layers = sw.down.map { d.hit(d.jitter(it), pitch, size.decay) }.toMutableList()
                if (kind == KeySound.SPACE || kind == KeySound.ENTER || kind == KeySound.DELETE) {
                    // A long keycap lands one end a moment after the other, and its wire rattles.
                    val bottom = sw.down.last()
                    layers += d.hit(d.jitter(bottom.copy(atMs = bottom.atMs + d.between(1.5, 3.0), gain = bottom.gain * 0.55)), pitch, size.decay)
                    layers += d.hit(d.jitter(stabilizer(sw.bottomMs + d.between(2.0, 4.0))))
                }
                layers
            }
        }
    }
}
