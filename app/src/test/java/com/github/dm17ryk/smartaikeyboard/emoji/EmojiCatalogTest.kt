package com.github.dm17ryk.smartaikeyboard.emoji

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EmojiCatalogTest {

    private val sample = listOf(
        "\t// header comment",
        "\t@Smileys & Emotion",
        "😀\tgrinning face\t",
        "\t@People & Body",
        "👋\twaving hand\t👋🏻 👋🏼 👋🏽 👋🏾 👋🏿",
        "\t@Symbols",
        "#️⃣\tkeycap: #\t",
    ).asSequence()

    @Test
    fun `groups, names and skin tones are read`() {
        val groups = EmojiCatalog.parse(sample)
        assertEquals(listOf("Smileys & Emotion", "People & Body", "Symbols"), groups.map { it.name })
        assertEquals(Emoji("😀", "grinning face"), groups[0].emoji.single())
        assertEquals(5, groups[1].emoji.single().variants.size)
        assertEquals("👋🏽", groups[1].emoji.single().variants[2])
    }

    @Test
    fun `an emoji starting with a hash is an emoji, not a comment`() {
        assertEquals("#️⃣", EmojiCatalog.parse(sample).last().emoji.single().base)
    }

    @Test
    fun `emoji the font cannot draw are left out, and so are empty groups`() {
        val shown = EmojiCatalog.filter(EmojiCatalog.parse(sample)) { it != "😀" && it != "👋🏿" }
        assertEquals(listOf("People & Body", "Symbols"), shown.map { it.name })
        assertEquals(4, shown[0].emoji.single().variants.size)
    }

    @Test
    fun `the bundled list has the nine Unicode groups with every skin tone folded`() {
        val groups = File("src/main/assets/emoji/emoji.tsv").useLines { EmojiCatalog.parse(it) }
        assertEquals(9, groups.size)
        val all = groups.flatMap { it.emoji }
        assertTrue("got ${all.size} emoji", all.size > 1800)
        // A toned emoji is only ever a variant in the long-press popup, never its own grid cell.
        val tones = 0x1F3FB..0x1F3FF
        assertTrue(all.none { e -> e.base.codePoints().anyMatch { it in tones } })
        assertEquals(5, all.first { it.name == "victory hand" }.variants.size)
        assertEquals(25, all.first { it.name == "handshake" }.variants.size)
    }
}
