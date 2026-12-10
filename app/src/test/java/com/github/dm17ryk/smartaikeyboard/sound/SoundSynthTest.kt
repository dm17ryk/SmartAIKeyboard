package com.github.dm17ryk.smartaikeyboard.sound

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class SoundSynthTest {

    private val synthesized = SoundProfile.entries.filter { it.synthesized }

    private fun render(p: SoundProfile, kind: KeySound, v: Int = 0): FloatArray =
        SoundSynth.render(p, kind, v) ?: throw AssertionError("$p has no $kind sound")

    private fun ms(samples: FloatArray) = samples.size * 1000.0 / SAMPLE_RATE

    @Test
    fun `None and the phone click are not synthesized`() {
        for (kind in KeySound.entries) {
            assertNull(SoundSynth.render(SoundProfile.NONE, kind, 0))
            assertNull(SoundSynth.render(SoundProfile.SYSTEM, kind, 0))
        }
    }

    @Test
    fun `every synthesized sound is short, never clips and is not silent`() {
        for (p in synthesized) for (kind in KeySound.entries) for (v in 0 until SoundRules.VARIANTS) {
            val s = SoundSynth.render(p, kind, v) ?: continue
            val peak = s.maxOf { abs(it) }
            assertFalse("$p $kind $v has NaN", s.any { it.isNaN() })
            assertTrue("$p $kind $v peaks at $peak", peak in 0.1f..0.9f)
            val len = ms(s)
            val longest = if (p == SoundProfile.TYPEWRITER && kind == KeySound.ENTER) 2000.0 else 800.0
            assertTrue("$p $kind $v lasts $len ms", len in 10.0..longest)
        }
    }

    @Test
    fun `the sound starts at once`() {
        // A key sound must be heard within a few milliseconds of the touch.
        for (p in synthesized) {
            val s = render(p, KeySound.LETTER)
            val first = s.indexOfFirst { abs(it) > 0.05f }
            assertTrue("$p starts after ${first * 1000.0 / SAMPLE_RATE} ms", first in 0..SAMPLE_RATE * 3 / 1000)
        }
    }

    @Test
    fun `only mechanical profiles have a release sound`() {
        for (p in synthesized) {
            val up = SoundSynth.render(p, KeySound.RELEASE, 0)
            assertEquals(p.name, p.hasRelease, up != null)
        }
    }

    @Test
    fun `the same take is the same sound and takes differ`() {
        for (p in synthesized) {
            assertArrayEquals(render(p, KeySound.LETTER, 1), render(p, KeySound.LETTER, 1), 0f)
            assertFalse("$p takes 0 and 1 are the same", render(p, KeySound.LETTER, 0).contentEquals(render(p, KeySound.LETTER, 1)))
        }
    }

    /**
     * A sound's brightness: the energy of its slope against its own energy, which grows with frequency
     * (for a sine it is 2 pi f / rate). Loud parts count most, so a quiet tail does not decide it.
     */
    private fun brightness(s: FloatArray): Double {
        var slope = 0.0
        var level = 0.0
        for (i in 1 until s.size) {
            val d = (s[i] - s[i - 1]).toDouble()
            slope += d * d
            level += s[i].toDouble() * s[i]
        }
        return kotlin.math.sqrt(slope / level)
    }

    @Test
    fun `the space bar sounds deeper than a letter`() {
        for (p in synthesized) {
            val letter = (0 until SoundRules.VARIANTS).map { brightness(render(p, KeySound.LETTER, it)) }.average()
            val space = (0 until SoundRules.VARIANTS).map { brightness(render(p, KeySound.SPACE, it)) }.average()
            assertTrue("$p space $space vs letter $letter", space < letter)
        }
    }

    @Test
    fun `typewriter Enter rings the bell and returns the carriage`() {
        val enter = render(SoundProfile.TYPEWRITER, KeySound.ENTER)
        val letter = render(SoundProfile.TYPEWRITER, KeySound.LETTER)
        assertTrue(ms(enter) > 600)
        assertTrue(ms(enter) > 4 * ms(letter))
        // The carriage slams at the end of its run (about half a second in), louder than the run itself.
        fun peak(fromMs: Int, toMs: Int) = enter.copyOfRange(SAMPLE_RATE * fromMs / 1000, SAMPLE_RATE * toMs / 1000).maxOf { abs(it) }
        assertTrue("slam ${peak(480, 640)} vs run ${peak(300, 450)}", peak(480, 640) > peak(300, 450))
    }

    @Test
    fun `wav files carry the samples`() {
        val s = render(SoundProfile.WOOD, KeySound.LETTER)
        assertEquals(Wav.HEADER_BYTES + 2 * s.size, Wav.encode(s).size)
    }
}
