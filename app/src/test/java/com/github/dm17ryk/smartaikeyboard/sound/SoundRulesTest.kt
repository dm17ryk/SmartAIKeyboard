package com.github.dm17ryk.smartaikeyboard.sound

import android.media.AudioAttributes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SoundRulesTest {

    @Test
    fun `keys sound on the system stream only while silent mode may mute them`() {
        // Assistance sonification plays on the system stream, which silent and vibrate mode mute;
        // a game sound plays on the media stream, which the ringer mode leaves alone (review of #167).
        assertEquals(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION, KeySoundPlayer.usageFor(muteWhenSilent = true))
        assertEquals(AudioAttributes.USAGE_GAME, KeySoundPlayer.usageFor(muteWhenSilent = false))
    }

    @Test
    fun `None makes no sound for any key`() {
        for (kind in KeySound.entries) {
            assertNull(SoundRules.soundFor(SoundProfile.NONE, kind, down = true))
            assertNull(SoundRules.soundFor(SoundProfile.NONE, kind, down = false))
        }
    }

    @Test
    fun `a pressed key sounds as its own kind`() {
        for (p in SoundProfile.entries - SoundProfile.NONE) {
            for (kind in KeySound.entries) assertEquals("$p $kind", kind, SoundRules.soundFor(p, kind, down = true))
        }
    }

    @Test
    fun `only mechanical switches sound when a key comes up`() {
        val mechanical = setOf(SoundProfile.CLICKY, SoundProfile.TACTILE, SoundProfile.LINEAR, SoundProfile.THOCK)
        for (p in SoundProfile.entries) {
            val up = SoundRules.soundFor(p, KeySound.LETTER, down = false)
            if (p in mechanical) assertEquals(p.name, KeySound.RELEASE, up) else assertNull(p.name, up)
        }
    }

    @Test
    fun `silent phone mutes the keys only while mute in silent is on`() {
        assertFalse(SoundRules.mayPlay(SoundProfile.CLICKY, 50, muteWhenSilent = true, phoneSilent = true))
        assertTrue(SoundRules.mayPlay(SoundProfile.CLICKY, 50, muteWhenSilent = false, phoneSilent = true))
        assertTrue(SoundRules.mayPlay(SoundProfile.CLICKY, 50, muteWhenSilent = true, phoneSilent = false))
    }

    @Test
    fun `no sound at volume 0 or with None`() {
        assertFalse(SoundRules.mayPlay(SoundProfile.TYPEWRITER, 0, muteWhenSilent = false, phoneSilent = false))
        assertFalse(SoundRules.mayPlay(SoundProfile.NONE, 100, muteWhenSilent = false, phoneSilent = false))
    }

    @Test
    fun `volume grows with the slider from 0 to 1`() {
        assertEquals(0f, SoundRules.volume(0), 0f)
        assertEquals(1f, SoundRules.volume(100), 0f)
        assertEquals(1f, SoundRules.volume(150), 0f)
        assertEquals(0f, SoundRules.volume(-5), 0f)
        val steps = (0..100).map { SoundRules.volume(it) }
        assertTrue(steps.zipWithNext().all { (a, b) -> b > a })
    }

    @Test
    fun `pitch and loudness stay within their bounds`() {
        val random = Random(7)
        repeat(10_000) {
            val rate = SoundRules.rate(random)
            assertTrue("rate $rate", rate in (1 - SoundRules.PITCH_SPREAD)..(1 + SoundRules.PITCH_SPREAD))
            val gain = SoundRules.gain(random)
            assertTrue("gain $gain", gain in SoundRules.GAIN_MIN..1f)
        }
    }

    @Test
    fun `the same take never plays twice in a row and every take is used`() {
        val random = Random(3)
        var last = -1
        val seen = mutableSetOf<Int>()
        repeat(1000) {
            val v = SoundRules.variant(random, SoundRules.VARIANTS, last)
            assertTrue(v in 0 until SoundRules.VARIANTS)
            assertNotEquals(last, v)
            seen += v
            last = v
        }
        assertEquals(SoundRules.VARIANTS, seen.size)
        assertEquals(0, SoundRules.variant(random, 1, 0))
    }

    @Test
    fun `unknown profile names fall back to None`() {
        assertEquals(SoundProfile.NONE, SoundProfile.byName("LOUD"))
        assertEquals(SoundProfile.NONE, SoundProfile.byName(null))
        assertEquals(SoundProfile.THOCK, SoundProfile.byName("THOCK"))
    }
}
