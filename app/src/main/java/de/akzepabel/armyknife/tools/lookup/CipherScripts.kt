package de.akzepabel.armyknife.tools.lookup

import java.text.Normalizer

/** A sign of a script, the Latin letters it reads as, and what its key shows. */
class ScriptSign(val sign: String, val reads: String, val label: String = reads)

/**
 * An old script written letter by letter. Writing spells each word with the longest Latin letters
 * that have a sign ([writes] adds digraphs and letters the script lacks), umlauts as AE, OE, UE
 * and accents left off; what it can't write it leaves out. Reading turns each sign back into its
 * letters and leaves everything else as it is.
 * [keys] are the signs in the script's own order, for the keypad; [also] more signs only read
 * (variant shapes); [stops] marks that part words, [drops] marks read as nothing; words written
 * [gap] apart between [open] and [close].
 */
class OldScript(
    val keys: List<ScriptSign>,
    writes: Map<String, String>,
    also: Map<String, String> = emptyMap(),
    private val stops: Set<String> = emptySet(),
    private val drops: Set<String> = emptySet(),
    private val gap: String = " ",
    private val open: String = "",
    private val close: String = "",
) {
    private val spell = keys.filter { it.reads.length == 1 && it.reads[0] in 'A'..'Z' }.associate { it.reads to it.sign } + writes
    private val longest = spell.keys.maxOf { it.length }
    private val reads = keys.associate { it.sign to it.reads } + also

    fun write(text: String): String {
        val plain = Normalizer.normalize(text.uppercase().replace("Ä", "AE").replace("Ö", "OE").replace("Ü", "UE"), Normalizer.Form.NFD)
        val words = plain.trim().split(Regex("\\s+")).map { w ->
            buildString {
                var i = 0
                while (i < w.length) {
                    val n = (minOf(longest, w.length - i) downTo 1).firstOrNull { w.substring(i, i + it) in spell }
                    if (n == null) i++ else { append(spell.getValue(w.substring(i, i + n))); i += n }
                }
            }
        }.filter { it.isNotEmpty() }
        return if (words.isEmpty()) "" else open + words.joinToString(gap) + close
    }

    fun read(text: String): String = buildString {
        text.codePoints().forEach { cp ->
            val s = String(Character.toChars(cp))
            when (s) {
                in stops -> append(' ')
                in drops -> {}
                else -> append(reads[s] ?: s)
            }
        }
    }.trim()

    companion object {
        /**
         * The Elder Futhark in its usual Latin transliteration (Wikipedia, "Elder Futhark"). Reading
         * also takes the Younger Futhark's and Anglo-Saxon shapes that differ, and the runic
         * punctuation as a space between words.
         */
        val RUNES = OldScript(
            keys = listOf(
                ScriptSign("ᚠ", "F"), ScriptSign("ᚢ", "U"), ScriptSign("ᚦ", "TH"), ScriptSign("ᚨ", "A"), ScriptSign("ᚱ", "R"), ScriptSign("ᚲ", "K"),
                ScriptSign("ᚷ", "G"), ScriptSign("ᚹ", "W"), ScriptSign("ᚺ", "H"), ScriptSign("ᚾ", "N"), ScriptSign("ᛁ", "I"), ScriptSign("ᛃ", "J"),
                ScriptSign("ᛇ", "Ï"), ScriptSign("ᛈ", "P"), ScriptSign("ᛉ", "Z"), ScriptSign("ᛊ", "S"), ScriptSign("ᛏ", "T"), ScriptSign("ᛒ", "B"),
                ScriptSign("ᛖ", "E"), ScriptSign("ᛗ", "M"), ScriptSign("ᛚ", "L"), ScriptSign("ᛜ", "NG"), ScriptSign("ᛞ", "D"), ScriptSign("ᛟ", "O"),
            ),
            writes = mapOf("TH" to "ᚦ", "NG" to "ᛜ", "C" to "ᚲ", "Q" to "ᚲ", "V" to "ᚹ", "Y" to "ᛃ", "X" to "ᚲᛊ"),
            also = mapOf("ᚴ" to "K", "ᚼ" to "H", "ᚽ" to "H", "ᛋ" to "S", "ᛌ" to "S", "ᛦ" to "Z", "ᚬ" to "O", "ᚩ" to "O", "ᛅ" to "A", "ᛆ" to "A", "ᚪ" to "A", "ᛐ" to "T", "ᛘ" to "M", "ᛙ" to "M", "ᛧ" to "Z", "ᚯ" to "Ø"),
            stops = setOf("᛫", "᛬", "᛭"),
        )

        /**
         * Ogham as Unicode names its letters: the four groups of five, then the extra letters
         * (forfeda) EA, OI, UI, IA, AE and P. Written between the feather marks, with the stem-line
         * space mark between words.
         */
        val OGHAM = OldScript(
            keys = listOf(
                ScriptSign("ᚁ", "B"), ScriptSign("ᚂ", "L"), ScriptSign("ᚃ", "F"), ScriptSign("ᚄ", "S"), ScriptSign("ᚅ", "N"),
                ScriptSign("ᚆ", "H"), ScriptSign("ᚇ", "D"), ScriptSign("ᚈ", "T"), ScriptSign("ᚉ", "C"), ScriptSign("ᚊ", "Q"),
                ScriptSign("ᚋ", "M"), ScriptSign("ᚌ", "G"), ScriptSign("ᚍ", "NG"), ScriptSign("ᚎ", "Z"), ScriptSign("ᚏ", "R"),
                ScriptSign("ᚐ", "A"), ScriptSign("ᚑ", "O"), ScriptSign("ᚒ", "U"), ScriptSign("ᚓ", "E"), ScriptSign("ᚔ", "I"),
                ScriptSign("ᚕ", "EA"), ScriptSign("ᚖ", "OI"), ScriptSign("ᚗ", "UI"), ScriptSign("ᚘ", "IA"), ScriptSign("ᚙ", "AE"), ScriptSign("ᚚ", "P"),
            ),
            writes = mapOf("NG" to "ᚍ", "K" to "ᚉ", "V" to "ᚃ", "J" to "ᚔ", "Y" to "ᚔ", "W" to "ᚒ", "X" to "ᚉᚄ"),
            stops = setOf(" "),
            drops = setOf("᚛", "᚜"),
            gap = " ",
            open = "᚛",
            close = "᚜",
        )

        /**
         * Egyptian hieroglyphs that each stand for one sound (Gardiner's uniliteral signs), as the
         * "write your name" alphabets use them: G1 vulture A, D58 foot B, V31 basket K, D46 hand D,
         * M17 reed I, I9 viper F, W11 jar stand G, O4 shelter H, I10 cobra J, E23 lion L, G17 owl M,
         * N35 water N, V4 lasso O, Q3 stool P, N29 hill Q, D21 mouth R, S29 cloth S, X1 bread T,
         * G43 quail chick U, M17A two reeds Y, O34 bolt Z, N37 pool SH, Aa1 placenta KH,
         * V13 tethering rope CH. Reading also takes D36 arm as A.
         */
        val HIEROGLYPHS = OldScript(
            keys = listOf(
                ScriptSign("𓄿", "A"), ScriptSign("𓃀", "B"), ScriptSign("𓎡", "K", "C K"), ScriptSign("𓂧", "D"), ScriptSign("𓇋", "I", "E I"), ScriptSign("𓆑", "F", "F V"),
                ScriptSign("𓎼", "G"), ScriptSign("𓉔", "H"), ScriptSign("𓆓", "J"), ScriptSign("𓃭", "L"), ScriptSign("𓅓", "M"), ScriptSign("𓈖", "N"),
                ScriptSign("𓍯", "O"), ScriptSign("𓊪", "P"), ScriptSign("𓈎", "Q"), ScriptSign("𓂋", "R"), ScriptSign("𓋴", "S"), ScriptSign("𓏏", "T"),
                ScriptSign("𓅱", "U", "U W"), ScriptSign("𓇌", "Y"), ScriptSign("𓊃", "Z"), ScriptSign("𓈙", "SH"), ScriptSign("𓐍", "KH"), ScriptSign("𓍿", "CH"),
            ),
            writes = mapOf("SCH" to "𓈙", "SH" to "𓈙", "C" to "𓎡", "E" to "𓇋", "V" to "𓆑", "W" to "𓅱", "X" to "𓎡𓋴"),
            also = mapOf("𓂝" to "A"),
        )
    }
}
