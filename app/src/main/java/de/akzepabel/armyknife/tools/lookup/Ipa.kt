package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.delete
import androidx.compose.ui.text.TextRange
import de.akzepabel.armyknife.R

/**
 * The International Phonetic Alphabet: the letters and marks of its chart, their names, and the
 * keyboard to type them on.
 *
 * Symbols and English names: the IPA chart (International Phonetic Association, revised 2020,
 * CC BY-SA 3.0); a consonant's name is its cell's voicing, place and manner, a vowel's its height,
 * backness and rounding. German names: German Wikipedia "Liste der IPA-Zeichen" (CC BY-SA 4.0),
 * ⱱ from its article "Stimmhafter labiodentaler Flap". The keyboard follows SIL's IPA keyboard
 * (github.com/keymanapp/keyboards, release/sil/sil_ipa, MIT): each chart letter on long-press of
 * the Latin key SIL puts it under, its Shift layer's small capitals folded into the same lists.
 */
object Ipa {
    /** A letter or mark; [tagEn]/[tagDe] label its chart cell (the consonants' place). */
    class Sign(val symbol: String, val en: String, val de: String, val tagEn: String = "", val tagDe: String = tagEn) {
        fun name(german: Boolean) = if (german) de else en
        fun tag(german: Boolean) = if (german) tagDe else tagEn
        /** A combining mark, drawn on a dotted circle. */
        val combining get() = symbol.length == 1 && Character.getType(symbol[0]) == Character.NON_SPACING_MARK.toInt()
        val shown get() = if (combining) "◌$symbol" else symbol
        /** U+0283; several code points for a sequence. */
        val code get() = codeOf(symbol)
    }

    /** The chart's consonant rows, then the non-pulmonic and other symbols. */
    enum class Group(@param:StringRes val title: Int) {
        PLOSIVE(R.string.ipa_plosive), NASAL(R.string.ipa_nasal), TRILL(R.string.ipa_trill), TAP(R.string.ipa_tap),
        FRICATIVE(R.string.ipa_fricative), LATERAL_FRICATIVE(R.string.ipa_lateral_fricative), APPROXIMANT(R.string.ipa_approximant),
        LATERAL_APPROXIMANT(R.string.ipa_lateral_approximant), CLICKS(R.string.ipa_clicks), IMPLOSIVES(R.string.ipa_implosives), OTHER(R.string.ipa_other),
    }

    /** A vowel on the trapezoid: [height] 0 (close) to 6 (open), [x] its column's centre as a share of the width, [rounded] its side of the pair (null: unpaired). */
    class Vowel(val sign: Sign, val height: Int, val x: Float, val rounded: Boolean?)

    private class Place(val en: String, val tag: String)

    private val bilabial = Place("bilabial", "bilabial")
    private val labiodental = Place("labiodental", "labiodent.")
    private val dental = Place("dental", "dental")
    private val alveolar = Place("alveolar", "alveolar")
    private val postalveolar = Place("postalveolar", "postalv.")
    private val retroflex = Place("retroflex", "retroflex")
    private val palatal = Place("palatal", "palatal")
    private val velar = Place("velar", "velar")
    private val uvular = Place("uvular", "uvular")
    private val pharyngeal = Place("pharyngeal", "pharyng.")
    private val glottal = Place("glottal", "glottal")

    /** A pulmonic consonant: its English name from its cell, [manner] where the row's word doesn't fit (tap or flap). */
    private fun c(place: Place, voiced: Boolean, symbol: String, de: String, manner: String) =
        Sign(symbol, (if (voiced) "Voiced " else "Voiceless ") + place.en + " " + manner, de, place.tag)

