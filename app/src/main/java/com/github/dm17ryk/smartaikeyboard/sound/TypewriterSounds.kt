package com.github.dm17ryk.smartaikeyboard.sound

import com.github.dm17ryk.smartaikeyboard.sound.SoundSynth.jitter

/**
 * Typewriter sounds (#20). A letter is the key lever going down, the type bar striking the paper on
 * the platen and the carriage stepping one place; the space bar only steps the carriage, more heavily.
 * Enter rings the end-of-line bell and throws the carriage back: a ratchet run and a slam.
 */
internal object TypewriterSounds {

    /** The type bar hitting the platen: a sharp crack, the bar ringing, and the rubber platen's thud. */
    private val STRIKE = Hit(14.0, 1.0, 0.75, 1.5, 3200.0, 0.6,
        listOf(Mode(1850.0, 0.45, 45.0), Mode(2950.0, 0.35, 35.0), Mode(4350.0, 0.25, 25.0), Mode(310.0, 0.5, 30.0)))

    private val LEVER = Hit(0.0, 0.25, 0.8, 2.0, 2500.0, 0.8, listOf(Mode(900.0, 0.3, 10.0)))

    /** The escapement letting the carriage move one place. */
    private val ESCAPE = Hit(30.0, 0.35, 0.7, 1.5, 4500.0, 1.5, listOf(Mode(3600.0, 0.3, 12.0)))

    fun layers(kind: KeySound, d: Dsp): List<Layer> = when (kind) {
        KeySound.LETTER -> letter(d)
        KeySound.SPACE -> listOf(
            Hit(0.0, 0.35, 0.8, 2.5, 1800.0, 0.8, listOf(Mode(600.0, 0.4, 18.0))),
            Hit(16.0, 0.9, 0.6, 3.0, 1200.0, 0.8, listOf(Mode(240.0, 0.6, 40.0), Mode(520.0, 0.4, 25.0), Mode(1700.0, 0.25, 30.0))),
            Hit(28.0, 0.4, 0.7, 1.5, 4200.0, 1.5, listOf(Mode(3300.0, 0.3, 14.0))),
        ).map { d.hit(d.jitter(it)) }
        // The backspace key pulls the carriage back one place.
        KeySound.DELETE -> listOf(
            Hit(0.0, 0.3, 0.8, 2.0, 2000.0, 0.8, listOf(Mode(700.0, 0.35, 15.0))),
            Hit(18.0, 0.6, 0.6, 2.0, 3000.0, 0.9, listOf(Mode(2600.0, 0.35, 20.0), Mode(1400.0, 0.3, 25.0))),
            Hit(26.0, 0.3, 0.9, 1.0, 4800.0, 1.2),
        ).map { d.hit(d.jitter(it)) }
        // The shift key lifts the whole type basket and lets it drop.
        KeySound.FUNCTION -> listOf(
            Hit(0.0, 0.4, 0.7, 3.0, 1500.0, 0.8, listOf(Mode(380.0, 0.5, 30.0), Mode(900.0, 0.3, 20.0))),
            Hit(20.0, 0.5, 0.6, 2.0, 1800.0, 0.8, listOf(Mode(300.0, 0.5, 35.0))),
        ).map { d.hit(d.jitter(it)) }
        KeySound.ENTER -> carriageReturn(d)
        KeySound.SNAP -> listOf(d.hit(d.jitter(Hit(0.0, 0.7, 0.7, 1.0, 4000.0, 1.0, listOf(Mode(2800.0, 0.3, 10.0))))))
        KeySound.RELEASE -> emptyList()
    }

    private fun letter(d: Dsp): List<Layer> {
        val pitch = d.vary(1.0, 0.04) // every type bar rings a little differently
        val layers = mutableListOf(d.hit(d.jitter(LEVER)), d.hit(d.jitter(STRIKE), pitch), d.hit(d.jitter(ESCAPE)))
        // Loose parts settling after the strike.
        layers += d.hit(Hit(d.between(42.0, 52.0), 0.15, 0.9, 1.0, 5000.0, 1.2))
        return layers
    }

    /** The bell, the lever pushed, the carriage running back over its ratchet, and the slam at the end. */
    private fun carriageReturn(d: Dsp): List<Layer> {
        val layers = mutableListOf(
            d.hit(d.jitter(Hit(0.0, 0.4, 0.7, 3.0, 1500.0, 0.8, listOf(Mode(450.0, 0.4, 25.0))))),
            d.bell(d.between(15.0, 25.0), 0.7, BELL_HZ),
        )
        val runStart = d.between(130.0, 150.0)
        val runEnd = runStart + d.between(360.0, 400.0)
        layers += d.ratchet(runStart, runEnd, 0.25)
        layers += d.hit(d.jitter(Hit(runEnd + 10, 1.0, 0.6, 4.0, 1400.0, 0.8,
            listOf(Mode(180.0, 0.7, 60.0), Mode(420.0, 0.5, 40.0), Mode(1900.0, 0.3, 35.0), Mode(2800.0, 0.2, 30.0)))))
        return layers
    }

    private const val BELL_HZ = 2350.0
}
