package de.akzepabel.armyknife.tools.lookup

import android.content.Context

/**
 * Each letter's sounds in IPA, from its alphabet's English Wikipedia article (assets/lookup/alphabet_ipa.tsv,
 * built by data/lookup/build_alphabet_ipa.py). Braille has none: its cells stand for letters, not sounds.
 */
object AlphabetIpa {
    @Volatile private var cache: Map<Alphabet, Map<String, String>>? = null

    fun load(context: Context): Map<Alphabet, Map<String, String>> =
        cache ?: parse(context.assets.open("lookup/alphabet_ipa.tsv").bufferedReader().use { it.readText() }).also { cache = it }

    fun parse(text: String): Map<Alphabet, Map<String, String>> = text.lineSequence().drop(1).filter { it.isNotBlank() }
        .mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 3) return@mapNotNull null
            runCatching { Alphabet.valueOf(f[0]) }.getOrNull()?.let { Triple(it, f[1], f[2]) }
        }
        .groupBy({ it.first }, { it.second to it.third })
        .mapValues { it.value.toMap() }

    /** "a, aː" as the chart shows it: "/a/, /aː/"; word joiners by the slashes keep each reading on one line. */
    fun shown(ipa: String): String = ipa.split(", ").joinToString(", ") { "/$JOIN$it$JOIN/" }

    private const val JOIN = "\u2060"

    /** The article the alphabet's IPA comes from (katakana sound as their hiragana twins). */
    fun page(a: Alphabet): String? = when (a) {
        Alphabet.GREEK, Alphabet.ANCIENT_GREEK -> "Greek alphabet"
        Alphabet.RUSSIAN -> "Russian alphabet"
        Alphabet.UKRAINIAN -> "Ukrainian alphabet"
        Alphabet.BELARUSIAN -> "Belarusian alphabet"
        Alphabet.BULGARIAN -> "Bulgarian alphabet"
        Alphabet.SERBIAN -> "Serbian Cyrillic alphabet"
        Alphabet.MACEDONIAN -> "Macedonian alphabet"
        Alphabet.HEBREW -> "Hebrew alphabet"
        Alphabet.ARABIC -> "Arabic alphabet"
        Alphabet.GEORGIAN -> "Georgian scripts"
        Alphabet.ARMENIAN -> "Armenian alphabet"
        Alphabet.HIRAGANA, Alphabet.KATAKANA -> "Hiragana"
        Alphabet.HANGUL -> "Hangul"
        Alphabet.BRAILLE_DE, Alphabet.BRAILLE_EN -> null
    }
}
