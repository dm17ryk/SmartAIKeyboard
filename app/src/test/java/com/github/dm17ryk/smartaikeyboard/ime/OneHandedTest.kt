package com.github.dm17ryk.smartaikeyboard.ime

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OneHandedTest {

    @Test
    fun `nothing or something unknown saved is off`() {
        assertEquals(OneHandedMode.OFF, OneHanded.parse(null))
        assertEquals(OneHandedMode.OFF, OneHanded.parse(""))
        assertEquals(OneHandedMode.OFF, OneHanded.parse("MIDDLE"))
    }

    @Test
    fun `format and parse round-trip`() {
        for (mode in OneHandedMode.entries) assertEquals(mode, OneHanded.parse(OneHanded.format(mode)))
    }

    @Test
    fun `the saved side is left or right, never off`() {
        assertEquals(OneHandedMode.LEFT, OneHanded.parseSide("LEFT"))
        assertEquals(OneHanded.DEFAULT_SIDE, OneHanded.parseSide("OFF"))
        assertEquals(OneHanded.DEFAULT_SIDE, OneHanded.parseSide(null))
    }

    @Test
    fun `the tool turns on to the last side and turns off`() {
        assertEquals(OneHandedMode.LEFT, OneHanded.toggle(OneHandedMode.OFF, OneHandedMode.LEFT))
        assertEquals(OneHandedMode.RIGHT, OneHanded.toggle(OneHandedMode.OFF, OneHandedMode.RIGHT))
        assertEquals(OneHanded.DEFAULT_SIDE, OneHanded.toggle(OneHandedMode.OFF, OneHandedMode.OFF))
        assertEquals(OneHandedMode.OFF, OneHanded.toggle(OneHandedMode.LEFT, OneHandedMode.LEFT))
        assertEquals(OneHandedMode.OFF, OneHanded.toggle(OneHandedMode.RIGHT, OneHandedMode.LEFT))
    }

    @Test
    fun `swap moves to the other side and leaves off alone`() {
        assertEquals(OneHandedMode.RIGHT, OneHanded.swap(OneHandedMode.LEFT))
        assertEquals(OneHandedMode.LEFT, OneHanded.swap(OneHandedMode.RIGHT))
        assertEquals(OneHandedMode.OFF, OneHanded.swap(OneHandedMode.OFF))
    }

    @Test
    fun `off keeps the full width and no strip`() {
        val split = OneHanded.split(OneHandedMode.OFF, 1080, 3f)
        assertEquals(1080, split.keysPx)
        assertEquals(0, split.stripPx)
        assertEquals("off rates letters against the whole screen, as before", 0, split.keysWidthPx)
        assertEquals(1f, split.bottomKeyScale, 0f)
    }

    @Test
    fun `an upright phone keeps 80 percent for the keys`() {
        // 360 dp at 3 px per dp.
        val right = OneHanded.split(OneHandedMode.RIGHT, 1080, 3f)
        assertEquals(864, right.keysPx)
        assertEquals(216, right.stripPx)
        assertEquals("letters are rated against the keys' own share", right.keysPx, right.keysWidthPx)
        assertEquals(0.8f, right.bottomKeyScale, 0.001f)
        assertTrue("keys on the right put the strip first", right.stripFirst)

        val left = OneHanded.split(OneHandedMode.LEFT, 1080, 3f)
        assertEquals(right.keysPx, left.keysPx)
        assertFalse(left.stripFirst)
    }

    @Test
    fun `keys and strip always fill the width exactly`() {
        for (width in listOf(721, 1080, 1439, 2400)) {
            val split = OneHanded.split(OneHandedMode.LEFT, width, 2.75f)
            assertEquals(width, split.keysPx + split.stripPx)
        }
    }

    @Test
    fun `a narrow screen keeps a strip wide enough to hit`() {
        // 200 dp: 20% would be 40 dp.
        val split = OneHanded.split(OneHandedMode.LEFT, 200, 1f)
        assertEquals(OneHanded.MIN_STRIP_DP, split.stripPx)
        assertEquals(152, split.keysPx)
    }

    @Test
    fun `a wide screen caps the keys so one thumb still reaches across`() {
        // Landscape, 800 dp at 3 px per dp.
        val split = OneHanded.split(OneHandedMode.RIGHT, 2400, 3f)
        assertEquals(OneHanded.MAX_KEYS_DP * 3, split.keysPx)
        assertEquals(1f, split.bottomKeyScale, 0f)
    }

    @Test
    fun `a tablet in landscape keeps the key cap, the strip takes the rest`() {
        // 1280 dp at 2 px per dp: twice the cap would be 840 dp, so the strip is wider than the keys.
        val split = OneHanded.split(OneHandedMode.RIGHT, 2560, 2f)
        assertEquals(OneHanded.MAX_KEYS_DP * 2, split.keysPx)
        assertEquals(2560 - OneHanded.MAX_KEYS_DP * 2, split.stripPx)
        assertTrue("the strip is the bigger part here", split.stripPx > split.keysPx)
        assertEquals(1f, split.bottomKeyScale, 0f)

        // The same tablet less some row padding (2536 px): still capped.
        val padded = OneHanded.split(OneHandedMode.LEFT, 2536, 2f)
        assertEquals(OneHanded.MAX_KEYS_DP * 2, padded.keysPx)
        assertEquals(2536, padded.keysPx + padded.stripPx)
    }

    @Test
    fun `a row just wider than twice the cap keeps the key cap`() {
        // 841 dp at 1 px per dp: half would leave 421 dp of keys.
        val split = OneHanded.split(OneHandedMode.LEFT, 841, 1f)
        assertEquals(OneHanded.MAX_KEYS_DP, split.keysPx)
        assertEquals(421, split.stripPx)

        // A large phone in landscape, 915 dp at 3 px per dp.
        val phone = OneHanded.split(OneHandedMode.RIGHT, 2745, 3f)
        assertTrue(phone.keysPx <= OneHanded.MAX_KEYS_DP * 3)
        assertEquals(OneHanded.MAX_KEYS_DP * 3, phone.keysPx)
    }

    @Test
    fun `on a row narrower than twice the minimum strip, the strip takes half`() {
        // 60 dp: the 48 dp minimum would leave 12 dp of keys.
        val split = OneHanded.split(OneHandedMode.RIGHT, 60, 1f)
        assertEquals(30, split.stripPx)
        assertEquals(30, split.keysPx)
    }

    @Test
    fun `a row too narrow to split is laid out as off, consistently`() {
        val split = OneHanded.split(OneHandedMode.LEFT, 1, 1f)
        assertEquals(1, split.keysPx)
        assertEquals(0, split.stripPx)
        assertEquals(0, split.keysWidthPx)
        assertEquals(1f, split.bottomKeyScale, 0f)
        assertEquals(OneHanded.split(OneHandedMode.OFF, 1, 1f), split)
    }

    @Test
    fun `the narrowest row that splits keeps a strip`() {
        val split = OneHanded.split(OneHandedMode.RIGHT, OneHanded.MIN_SPLIT_PX, 1f)
        assertEquals(1, split.stripPx)
        assertEquals(1, split.keysPx)
        assertEquals(split.keysPx, split.keysWidthPx)
    }

    @Test
    fun `no width gives no strip`() {
        val split = OneHanded.split(OneHandedMode.LEFT, 0, 3f)
        assertEquals(0, split.keysPx)
        assertEquals(0, split.stripPx)
    }
}