    val consonants: Map<Group, List<Sign>> = linkedMapOf(
        Group.PLOSIVE to listOf(
            c(bilabial, false, "p", "Stimmloser bilabialer Plosiv", "plosive"), c(bilabial, true, "b", "Stimmhafter bilabialer Plosiv", "plosive"),
            c(alveolar, false, "t", "Stimmloser alveolarer Plosiv", "plosive"), c(alveolar, true, "d", "Stimmhafter alveolarer Plosiv", "plosive"),
            c(retroflex, false, "ʈ", "Stimmloser retroflexer Plosiv", "plosive"), c(retroflex, true, "ɖ", "Stimmhafter retroflexer Plosiv", "plosive"),
            c(palatal, false, "c", "Stimmloser palataler Plosiv", "plosive"), c(palatal, true, "ɟ", "Stimmhafter palataler Plosiv", "plosive"),
            c(velar, false, "k", "Stimmloser velarer Plosiv", "plosive"), c(velar, true, "ɡ", "Stimmhafter velarer Plosiv", "plosive"),
            c(uvular, false, "q", "Stimmloser uvularer Plosiv", "plosive"), c(uvular, true, "ɢ", "Stimmhafter uvularer Plosiv", "plosive"),
            c(glottal, false, "ʔ", "Glottaler Plosiv", "plosive"),
        ),
        Group.NASAL to listOf(
            c(bilabial, true, "m", "Stimmhafter bilabialer Nasal", "nasal"), c(labiodental, true, "ɱ", "Stimmhafter labiodentaler Nasal", "nasal"),
            c(alveolar, true, "n", "Stimmhafter alveolarer Nasal", "nasal"), c(retroflex, true, "ɳ", "Stimmhafter retroflexer Nasal", "nasal"),
            c(palatal, true, "ɲ", "Stimmhafter palataler Nasal", "nasal"), c(velar, true, "ŋ", "Stimmhafter velarer Nasal", "nasal"),
            c(uvular, true, "ɴ", "Stimmhafter uvularer Nasal", "nasal"),
        ),
        Group.TRILL to listOf(
            c(bilabial, true, "ʙ", "Stimmhafter bilabialer Vibrant", "trill"), c(alveolar, true, "r", "Stimmhafter alveolarer Vibrant", "trill"),
            c(uvular, true, "ʀ", "Stimmhafter uvularer Vibrant", "trill"),
        ),
        Group.TAP to listOf(
            c(labiodental, true, "ⱱ", "Stimmhafter labiodentaler Flap", "flap"), c(alveolar, true, "ɾ", "Stimmhafter alveolarer Tap", "tap"),
            c(retroflex, true, "ɽ", "Stimmhafter retroflexer Flap", "flap"),
        ),
        Group.FRICATIVE to listOf(
            c(bilabial, false, "ɸ", "Stimmloser bilabialer Frikativ", "fricative"), c(bilabial, true, "β", "Stimmhafter bilabialer Frikativ", "fricative"),
            c(labiodental, false, "f", "Stimmloser labiodentaler Frikativ", "fricative"), c(labiodental, true, "v", "Stimmhafter labiodentaler Frikativ", "fricative"),
            c(dental, false, "θ", "Stimmloser dentaler Frikativ", "fricative"), c(dental, true, "ð", "Stimmhafter dentaler Frikativ", "fricative"),
            c(alveolar, false, "s", "Stimmloser alveolarer Frikativ", "fricative"), c(alveolar, true, "z", "Stimmhafter alveolarer Frikativ", "fricative"),
            c(postalveolar, false, "ʃ", "Stimmloser postalveolarer Frikativ", "fricative"), c(postalveolar, true, "ʒ", "Stimmhafter postalveolarer Frikativ", "fricative"),
            c(retroflex, false, "ʂ", "Stimmloser retroflexer Frikativ", "fricative"), c(retroflex, true, "ʐ", "Stimmhafter retroflexer Frikativ", "fricative"),
            c(palatal, false, "ç", "Stimmloser palataler Frikativ", "fricative"), c(palatal, true, "ʝ", "Stimmhafter palataler Frikativ", "fricative"),
            c(velar, false, "x", "Stimmloser velarer Frikativ", "fricative"), c(velar, true, "ɣ", "Stimmhafter velarer Frikativ", "fricative"),
            c(uvular, false, "χ", "Stimmloser uvularer Frikativ", "fricative"), c(uvular, true, "ʁ", "Stimmhafter uvularer Frikativ", "fricative"),
            c(pharyngeal, false, "ħ", "Stimmloser pharyngaler Frikativ", "fricative"), c(pharyngeal, true, "ʕ", "Stimmhafter pharyngaler Frikativ", "fricative"),
            c(glottal, false, "h", "Stimmloser glottaler Frikativ", "fricative"), c(glottal, true, "ɦ", "Stimmhafter glottaler Frikativ", "fricative"),
        ),
        Group.LATERAL_FRICATIVE to listOf(
            c(alveolar, false, "ɬ", "Stimmloser lateraler alveolarer Frikativ", "lateral fricative"),
            c(alveolar, true, "ɮ", "Stimmhafter lateraler alveolarer Frikativ", "lateral fricative"),
        ),
        Group.APPROXIMANT to listOf(
            c(labiodental, true, "ʋ", "Stimmhafter labiodentaler Approximant", "approximant"), c(alveolar, true, "ɹ", "Stimmhafter alveolarer Approximant", "approximant"),
            c(retroflex, true, "ɻ", "Stimmhafter retroflexer Approximant", "approximant"), c(palatal, true, "j", "Stimmhafter palataler Approximant", "approximant"),
            c(velar, true, "ɰ", "Stimmhafter velarer Approximant", "approximant"),
        ),
        Group.LATERAL_APPROXIMANT to listOf(
            c(alveolar, true, "l", "Stimmhafter lateraler alveolarer Approximant", "lateral approximant"),
            c(retroflex, true, "ɭ", "Stimmhafter lateraler retroflexer Approximant", "lateral approximant"),
            c(palatal, true, "ʎ", "Stimmhafter lateraler palataler Approximant", "lateral approximant"),
            c(velar, true, "ʟ", "Stimmhafter lateraler velarer Approximant", "lateral approximant"),
        ),
        // the chart's boxes beside the table, in its words
        Group.CLICKS to listOf(
            Sign("ʘ", "Bilabial click", "Bilabialer Klick", "bilabial"),
            Sign("ǀ", "Dental click", "Dentaler Klick", "dental"),
            Sign("ǃ", "(Post)alveolar click", "Postalveolarer Klick", "postalv."),
            Sign("ǂ", "Palatoalveolar click", "Palatoalveolarer Klick", "palatoalv."),
            Sign("ǁ", "Alveolar lateral click", "Lateraler alveolarer Klick", "lateral"),
        ),
        Group.IMPLOSIVES to listOf(
            Sign("ɓ", "Voiced bilabial implosive", "Stimmhafter bilabialer Implosiv", "bilabial"),
            Sign("ɗ", "Voiced dental/alveolar implosive", "Stimmhafter dentaler Implosiv", "alveolar", "dental"),
            Sign("ʄ", "Voiced palatal implosive", "Stimmhafter palataler Implosiv", "palatal"),
            Sign("ɠ", "Voiced velar implosive", "Stimmhafter velarer Implosiv", "velar"),
            Sign("ʛ", "Voiced uvular implosive", "Stimmhafter uvularer Implosiv", "uvular"),
        ),
        Group.OTHER to listOf(
            Sign("ʍ", "Voiceless labial-velar fricative", "Stimmloser labiovelarer Frikativ", "labial-vel.", "labiovelar"),
            Sign("w", "Voiced labial-velar approximant", "Stimmhafter labiovelarer Approximant", "labial-vel.", "labiovelar"),
            Sign("ɥ", "Voiced labial-palatal approximant", "Stimmhafter labiopalataler Approximant", "labial-pal.", "labiopal."),
            Sign("ʜ", "Voiceless epiglottal fricative", "Stimmloser epiglottaler Frikativ", "epiglottal"),
            Sign("ʢ", "Voiced epiglottal fricative", "Stimmhafter epiglottaler Frikativ", "epiglottal"),
            Sign("ʡ", "Epiglottal plosive", "Epiglottaler Plosiv", "epiglottal"),
            Sign("ɕ", "Voiceless alveolo-palatal fricative", "Stimmloser alveolopalataler Frikativ", "alv.-pal."),
            Sign("ʑ", "Voiced alveolo-palatal fricative", "Stimmhafter alveolopalataler Frikativ", "alv.-pal."),
            Sign("ɺ", "Voiced alveolar lateral flap", "Stimmhafter lateraler alveolarer Flap", "lat. flap", "lat. Flap"),
            Sign("ɧ", "Simultaneous ʃ and x", "Stimmloser velopalataler Frikativ", "ʃ + x"),
            Sign("ɫ", "Velarized alveolar lateral approximant", "Velarisierter lateraler alveolarer Approximant", "velarized", "velarisiert"),
        ),
    )

