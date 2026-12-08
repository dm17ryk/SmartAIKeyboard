package com.github.dm17ryk.smartaikeyboard.layout

/**
 * Accented and related letters offered on a long press of a letter key, after the symbol shown in
 * its corner. Covers the Latin letters of the common European languages; other alphabets list
 * their few variants in the layout itself (е -> ё, ь -> ъ).
 */
object Accents {
    private val TABLE: Map<String, List<String>> = mapOf(
        "a" to "à á â ä æ ã å ā ą",
        "c" to "ç ć č ĉ",
        "d" to "ď đ ð",
        "e" to "è é ê ë ē ė ę ě",
        "g" to "ğ ǧ ĝ ġ ǵ",
        "h" to "ĥ ħ",
        "i" to "ì í î ï ī į ı",
        "j" to "ĵ ȷ",
        "k" to "ķ",
        "l" to "ł ľ ļ ĺ",
        "n" to "ñ ń ň ņ",
        "o" to "ò ó ô ö õ ø ō œ ő",
        "r" to "ř ŕ",
        "s" to "ß ś š ş ș",
        "t" to "ť ţ ț þ",
        "u" to "ù ú û ü ū ů ű ų",
        "w" to "ŵ",
        "y" to "ý ÿ ŷ",
        "z" to "ž ź ż",
    ).mapValues { (_, v) -> v.split(' ') }

    /** The variants of [letter] (lowercase), or none. */
    fun of(letter: String): List<String> = TABLE[letter.lowercase()].orEmpty()
}
