package com.github.dm17ryk.smartaikeyboard.translate

import com.github.dm17ryk.smartaikeyboard.llm.ChatFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawMeTest {

    // ------------------------------------------------------------------ the table

    @Test
    fun `the table has about 150 words or more, each with one emoji`() {
        assertTrue("only ${DrawMe.TABLE.size} words", DrawMe.TABLE.size >= 150)
        for ((word, emoji) in DrawMe.TABLE) assertEquals("$word -> $emoji", emoji, DrawMe.singleEmoji(emoji))
    }

    @Test
    fun `table keys are written the way lookups normalize them`() {
        for (word in DrawMe.TABLE.keys) assertEquals(word, DrawMe.normalize(word), word)
    }

    @Test
    fun `no word is in the table twice`() {
        val twice = DrawMe.WORDS.groupBy { it.first }.filterValues { it.size > 1 }.keys
        assertTrue("$twice", twice.isEmpty())
    }

    @Test
    fun `English, Russian and Hebrew words find their emoji`() {
        assertEquals("🌹", DrawMe.lookup("rose"))
        assertEquals("🌹", DrawMe.lookup("роза"))
        assertEquals("🌹", DrawMe.lookup("ורד"))
        assertEquals("🐱", DrawMe.lookup("cat"))
        assertEquals("🐱", DrawMe.lookup("кот"))
        assertEquals("🐱", DrawMe.lookup("кошка"))
        assertEquals("❤️", DrawMe.lookup("heart"))
        assertEquals("❤️", DrawMe.lookup("сердце"))
        assertEquals("🍦", DrawMe.lookup("ice cream"))
    }

    @Test
    fun `case and yo do not matter`() {
        assertEquals("🌹", DrawMe.lookup("ROSE"))
        assertEquals("🌹", DrawMe.lookup("Роза"))
        assertEquals("🎄", DrawMe.lookup("Ёлка"))
        assertEquals("🦔", DrawMe.lookup("ёжик"))
        assertEquals("🐶", DrawMe.lookup("пёс"))
    }

    @Test
    fun `English plurals`() {
        assertEquals("🌹", DrawMe.lookup("roses"))
        assertEquals("🐶", DrawMe.lookup("puppies"))
        assertEquals("🐺", DrawMe.lookup("wolves"))
        assertEquals("🐱", DrawMe.lookup("cat's"))
    }

    @Test
    fun `Russian endings`() {
        assertEquals("🌹", DrawMe.lookup("розу"))
        assertEquals("🌹", DrawMe.lookup("розы"))
        assertEquals("🌹", DrawMe.lookup("роз"))
        assertEquals("🐱", DrawMe.lookup("кошку"))
        assertEquals("🐱", DrawMe.lookup("кошки"))
        assertEquals("🐱", DrawMe.lookup("кота"))
        assertEquals("🐱", DrawMe.lookup("котом"))
        assertEquals("🐱", DrawMe.lookup("котиков"))
        assertEquals("⭐", DrawMe.lookup("звёзды"))
        assertEquals("🌙", DrawMe.lookup("луну"))
        assertEquals("❤️", DrawMe.lookup("сердца"))
        assertEquals("🐭", DrawMe.lookup("мышку"))
        assertEquals("🐶", DrawMe.lookup("собак"))
        assertEquals("🍎", DrawMe.lookup("яблоки"))
    }

    @Test
    fun `Hebrew the and and`() {
        assertEquals("🐱", DrawMe.lookup("החתול"))
        assertEquals("🐶", DrawMe.lookup("והכלב"))
    }

    @Test
    fun `unknown words find nothing`() {
        assertNull(DrawMe.lookup("xylograph"))
        assertNull(DrawMe.lookup("абракадабра"))
        assertNull(DrawMe.lookup(""))
        assertNull(DrawMe.lookup("his")) // not "hi"
    }

    // ------------------------------------------------------------------ requests

    @Test
    fun `the last word is the request`() {
        val r = DrawMe.parse("look at this rose")!!
        assertEquals("🌹", r.emoji)
        assertEquals(DrawMe.Found.TABLE, r.found)
        assertEquals("look at this ".length, r.start)
    }

    @Test
    fun `a name of two words starts at its first word`() {
        val r = DrawMe.parse("I want ice cream")!!
        assertEquals("🍦", r.emoji)
        assertEquals("I want ".length, r.start)
    }

    @Test
    fun `draw me prefixes start the request`() {
        val text = "hi! draw me a rose"
        val r = DrawMe.parse(text)!!
        assertEquals("🌹", r.emoji)
        assertEquals(text.indexOf("draw"), r.start)
        assertEquals("rose", r.query)

        val ru = "Нарисуй мне кошку, пожалуйста"
        val rr = DrawMe.parse(ru)!!
        assertEquals("🐱", rr.emoji)
        assertEquals(0, rr.start)

        val he = DrawMe.parse("צייר לי חתול")!!
        assertEquals("🐱", he.emoji)
        assertEquals(0, he.start)
    }

    @Test
    fun `please and can you before the verb belong to the request`() {
        val text = "ok so can you draw me a cat?"
        val r = DrawMe.parse(text)!!
        assertEquals("🐱", r.emoji)
        assertEquals(text.indexOf("can"), r.start)
    }

    @Test
    fun `a lead in the sentence before is not part of the request`() {
        for ((text, request) in listOf(
            "Thank you. Draw me a rose" to "Draw me a rose",
            "Thank you! draw me a rose" to "draw me a rose",
            "thank you . draw me a rose" to "draw me a rose",
            "Ну ты… нарисуй кота" to "нарисуй кота",
        )) {
            val r = DrawMe.parse(text)!!
            assertEquals(text, request, text.substring(r.start))
        }
        // A comma does not end the sentence: "Please," still belongs to the request.
        val polite = "Please, draw me a rose"
        assertEquals(0, DrawMe.parse(polite)!!.start)
    }

    @Test
    fun `a verb in the sentence before is not this request's verb`() {
        val text = "I like to draw. rose"
        val r = DrawMe.parse(text)!!
        assertEquals("🌹", r.emoji)
        assertEquals("rose", text.substring(r.start))
        // A last sentence of fillers only does not reach back for a word to draw.
        val filler = "I bought a rose. Please"
        DrawMe.parse(filler)?.let { assertTrue(filler, it.start >= filler.indexOf("Please")) }
        // A colon does not end the sentence: "draw me: a rose" is still asked with the verb.
        val colon = "draw me: a rose"
        assertEquals(0, DrawMe.parse(colon)!!.start)
    }

    @Test
    fun `the thing named last after the verb wins`() {
        val r = DrawMe.parse("draw me a big red rose")!!
        assertEquals("🌹", r.emoji)
        assertEquals("big red rose", r.query)
        assertEquals(0, r.start)
    }

    @Test
    fun `trailing please and punctuation are not the word`() {
        assertEquals("🌹", DrawMe.parse("rose please")?.emoji)
        assertEquals("🌹", DrawMe.parse("rose!!! ")?.emoji)
        assertEquals("🐱", DrawMe.parse("«кот»")?.emoji)
    }

    @Test
    fun `an emoji typed is drawn as it is`() {
        val r = DrawMe.parse("🦜")!!
        assertEquals("🦜", r.emoji)
        assertEquals(DrawMe.Found.TYPED, r.found)
        assertEquals(0, r.start)
        assertEquals("🦜", DrawMe.parse("draw me 🦜")?.emoji)
        assertEquals("👍🏽", DrawMe.parse("this 👍🏽")?.emoji)
    }

    @Test
    fun `an unknown word is a request without an emoji`() {
        val r = DrawMe.parse("draw me a xylograph")!!
        assertNull(r.emoji)
        assertEquals(DrawMe.Found.NONE, r.found)
        assertEquals("xylograph", r.query)
    }

    @Test
    fun `the emoji hints are tried when the table has nothing`() {
        val hints = mapOf("parrot" to "🦜", "nonsense" to "not an emoji")
        val r = DrawMe.parse("a parrot") { hints[it] }!!
        assertEquals("🦜", r.emoji)
        assertEquals(DrawMe.Found.HINTS, r.found)
        assertEquals(2, r.start)
        // A hint that is not one emoji is not used.
        assertEquals(DrawMe.Found.NONE, DrawMe.parse("nonsense") { hints[it] }!!.found)
        // The table comes first.
        assertEquals(DrawMe.Found.TABLE, DrawMe.parse("rose") { "🦜" }!!.found)
    }

    @Test
    fun `no words is no request, and a verb alone asks for nothing`() {
        assertNull(DrawMe.parse(""))
        assertNull(DrawMe.parse("  ...  "))
        val r = DrawMe.parse("draw me a")!!
        assertEquals("", r.query)
        assertNull(r.emoji)
    }

    @Test
    fun `the query is cut short`() {
        val r = DrawMe.parse("draw " + "word ".repeat(30))!!
        assertTrue(r.query.length <= DrawMe.MAX_QUERY)
    }

    @Test
    fun `suggestions follow the request's alphabet`() {
        assertTrue("роза" in DrawMe.suggestions("абв"))
        assertTrue("ורד" in DrawMe.suggestions("אבג"))
        assertTrue("rose" in DrawMe.suggestions("xyz"))
        for (word in DrawMe.suggestions("абв") + DrawMe.suggestions("אבג") + DrawMe.suggestions("x")) {
            assertNotNull(word, DrawMe.lookup(word))
        }
    }

    // ------------------------------------------------------------------ one emoji

    @Test
    fun `one emoji, including sequences, is one emoji`() {
        for (e in listOf("🌹", "❤️", "☀️", "⭐", "👍🏽", "🇺🇦", "🇮🇱", "👨‍👩‍👧", "🧑🏽‍🚀", "🏳️‍🌈", "🏴󠁧󠁢󠁳󠁣󠁴󠁿", "1️⃣", "#️⃣", "🐿️")) {
            assertEquals(e, e, DrawMe.singleEmoji(e))
        }
        assertEquals("🌹", DrawMe.singleEmoji("  🌹\n"))
    }

    @Test
    fun `emoji whose base is outside the emoji blocks are one emoji too`() {
        for (e in listOf("©️", "®️", "‼️", "⁉️", "™️", "ℹ️", "Ⓜ️", "〰️", "〽️", "㊗️", "㊙️")) {
            assertEquals(e, e, DrawMe.singleEmoji(e))
        }
        assertNull(DrawMe.singleEmoji("™️ rose"))
    }

    @Test
    fun `text, two emoji or broken sequences are not one emoji`() {
        for (s in listOf("", " ", "rose", "a", "1", "#", "🌹🌹", "🌹 rose", "rose 🌹", "🇺", "🇺🇦🇮🇱", "🌹‍", "‍🌹", "🏽", "👍🏽🏽")) {
            assertNull(s, DrawMe.singleEmoji(s))
        }
    }

    @Test
    fun `the model's answer is used only when it is one emoji`() {
        assertEquals("🌹", DrawMe.modelAnswer("🌹"))
        assertEquals("🌹", DrawMe.modelAnswer(" \"🌹\". \n"))
        assertEquals("🇺🇦", DrawMe.modelAnswer("🇺🇦"))
        assertNull(DrawMe.modelAnswer("rose"))
        assertNull(DrawMe.modelAnswer("🌹 is a rose"))
        assertNull(DrawMe.modelAnswer("🌹🌷"))
        assertNull(DrawMe.modelAnswer(""))
    }

    @Test
    fun `the model's prompt holds the query on one short line`() {
        val prompt = DrawMe.modelPrompt(ChatFormat.GEMMA4, "a\nsea   horse")
        assertTrue(prompt, prompt.contains("Thing: a sea horse\n"))
        val long = DrawMe.modelPrompt(ChatFormat.GEMMA4, "x".repeat(200))
        assertFalse(long.contains("x".repeat(DrawMe.MAX_QUERY + 1)))
    }

    // ------------------------------------------------------------------ the emoji as a picture

    /** A [w]×[h] transparent picture with an opaque square of [value] at ([x0], [y0]), [side] wide. */
    private fun square(w: Int, h: Int, x0: Int, y0: Int, side: Int, value: (Int, Int) -> Float): Luma {
        val values = FloatArray(w * h) { 1f }
        val alpha = FloatArray(w * h)
        for (y in y0 until y0 + side) for (x in x0 until x0 + side) {
            values[y * w + x] = value(x, y)
            alpha[y * w + x] = 1f
        }
        return Luma(w, h, values, alpha)
    }

    @Test
    fun `an emoji is cropped to what was drawn`() {
        val pic = DrawMe.emojiPicture(square(40, 30, 10, 5, 8) { _, _ -> 0.5f })!!
        assertEquals(8, pic.width)
        assertEquals(8, pic.height)
        assertTrue(pic.fixedLevels)
    }

    @Test
    fun `nothing drawn is no picture`() {
        assertNull(DrawMe.emojiPicture(Luma(4, 4, FloatArray(16) { 1f }, FloatArray(16))))
    }

    @Test
    fun `a light emoji still shows as a shape, its darker part darker`() {
        // A pale yellow sun: light all over, a little darker at its left half.
        val sun = DrawMe.emojiPicture(square(32, 32, 0, 0, 32) { x, _ -> if (x < 16) 0.80f else 0.90f })!!
        val art = PictureArt.render(sun, PictureArt.Options(PictureArt.Mode.CLASSIC, width = 16))
        val rows = art.split('\n')
        assertTrue(art, rows.isNotEmpty() && rows.all { it.length == 16 && ' ' !in it })
        // The levels are the emoji's own, not stretched to black and white: the dark half is "%", the light "-".
        assertTrue(art, rows.all { PictureArt.RAMP.indexOf(it.first()) > PictureArt.RAMP.indexOf(it.last()) })
        assertEquals("%%%%%%%%--------", rows.first())
    }

    @Test
    fun `a one-color emoji is all dark`() {
        val heart = DrawMe.emojiPicture(square(16, 16, 4, 4, 8) { _, _ -> 0.4f })!!
        val art = PictureArt.render(heart, PictureArt.Options(PictureArt.Mode.CLASSIC, width = 8))
        assertTrue(art, art.isNotEmpty() && art.all { it == '%' || it == '\n' })
    }

    @Test
    fun `the transparent parts stay blank, and every part of the emoji shows inverted too`() {
        // Two squares, a dark one at the top left and a light one at the bottom right.
        val two = Luma(16, 16, FloatArray(256) { i -> if (i % 16 < 8) 0f else 1f }, FloatArray(256) { i -> if ((i % 16 < 8) == (i / 16 < 8)) 1f else 0f })
        val pic = DrawMe.emojiPicture(two)!!
        for (invert in listOf(false, true)) {
            val rows = PictureArt.render(pic, PictureArt.Options(PictureArt.Mode.CLASSIC, width = 4, invert = invert)).split('\n')
            assertEquals("$rows", 2, rows.size)
            assertEquals("$rows", 2, rows[0].length) // the top right is transparent: trimmed
            assertTrue("$rows", rows[0].none { it == ' ' })
            assertTrue("$rows", rows[1].startsWith("  ") && rows[1].length == 4 && rows[1].substring(2).none { it == ' ' })
        }
    }
}