    private fun v(symbol: String, height: Int, x: Float, rounded: Boolean?, en: String, de: String) = Vowel(Sign(symbol, en, de), height, x, rounded)

    // x: the trapezoid's front edge runs from 0.13 (close) to 0.46 (open), the central line from 0.52 to 0.69, the back edge stays at 0.87
    val vowels: List<Vowel> = listOf(
        v("i", 0, 0.13f, false, "Close front unrounded vowel", "Ungerundeter geschlossener Vorderzungenvokal"),
        v("y", 0, 0.13f, true, "Close front rounded vowel", "Gerundeter geschlossener Vorderzungenvokal"),
        v("ɨ", 0, 0.52f, false, "Close central unrounded vowel", "Ungerundeter geschlossener Zentralvokal"),
        v("ʉ", 0, 0.52f, true, "Close central rounded vowel", "Gerundeter geschlossener Zentralvokal"),
        v("ɯ", 0, 0.87f, false, "Close back unrounded vowel", "Ungerundeter geschlossener Hinterzungenvokal"),
        v("u", 0, 0.87f, true, "Close back rounded vowel", "Gerundeter geschlossener Hinterzungenvokal"),
        v("ɪ", 1, 0.31f, false, "Near-close near-front unrounded vowel", "Ungerundeter zentralisierter fast geschlossener Vorderzungenvokal"),
        v("ʏ", 1, 0.31f, true, "Near-close near-front rounded vowel", "Gerundeter zentralisierter fast geschlossener Vorderzungenvokal"),
        v("ʊ", 1, 0.76f, null, "Near-close near-back rounded vowel", "Gerundeter zentralisierter fast geschlossener Hinterzungenvokal"),
        v("e", 2, 0.18f, false, "Close-mid front unrounded vowel", "Ungerundeter halbgeschlossener Vorderzungenvokal"),
        v("ø", 2, 0.18f, true, "Close-mid front rounded vowel", "Gerundeter halbgeschlossener Vorderzungenvokal"),
        v("ɘ", 2, 0.58f, false, "Close-mid central unrounded vowel", "Ungerundeter halbgeschlossener Zentralvokal"),
        v("ɵ", 2, 0.58f, true, "Close-mid central rounded vowel", "Gerundeter halbgeschlossener Zentralvokal"),
        v("ɤ", 2, 0.87f, false, "Close-mid back unrounded vowel", "Ungerundeter halbgeschlossener Hinterzungenvokal"),
        v("o", 2, 0.87f, true, "Close-mid back rounded vowel", "Gerundeter halbgeschlossener Hinterzungenvokal"),
        v("ə", 3, 0.60f, null, "Mid central vowel", "Mittlerer Zentralvokal"),
        v("ɛ", 4, 0.30f, false, "Open-mid front unrounded vowel", "Ungerundeter halboffener Vorderzungenvokal"),
        v("œ", 4, 0.30f, true, "Open-mid front rounded vowel", "Gerundeter halboffener Vorderzungenvokal"),
        v("ɜ", 4, 0.63f, false, "Open-mid central unrounded vowel", "Ungerundeter halboffener Zentralvokal"),
        v("ɞ", 4, 0.63f, true, "Open-mid central rounded vowel", "Gerundeter halboffener Zentralvokal"),
        v("ʌ", 4, 0.87f, false, "Open-mid back unrounded vowel", "Ungerundeter halboffener Hinterzungenvokal"),
        v("ɔ", 4, 0.87f, true, "Open-mid back rounded vowel", "Gerundeter halboffener Hinterzungenvokal"),
        v("æ", 5, 0.37f, null, "Near-open front unrounded vowel", "Ungerundeter fast offener Vorderzungenvokal"),
        v("ɐ", 5, 0.66f, null, "Near-open central vowel", "Fast offener Zentralvokal"),
        v("a", 6, 0.46f, false, "Open front unrounded vowel", "Ungerundeter offener Vorderzungenvokal"),
        v("ɶ", 6, 0.46f, true, "Open front rounded vowel", "Gerundeter offener Vorderzungenvokal"),
        v("ɑ", 6, 0.87f, false, "Open back unrounded vowel", "Ungerundeter offener Hinterzungenvokal"),
        v("ɒ", 6, 0.87f, true, "Open back rounded vowel", "Gerundeter offener Hinterzungenvokal"),
    )

