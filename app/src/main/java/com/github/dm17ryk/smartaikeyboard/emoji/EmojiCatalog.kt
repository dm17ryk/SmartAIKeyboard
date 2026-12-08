package com.github.dm17ryk.smartaikeyboard.emoji

import android.content.Context
import android.graphics.Paint

/** One emoji with its English name and its skin-tone variants (may be empty). */
data class Emoji(val base: String, val name: String, val variants: List<String> = emptyList())

/** A category of the emoji panel ("Smileys & Emotion", "Flags", ...). */
data class EmojiGroup(val name: String, val emoji: List<Emoji>)

/** The emoji list bundled in assets/emoji/emoji.tsv (generated from Unicode's emoji-test.txt). */
object EmojiCatalog {

    const val ASSET = "emoji/emoji.tsv"

    /**
     * Parses the asset. A line that starts with a tab is never an emoji: "\t@Name" starts a group,
     * any other tab line is a comment. Emoji lines are "emoji \t name \t variants separated by spaces".
     */
    fun parse(lines: Sequence<String>): List<EmojiGroup> {
        val groups = ArrayList<EmojiGroup>()
        var name: String? = null
        var items = ArrayList<Emoji>()
        fun flush() { name?.let { if (items.isNotEmpty()) groups += EmojiGroup(it, items) } }
        for (line in lines) {
            if (line.isEmpty()) continue
            if (line[0] == '\t') {
                if (line.startsWith("\t@")) { flush(); name = line.substring(2).trim(); items = ArrayList() }
                continue
            }
            if (name == null) continue
            val parts = line.split('\t')
            val base = parts[0]
            if (base.isEmpty()) continue
            val variants = parts.getOrNull(2)?.split(' ')?.filter { it.isNotEmpty() }.orEmpty()
            items += Emoji(base, parts.getOrNull(1).orEmpty(), variants)
        }
        flush()
        return groups
    }

    /** Keeps only emoji (and variants) that [canShow]; drops groups that end up empty. */
    fun filter(groups: List<EmojiGroup>, canShow: (String) -> Boolean): List<EmojiGroup> =
        groups.mapNotNull { g ->
            val kept = g.emoji.filter { canShow(it.base) }.map { e -> e.copy(variants = e.variants.filter(canShow)) }
            if (kept.isEmpty()) null else EmojiGroup(g.name, kept)
        }

    /** Loads the bundled list, without emoji this phone's font cannot draw (newer than its Android). */
    fun load(context: Context): List<EmojiGroup> {
        val groups = context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).useLines { parse(it) }
        val paint = Paint()
        return filter(groups) { paint.hasGlyph(it) }
    }
}