    /** Suprasegmentals, diacritics and tones: English as the chart names them, German after the list's descriptions. */
    val marks: List<Sign> = listOf(
        Sign("ˈ", "Primary stress", "Hauptbetonung"),
        Sign("ˌ", "Secondary stress", "Nebenbetonung"),
        Sign("ː", "Long", "Lang"),
        Sign("ˑ", "Half-long", "Halblang"),
        Sign("̆", "Extra-short", "Besonders kurz"),
        Sign("|", "Minor (foot) group", "Untergeordnete Intonationsgruppe"),
        Sign("‖", "Major (intonation) group", "Übergeordnete Intonationsgruppe"),
        Sign(".", "Syllable break", "Silbengrenze"),
        Sign("‿", "Linking (absence of a break)", "Liaisonbogen"),
        Sign("͡", "Tie bar", "Ligaturbogen"),
        Sign("̥", "Voiceless", "Stimmlos"),
        Sign("̬", "Voiced", "Stimmhaft"),
        Sign("̃", "Nasalized", "Nasaliert"),
        Sign("̩", "Syllabic", "Silbisch"),
        Sign("̯", "Non-syllabic", "Nicht silbisch"),
        Sign("̪", "Dental", "Dental"),
        Sign("̈", "Centralized", "Zentralisiert"),
        Sign("̽", "Mid-centralized", "Zur Mitte zentralisiert"),
        Sign("̚", "No audible release", "Keine hörbare Plosion"),
        Sign("˞", "Rhoticity", "Rhotisch"),
        Sign("ʰ", "Aspirated", "Aspiriert"),
        Sign("ʷ", "Labialized", "Labialisiert"),
        Sign("ʲ", "Palatalized", "Palatalisiert"),
        Sign("ˠ", "Velarized", "Velarisiert"),
        Sign("ˤ", "Pharyngealized", "Pharyngalisiert"),
        Sign("ⁿ", "Nasal release", "Nasale Plosion"),
        Sign("ˡ", "Lateral release", "Laterale Plosion"),
        Sign("˥", "Extra high tone", "Besonders hoher Ton"),
        Sign("˦", "High tone", "Hoher Ton"),
        Sign("˧", "Mid tone", "Mittlerer Ton"),
        Sign("˨", "Low tone", "Niedriger Ton"),
        Sign("˩", "Extra low tone", "Besonders niedriger Ton"),
        Sign("ꜜ", "Downstep", "Downstep"),
        Sign("ꜛ", "Upstep", "Upstep"),
        Sign("↗", "Global rise", "Globaler Tonanstieg"),
        Sign("↘", "Global fall", "Globaler Tonabfall"),
        Sign("ʼ", "Ejective", "Ejektiv"),
    )

    private val bySymbol: Map<String, Sign> = (consonants.values.flatten() + vowels.map { it.sign } + marks).associateBy { it.symbol }.let { m ->
        // the IPA takes a plain g for its ɡ: the g key types that
        val g = m.getValue("ɡ")
        m + ("g" to Sign("g", g.en, g.de, g.tagEn, g.tagDe))
    }

    fun sign(symbol: String): Sign? = bySymbol[symbol]

    /** Every letter and mark, for search. */
    val all: Collection<Sign> get() = bySymbol.values

    /** The chart letters on long-press of each key, in SIL's order. */
    val variants: Map<String, List<String>> = mapOf(
        "q" to "ʔʕʡʢ", "w" to "ɰʍ", "e" to "ɘəɛɜœɶ", "r" to "ɹɻɽɾʀʁ", "t" to "θʈ", "y" to "ʏ", "u" to "ɯʉʊʌ", "i" to "ɨɪ", "o" to "øɔɵɤɞ",
        "p" to "ʘǀǁǂǃ", "a" to "æɐɑɒ", "s" to "ʂʃ", "d" to "ðɗɖ", "f" to "ɸ", "g" to "ɡɠɣɢʛ", "h" to "ħɥɦɧʜ", "j" to "ɟʄʝ",
        "l" to "ɫɬɭɮɺʎʟ", "z" to "ʐʑʒ", "x" to "χ", "c" to "çɕ", "v" to "ʋⱱ", "b" to "ɓβʙ", "n" to "ŋɲɳɴ", "m" to "ɱ",
    ).mapValues { (_, s) -> s.map(Char::toString) }

    /** The letter rows: QWERTZ in German, QWERTY otherwise; schwa, the commonest vowel in transcriptions, under p. */
    fun letterRows(german: Boolean): List<List<String>> =
        listOf(if (german) "qwertzuiop" else "qwertyuiop", "asdfghjklə", if (german) "yxcvbnm" else "zxcvbnm").map { r -> r.map(Char::toString) }

    /** The letters' bottom row, around the space bar. */
    val letterBottom = listOf("ˈ", "ˌ", "ː") to listOf(".", "/")

    /** The marks layer: suprasegmentals, diacritics, raised letters, tones. */
    val markRows: List<List<String>> = listOf(
        listOf("ˈ", "ˌ", "ː", "ˑ", "̆", "|", "‖", ".", "‿", "͡"),
        listOf("̥", "̬", "̃", "̩", "̯", "̪", "̈", "̽", "̚", "˞"),
        listOf("ʰ", "ʷ", "ʲ", "ˠ", "ˤ", "ⁿ", "ˡ"),
        listOf("˥", "˦", "˧", "˨", "˩", "ꜜ", "ꜛ", "↗", "↘", "ʼ"),
    )

    fun codeOf(s: String): String = s.codePoints().toArray().joinToString(" ") { "U+%04X".format(it) }

    /** The letters with a recording; the marks have none, they only sound on a letter. */
    val sounded: Set<String> by lazy { (consonants.values.flatten() + vowels.map { it.sign }).map { it.symbol }.toSet() }

    /** The recording of [symbol]: consonants as "ba, aba", vowels alone. */
    fun soundAsset(symbol: String): String = "ipa/" + symbol.codePoints().toArray().joinToString("_") { "%04x".format(it) } + ".webm"

    /** Types [s] at the cursor of [field], over what's selected. */
    fun type(field: TextFieldState, s: String) = field.edit {
        val from = selection.min
        replace(from, selection.max, s)
        selection = TextRange(from + s.length)
    }

    /** Deletes what's selected in [field], or else the symbol before its cursor: a letter with the marks on it goes mark by mark, as typed. */
    fun delete(field: TextFieldState) = field.edit {
        val end = selection.max
        val from = if (selection.collapsed && end > 0) asCharSequence().toString().offsetByCodePoints(end, -1) else selection.min
        delete(from, end)
        selection = TextRange(from)
    }

    /** Signs whose name or symbol matches [query]: a symbol itself first, then names containing the words. */
    fun search(query: String, german: Boolean): List<Sign> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        sign(q)?.let { return listOf(it) }
        // German Wikipedia's article for ə is "Schwa"
        if (q.equals("schwa", ignoreCase = true)) return listOfNotNull(sign("ə"))
        val words = q.lowercase().split(Regex("\\s+"))
        if (words.sumOf { it.length } < 4) return emptyList()
        return all.filter { s -> words.all { w -> s.name(german).lowercase().contains(w) || s.name(!german).lowercase().contains(w) } }
    }
}
