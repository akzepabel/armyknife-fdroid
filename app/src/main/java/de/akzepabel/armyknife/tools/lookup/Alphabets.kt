package de.akzepabel.armyknife.tools.lookup

import java.text.Normalizer

/** The scripts in Alphabete; Hebrew and Arabic read right to left, braille is Latin in dots. */
enum class Script { GREEK, CYRILLIC, HEBREW, ARABIC, BRAILLE, KANA, HANGUL, GEORGIAN, ARMENIAN }

/**
 * A way of writing a language in Latin letters, where more than one is in real use (Russian):
 * Duden for German readers, BGN/PCGN (as English writes it: ë as yo, no ъ ь marks), ISO 9 one
 * letter for one, and the passport system since 2013 (ICAO Doc 9303). Tables after Wikipedia,
 * "Romanization of Russian" (revision 1357944195, CC BY-SA 4.0).
 */
enum class Romanization { DUDEN, BGN, ISO9, ICAO }


/**
 * Each alphabet has ordered keys and a reading into Latin letters. The generated tables and
 * context rules for Japanese, Korean, Georgian and Armenian are in MoreScripts.
 */
enum class Alphabet(val code: String, val script: Script, letters: String) {
    GREEK("el", Script.GREEK, "α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω"),
    ANCIENT_GREEK("grc", Script.GREEK, "α β γ δ ε ζ η θ ι κ λ μ ν ξ ο π ρ σ τ υ φ χ ψ ω ϝ ϙ ϡ"),
    RUSSIAN("ru", Script.CYRILLIC, "а б в г д е ё ж з и й к л м н о п р с т у ф х ц ч ш щ ъ ы ь э ю я"),
    UKRAINIAN("uk", Script.CYRILLIC, "а б в г ґ д е є ж з и і ї й к л м н о п р с т у ф х ц ч ш щ ь ю я"),
    BELARUSIAN("be", Script.CYRILLIC, "а б в г д е ё ж з і й к л м н о п р с т у ў ф х ц ч ш ы ь э ю я"),
    BULGARIAN("bg", Script.CYRILLIC, "а б в г д е ж з и й к л м н о п р с т у ф х ц ч ш щ ъ ь ю я"),
    SERBIAN("sr", Script.CYRILLIC, "а б в г д ђ е ж з и ј к л љ м н њ о п р с т ћ у ф х ц ч џ ш"),
    MACEDONIAN("mk", Script.CYRILLIC, "а б в г д ѓ е ж з ѕ и ј к л љ м н њ о п р с т ќ у ф х ц ч џ ш"),
    // the five letters with a form of their own at a word's end follow their letter
    HEBREW("he", Script.HEBREW, "א ב ג ד ה ו ז ח ט י כ ך ל מ ם נ ן ס ע פ ף צ ץ ק ר ש ת"),
    ARABIC("ar", Script.ARABIC, "ا ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي ء ة ى"),
    BRAILLE_DE("de", Script.BRAILLE, Braille.letters(german = true).joinToString(" ")),
    BRAILLE_EN("en", Script.BRAILLE, Braille.letters(german = false).joinToString(" ")),
    HIRAGANA("ja", Script.KANA, MoreScripts.hiraganaBase.joinToString(" ")),
    KATAKANA("ja", Script.KANA, MoreScripts.katakanaBase.joinToString(" ")),
    HANGUL("ko", Script.HANGUL, MoreScripts.koreanKeys.joinToString(" ")),
    GEORGIAN("ka", Script.GEORGIAN, MoreScripts.georgianKeys.joinToString(" ")),
    ARMENIAN("hy", Script.ARMENIAN, MoreScripts.armenianKeys.joinToString(" "));

    val letters: List<String> = letters.split(' ')
    val greek: Boolean get() = script == Script.GREEK

    /** Whether the script has capitals. */
    val cased: Boolean get() = script == Script.GREEK || script == Script.CYRILLIC || script == Script.ARMENIAN

    val rtl: Boolean get() = script == Script.HEBREW || script == Script.ARABIC

    val braille: Boolean get() = script == Script.BRAILLE

    /** The ways of writing it in Latin letters to choose from; empty where there is one. */
    val systems: List<Romanization> get() = if (this == RUSSIAN) Romanization.entries else emptyList()

    /** The system used when none is chosen: the one for the app's language. */
    fun defaultSystem(german: Boolean): Romanization? = if (this == RUSSIAN) (if (german) Romanization.DUDEN else Romanization.BGN) else null

    /** A letter's capital: the one the tile shows above the small one (ς has none of its own). */
    fun upper(letter: String): String = if (letter == "ς") "Σ" else if (this == ARMENIAN) ScriptRomanizationData.armenianCapitals[letter] ?: letter.uppercase() else letter.uppercase()

    /** One letter on its own, as its tile shows it: "θ" → "th", "ж" → "zh" (Russian in German: "sch"), "ב" → "b, v". */
    fun latinOf(letter: String, german: Boolean, system: Romanization? = null): String =
        if (braille) letter else if (script in setOf(Script.KANA, Script.HANGUL, Script.GEORGIAN, Script.ARMENIAN)) MoreScripts.tile(this, letter) else Alphabets.tileLatin(this, letter, german)
            // Russian е is ye only at a word's start: its tile shows the usual e
            ?: if (this == RUSSIAN && letter == "е") "e" else toLatin(letter, german, system).lowercase()

    /** [text] in Latin letters by this language's rules; anything not of its script stays as it is. */
    fun toLatin(text: String, german: Boolean, system: Romanization? = null): String = when (this) {
        GREEK -> Alphabets.modernGreek(text)
        ANCIENT_GREEK -> Alphabets.ancientGreek(text)
        HEBREW -> Alphabets.hebrew(text)
        ARABIC -> Alphabets.arabic(text, german)
        BRAILLE_DE -> Braille.toLatin(text, german = true)
        BRAILLE_EN -> Braille.toLatin(text, german = false)
        HIRAGANA -> MoreScripts.kanaToLatin(text, false)
        KATAKANA -> MoreScripts.kanaToLatin(text, true)
        HANGUL -> MoreScripts.hangulToLatin(text)
        GEORGIAN -> MoreScripts.letterToLatin(text, false)
        ARMENIAN -> MoreScripts.letterToLatin(text, true)
        else -> Alphabets.cyrillic(text, this, german, system)
    }

    /** [text] with its last word ended: a last σ as ς, a Hebrew letter in its final form (ך ם ן ף ץ). */
    fun endWord(text: String): String {
        val last = text.lastOrNull() ?: return text
        val final = (if (greek && last == 'σ') 'ς' else if (this == HEBREW) Alphabets.HebrewFinal[last] else null) ?: return text
        return text.dropLast(1) + final
    }

    /** [text] with a last final form made an inner letter again, as the word goes on. */
    fun continueWord(text: String): String {
        val last = text.lastOrNull() ?: return text
        val inner = (if (greek && last == 'ς') 'σ' else if (this == HEBREW) Alphabets.HebrewInner[last] else null) ?: return text
        return text.dropLast(1) + inner
    }

    /** Latin [text] back in this language's letters, by the same rules: a best guess, as some Latin letters stand for several. */
    fun fromLatin(text: String, german: Boolean, system: Romanization? = null): String = when (this) {
        HIRAGANA -> MoreScripts.kanaFromLatin(text, false)
        KATAKANA -> MoreScripts.kanaFromLatin(text, true)
        HANGUL -> MoreScripts.hangulFromLatin(text)
        GEORGIAN -> MoreScripts.letterFromLatin(text, false)
        ARMENIAN -> MoreScripts.letterFromLatin(text, true)
        else -> Alphabets.fromLatin(text, this, german, system)
    }
}

object Alphabets {
    /** Greek letters' names, for the tiles. */
    val greekNames = mapOf(
        "α" to "Alpha", "β" to "Beta", "γ" to "Gamma", "δ" to "Delta", "ε" to "Epsilon", "ζ" to "Zeta", "η" to "Eta", "θ" to "Theta",
        "ι" to "Iota", "κ" to "Kappa", "λ" to "Lambda", "μ" to "Mu", "ν" to "Nu", "ξ" to "Xi", "ο" to "Omicron", "π" to "Pi", "ρ" to "Rho",
        "σ" to "Sigma", "τ" to "Tau", "υ" to "Upsilon", "φ" to "Phi", "χ" to "Chi", "ψ" to "Psi", "ω" to "Omega",
        "ϝ" to "Digamma", "ϙ" to "Koppa", "ϡ" to "Sampi",
    )

    /** German names where they differ. */
    val greekNamesDe = mapOf("Mu" to "My", "Nu" to "Ny", "Omicron" to "Omikron", "Upsilon" to "Ypsilon")

    /** Hebrew letters' names, in English and German; a final form is its letter's "sofit". */
    private val hebrewNames = run {
        val letters = "א ב ג ד ה ו ז ח ט י כ ל מ נ ס ע פ צ ק ר ש ת".split(' ')
        val en = "Alef Bet Gimel Dalet He Vav Zayin Het Tet Yod Kaf Lamed Mem Nun Samekh Ayin Pe Tsadi Qof Resh Shin Tav".split(' ')
        val de = "Aleph Beth Gimel Daleth He Waw Sajin Chet Tet Jod Kaph Lamed Mem Nun Samech Ajin Pe Zade Qoph Resch Schin Taw".split(' ')
        letters.indices.associate { letters[it] to (en[it] to de[it]) }
    }

    /** Arabic letters' names, as ALA-LC (English) and DIN 31635 (German) write them. */
    private val arabicNames = run {
        val letters = "ا ب ت ث ج ح خ د ذ ر ز س ش ص ض ط ظ ع غ ف ق ك ل م ن ه و ي ء ة ى".split(' ')
        val en = ("Alif,Bāʾ,Tāʾ,Thāʾ,Jīm,Ḥāʾ,Khāʾ,Dāl,Dhāl,Rāʾ,Zāy,Sīn,Shīn,Ṣād,Ḍād,Ṭāʾ,Ẓāʾ,ʿAyn,Ghayn,Fāʾ,Qāf,Kāf,Lām,Mīm,Nūn,Hāʾ," +
            "Wāw,Yāʾ,Hamzah,Tāʾ marbūṭah,Alif maqṣūrah").split(',')
        val de = ("Alif,Bāʾ,Tāʾ,Ṯāʾ,Ǧīm,Ḥāʾ,Ḫāʾ,Dāl,Ḏāl,Rāʾ,Zāy,Sīn,Šīn,Ṣād,Ḍād,Ṭāʾ,Ẓāʾ,ʿAin,Ġain,Fāʾ,Qāf,Kāf,Lām,Mīm,Nūn,Hāʾ," +
            "Wāw,Yāʾ,Hamza,Tāʾ marbūṭa,Alif maqṣūra").split(',')
        letters.indices.associate { letters[it] to (en[it] to de[it]) }
    }

    /** A letter's name for its tile: Greek, Hebrew and Arabic letters have one; Cyrillic ones are named by their sound. */
    fun letterName(a: Alphabet, letter: String, german: Boolean): String? = when (a.script) {
        Script.GREEK -> greekNames[letter]?.let { if (german) greekNamesDe[it] ?: it else it }
        Script.HEBREW -> (hebrewNames[letter] ?: hebrewNames[HebrewInner[letter.single()].toString()]?.let { (en, de) -> "$en sofit" to "$de sofit" })
            ?.let { (en, de) -> if (german) de else en }
        Script.ARABIC -> arabicNames[letter]?.let { (en, de) -> if (german) de else en }
        Script.CYRILLIC, Script.BRAILLE, Script.KANA, Script.HANGUL, Script.GEORGIAN, Script.ARMENIAN -> null
    }

    private const val ROUGH = '̔'
    private const val SMOOTH = '̓'
    private const val DIAERESIS = '̈'
    private const val IOTA_BELOW = 'ͅ'

    /**
     * The language [text] is most likely in, by the script most of its letters are in and then by
     * the letters only some languages have: ї є ґ Ukrainian, ў Belarusian, ђ ћ Serbian, ѓ ќ ѕ
     * Macedonian, щ and ъ without ы э ё Bulgarian; Greek with breathings or circumflexes is
     * Ancient. Braille cells are braille, German or English as [german] says. The additional
     * scripts have their own Unicode ranges. Null when no supported script is found.
     */
    fun detect(text: String, german: Boolean = false): Alphabet? {
        val d = Normalizer.normalize(text, Normalizer.Form.NFD)
        val greek = d.count { it in 'Ͱ'..'Ͽ' || it in 'ἀ'..'῿' }
        val cyr = text.count { it in 'Ѐ'..'ӿ' }
        val hebrew = text.count { it in '\u0590'..'\u05FF' || it in '\uFB1D'..'\uFB4F' }
        val arabic = text.count { it in '\u0600'..'\u06FF' || it in '\u0750'..'\u077F' || it in '\uFB50'..'\uFDFF' || it in '\uFE70'..'\uFEFF' }
        val braille = text.count(Braille::isCell)
        val hira = text.count { it in 'ぁ'..'ゟ' }
        val kata = text.count { it in 'ァ'..'ヿ' || it == 'ー' }
        val hangul = text.count { it in '가'..'힣' || it in 'ㄱ'..'ㅣ' }
        val georgian = text.count { it in 'ა'..'ჰ' }
        val armenian = text.count { it in 'Ա'..'Ֆ' || it in 'ա'..'ֆ' }
        val most = maxOf(greek, cyr, hebrew, arabic, braille, hira, kata, hangul, georgian, armenian)
        if (most == 0) return null
        if (hira == most) return Alphabet.HIRAGANA
        if (kata == most) return Alphabet.KATAKANA
        if (hangul == most) return Alphabet.HANGUL
        if (georgian == most) return Alphabet.GEORGIAN
        if (armenian == most) return Alphabet.ARMENIAN
        if (braille == most) return if (german) Alphabet.BRAILLE_DE else Alphabet.BRAILLE_EN
        if (hebrew == most) return Alphabet.HEBREW
        if (arabic == most) return Alphabet.ARABIC
        if (greek >= cyr) {
            val ancient = d.any { it == '̓' || it == ROUGH || it == '͂' || it == IOTA_BELOW } || text.any { it in "ϝϜϙϘϡϠ" }
            return if (ancient) Alphabet.ANCIENT_GREEK else Alphabet.GREEK
        }
        val t = text.lowercase()
        return when {
            t.any { it in "їєґ" } -> Alphabet.UKRAINIAN
            'ў' in t -> Alphabet.BELARUSIAN
            t.any { it in "ѓќѕ" } -> Alphabet.MACEDONIAN
            t.any { it in "ђћ" } -> Alphabet.SERBIAN
            t.any { it in "јљњџ" } -> Alphabet.SERBIAN
            'і' in t -> if (t.any { it in "ыэё" }) Alphabet.BELARUSIAN else Alphabet.UKRAINIAN
            t.any { it in "щъ" } && t.none { it in "ыэё" } -> Alphabet.BULGARIAN
            else -> Alphabet.RUSSIAN
        }
    }

    /** Letters with their marks split off, so ά is α plus an accent. */
    private fun split(text: String) = Normalizer.normalize(text, Normalizer.Form.NFD)

    /** [out] in the case of [source]: a capital stays one, and a word in capitals stays in capitals. */
    private fun cased(out: String, source: String, wordUpper: Boolean): String = when {
        out.isEmpty() || !source.first().isUpperCase() -> out
        wordUpper -> out.uppercase()
        else -> out.replaceFirstChar { it.uppercase() }
    }

    /** One letter of a word with its marks, as the transliterations below walk them. */
    private class G(val c: Char, val upper: Boolean, val marks: String)

    private fun greekLetters(text: String): List<Any> {
        // Greek letters with their combining marks; anything else as a plain Char
        val out = mutableListOf<Any>()
        for (ch in split(text)) {
            when {
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() && out.lastOrNull() is G -> {
                    val g = out.removeAt(out.size - 1) as G
                    out += G(g.c, g.upper, g.marks + ch)
                }
                ch.lowercaseChar() in 'α'..'ω' || ch.lowercaseChar() in "ϝϙϡ" -> out += G(ch.lowercaseChar(), ch.isUpperCase(), "")
                else -> out += ch
            }
        }
        return out
    }

    private val GreekVowels = "αεηιουω"
    private val Voiceless = "θκξπστφχψς"

    /**
     * Modern Greek by ELOT 743, as on Greek road signs: ου ou; αυ ευ ηυ av ev iv, or af ef if
     * before a voiceless consonant or at the end; μπ ντ b d at the start of a word, mp nt inside;
     * γγ ng, γκ g at the start, else nk; γξ nx, γχ nch.
     */
    fun modernGreek(text: String): String = buildString {
        val s = greekLetters(text)
        var i = 0
        fun g(k: Int) = s.getOrNull(k) as? G
        fun wordUpper(k: Int) = g(k)?.upper == true && (g(k + 1)?.upper == true || g(k - 1)?.upper == true)
        while (i < s.size) {
            val x = s[i]
            if (x !is G) {
                append(x)
                i++
                continue
            }
            val n = g(i + 1)
            val start = g(i - 1) == null
            val pair = if (n != null && DIAERESIS !in n.marks) "${x.c}${n.c}" else ""
            val (latin, used) = when {
                pair == "ου" -> "ou" to 2
                pair in setOf("αυ", "ευ", "ηυ") -> {
                    val after = g(i + 2)?.c
                    val f = after == null || after in Voiceless
                    ("${"aei"["αεη".indexOf(x.c)]}" + if (f) "f" else "v") to 2
                }
                pair == "μπ" -> (if (start) "b" else "mp") to 2
                pair == "ντ" -> (if (start) "d" else "nt") to 2
                pair == "γγ" -> "ng" to 2
                pair == "γκ" -> (if (start) "g" else "nk") to 2
                pair == "γξ" -> "nx" to 2
                pair == "γχ" -> "nch" to 2
                else -> (ModernGreek[x.c] ?: x.c.toString()) to 1
            }
            append(cased(latin, if (x.upper) "A" else "a", wordUpper(i)))
            i += used
        }
    }

    private val ModernGreek = mapOf(
        'α' to "a", 'β' to "v", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "i", 'θ' to "th", 'ι' to "i", 'κ' to "k", 'λ' to "l",
        'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'φ' to "f",
        'χ' to "ch", 'ψ' to "ps", 'ω' to "o",
    )

    /**
     * Ancient Greek the classical way: η ē, ω ō, φ ph, υ y but u in diphthongs (αυ au, ου ou), a
     * rough breathing an h (ῥ rh), an iota below a vowel an i; γγ ng, γκ nk; ϝ w, ϙ q, ϡ ss.
     */
    fun ancientGreek(text: String): String = buildString {
        val s = greekLetters(text)
        var i = 0
        fun g(k: Int) = s.getOrNull(k) as? G
        fun wordUpper(k: Int) = g(k)?.upper == true && (g(k + 1)?.upper == true || g(k - 1)?.upper == true)
        while (i < s.size) {
            val x = s[i]
            if (x !is G) {
                append(x)
                i++
                continue
            }
            val n = g(i + 1)
            val diphthong = n != null && n.c in "ιυ" && x.c in "αεηου" && DIAERESIS !in n.marks
            // the breathing sits on the diphthong's second vowel, but is said first
            val rough = ROUGH in x.marks || (diphthong && ROUGH in n!!.marks)
            val latin = when {
                x.c == 'ρ' && rough -> "rh"
                x.c == 'γ' && n != null && n.c in "γκξχ" -> "n"
                diphthong -> (AncientGreek[x.c] ?: "") + (if (n!!.c == 'υ') "u" else "i")
                else -> AncientGreek[x.c] ?: x.c.toString()
            } + (if (IOTA_BELOW in x.marks) "i" else "")
            val withH = if (rough && x.c != 'ρ') "h$latin" else latin
            append(cased(withH, if (x.upper) "A" else "a", wordUpper(i)))
            i += if (diphthong) 2 else 1
        }
    }

    private val AncientGreek = mapOf(
        'α' to "a", 'β' to "b", 'γ' to "g", 'δ' to "d", 'ε' to "e", 'ζ' to "z", 'η' to "ē", 'θ' to "th", 'ι' to "i", 'κ' to "k", 'λ' to "l",
        'μ' to "m", 'ν' to "n", 'ξ' to "x", 'ο' to "o", 'π' to "p", 'ρ' to "r", 'σ' to "s", 'ς' to "s", 'τ' to "t", 'υ' to "y", 'φ' to "ph",
        'χ' to "ch", 'ψ' to "ps", 'ω' to "ō", 'ϝ' to "w", 'ϙ' to "q", 'ϡ' to "ss",
    )

    /** Cyrillic letters, small, as each language writes them in Latin. Russian: English (BGN/PCGN) and German (Duden). */
    private val RussianEn = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ё' to "yo", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y",
        'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f",
        'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e", 'ю' to "yu", 'я' to "ya",
    )
    private val RussianDe = RussianEn + mapOf(
        'в' to "w", 'ё' to "jo", 'ж' to "sch", 'з' to "s", 'й' to "i", 'х' to "ch", 'ц' to "z", 'ч' to "tsch", 'ш' to "sch", 'щ' to "schtsch",
        'ю' to "ju", 'я' to "ja",
    )

    /** ISO 9:1995 (GOST 7.79-2000 system A): one Latin letter for each Cyrillic one. */
    private val RussianIso = RussianEn + mapOf(
        'ё' to "ë", 'ж' to "ž", 'й' to "j", 'х' to "h", 'ц' to "c", 'ч' to "č", 'ш' to "š", 'щ' to "ŝ", 'ъ' to "ʺ", 'ь' to "ʹ", 'э' to "è",
        'ю' to "û", 'я' to "â",
    )

    /** Russian passports since 2013 (ICAO Doc 9303): ё e, й i, ъ ie, ю iu, я ia. */
    private val RussianIcao = RussianEn + mapOf('ё' to "e", 'й' to "i", 'ъ' to "ie", 'ю' to "iu", 'я' to "ia")

    /** Ukraine's official transliteration (2010): Є Ї Й Ю Я with a y only at the start of a word. */
    private val Ukrainian = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "h", 'ґ' to "g", 'д' to "d", 'е' to "e", 'є' to "ie", 'ж' to "zh", 'з' to "z", 'и' to "y",
        'і' to "i", 'ї' to "i", 'й' to "i", 'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s",
        'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "shch", 'ь' to "", 'ю' to "iu", 'я' to "ia",
    )
    private val UkrainianStart = mapOf('є' to "ye", 'ї' to "yi", 'й' to "y", 'ю' to "yu", 'я' to "ya")

    /** Belarus' national system, as on its road signs: е ё ю я with j at the start or after a vowel, i after a consonant. */
    private val Belarusian = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "h", 'д' to "d", 'е' to "ie", 'ё' to "io", 'ж' to "ž", 'з' to "z", 'і' to "i", 'й' to "j",
        'к' to "k", 'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ў' to "ŭ",
        'ф' to "f", 'х' to "ch", 'ц' to "c", 'ч' to "č", 'ш' to "š", 'ы' to "y", 'ь' to "ʹ", 'э' to "e", 'ю' to "iu", 'я' to "ia",
    )
    private val BelarusianStart = mapOf('е' to "je", 'ё' to "jo", 'ю' to "ju", 'я' to "ja")

    /** Bulgaria's official system (2009): ъ a, щ sht. */
    private val Bulgarian = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e", 'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k",
        'л' to "l", 'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "h",
        'ц' to "ts", 'ч' to "ch", 'ш' to "sh", 'щ' to "sht", 'ъ' to "a", 'ь' to "y", 'ю' to "yu", 'я' to "ya",
    )

    /** Serbian's own Latin alphabet, letter for letter. */
    private val Serbian = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'ђ' to "đ", 'е' to "e", 'ж' to "ž", 'з' to "z", 'и' to "i", 'ј' to "j",
        'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m", 'н' to "n", 'њ' to "nj", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s", 'т' to "t",
        'ћ' to "ć", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "č", 'џ' to "dž", 'ш' to "š",
    )

    /** North Macedonia's official romanisation. */
    private val Macedonian = mapOf(
        'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'ѓ' to "gj", 'е' to "e", 'ж' to "zh", 'з' to "z", 'ѕ' to "dz", 'и' to "i",
        'ј' to "j", 'к' to "k", 'л' to "l", 'љ' to "lj", 'м' to "m", 'н' to "n", 'њ' to "nj", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s",
        'т' to "t", 'ќ' to "kj", 'у' to "u", 'ф' to "f", 'х' to "h", 'ц' to "c", 'ч' to "ch", 'џ' to "dj", 'ш' to "sh",
    )

    private const val CyrillicVowels = "аеёиіїоуўыэюяєъь"

    private fun russian(system: Romanization) = when (system) {
        Romanization.DUDEN -> RussianDe
        Romanization.BGN -> RussianEn
        Romanization.ISO9 -> RussianIso
        Romanization.ICAO -> RussianIcao
    }

    fun cyrillic(text: String, lang: Alphabet, german: Boolean, system: Romanization? = null): String = buildString {
        val ru = system ?: if (german) Romanization.DUDEN else Romanization.BGN
        val map = when (lang) {
            Alphabet.UKRAINIAN -> Ukrainian
            Alphabet.BELARUSIAN -> Belarusian
            Alphabet.BULGARIAN -> Bulgarian
            Alphabet.SERBIAN -> Serbian
            Alphabet.MACEDONIAN -> Macedonian
            else -> russian(ru)
        }
        text.forEachIndexed { i, c ->
            val lc = c.lowercaseChar()
            val base = map[lc]
            if (base == null) {
                append(c)
                return@forEachIndexed
            }
            val prev = text.getOrNull(i - 1)?.lowercaseChar()
            val start = prev == null || !prev.isLetter()
            val latin = when (lang) {
                Alphabet.UKRAINIAN -> if (start) UkrainianStart[lc] ?: base else base
                Alphabet.BELARUSIAN -> if (start || prev in CyrillicVowels) BelarusianStart[lc] ?: base else base
                // Russian е is ye / je at the start of a word and after a vowel
                // Duden writes ё as o after ж ч ш щ: Chruschtschow, Gorbatschow
                // (е as ye / je: Duden and BGN/PCGN only; ISO 9 and passports keep e)
                Alphabet.RUSSIAN -> if (lc == 'ё' && ru == Romanization.DUDEN && prev != null && prev in "жчшщ") "o"
                else if (lc == 'е' && (start || prev in CyrillicVowels) && ru in setOf(Romanization.DUDEN, Romanization.BGN)) {
                    if (ru == Romanization.DUDEN) "je" else "ye"
                } else base
                else -> base
            }
            val wordUpper = c.isUpperCase() && (text.getOrNull(i + 1)?.isUpperCase() == true || text.getOrNull(i - 1)?.isUpperCase() == true)
            append(cased(latin, c.toString(), wordUpper))
        }
    }

    /** Tiles whose letter reads several ways, or differently on its own than in a word. */
    fun tileLatin(a: Alphabet, letter: String, german: Boolean): String? = when (a) {
        Alphabet.HEBREW -> mapOf("ב" to "b, v", "ו" to "v, o, u", "י" to "y, i", "כ" to "k, kh", "פ" to "p, f", "ש" to "sh, s", "ה" to "h")[letter]
        Alphabet.ARABIC -> mapOf("ا" to "ā", "و" to "w, ū", "ي" to "y, ī")[letter]
        else -> null
    }

    /** Hebrew's five letters with a form of their own at a word's end, and back. */
    val HebrewFinal = mapOf('כ' to 'ך', 'מ' to 'ם', 'נ' to 'ן', 'פ' to 'ף', 'צ' to 'ץ')
    val HebrewInner = HebrewFinal.entries.associate { (k, v) -> v to k }

    private const val DAGESH = '\u05BC'
    private const val SHVA = '\u05B0'
    private const val PATAH = '\u05B7'
    private const val HOLAM = '\u05B9'
    private const val HOLAM_VAV = '\u05BA'
    private const val SIN_DOT = '\u05C2'
    private const val GERESH = '\u05F3'

    /** The vowel points, as the simplified rules read them. */
    private val HebrewPoints = mapOf(
        '\u05B1' to "e", '\u05B2' to "a", '\u05B3' to "o", '\u05B4' to "i", '\u05B5' to "e", '\u05B6' to "e", PATAH to "a",
        '\u05B8' to "a", HOLAM to "o", HOLAM_VAV to "o", '\u05BB' to "u", '\u05C7' to "o",
    )

    private val HebrewConsonants = mapOf(
        'א' to "", 'ב' to "v", 'ג' to "g", 'ד' to "d", 'ה' to "h", 'ו' to "v", 'ז' to "z", 'ח' to "h", 'ט' to "t", 'י' to "y",
        'כ' to "kh", 'ך' to "kh", 'ל' to "l", 'מ' to "m", 'ם' to "m", 'נ' to "n", 'ן' to "n", 'ס' to "s", 'ע' to "", 'פ' to "f", 'ף' to "f",
        'צ' to "ts", 'ץ' to "ts", 'ק' to "k", 'ר' to "r", 'ש' to "sh", 'ת' to "t",
    )

    /** ב כ פ with a dagesh, or at a word's start: b k p. */
    private val HebrewHard = mapOf('ב' to "b", 'כ' to "k", 'פ' to "p")

    /** With a geresh, for the sounds Hebrew borrowed: ג׳ j, ז׳ zh, צ׳ ch. */
    private val HebrewGeresh = mapOf('ג' to "j", 'ז' to "zh", 'צ' to "ch", 'ץ' to "ch")

    /** Hebrew letters with their points (and a geresh); anything else as a plain Char, a maqaf as a hyphen. */
    private fun hebrewLetters(text: String): List<Any> {
        val out = mutableListOf<Any>()
        for (ch in Normalizer.normalize(text, Normalizer.Form.NFD)) {
            val last = out.lastOrNull() as? G
            when {
                ch in 'א'..'ת' -> out += G(ch, false, "")
                last != null && (Character.getType(ch) == Character.NON_SPACING_MARK.toInt() || (ch == GERESH || ch == '\'') && last.c in HebrewGeresh) ->
                    out[out.size - 1] = G(last.c, false, last.marks + ch)
                ch == '־' -> out += '-'
                else -> out += ch
            }
        }
        return out
    }

    /**
     * Hebrew by the Academy of the Hebrew Language's simplified rules (2006), as on Israel's road
     * signs: ח h, כ kh, צ ts; ב כ פ b k p with a dagesh, else v kh f; ג׳ ז׳ צ׳ j zh ch; א and ע
     * unwritten. With vowel points every vowel is read (a shva only at a word's start). Without
     * them only the letters that stand for vowels are: ו o (v at a word's start or doubled), י i (y
     * at the start, before a vowel letter or doubled), ה at the end a, and an א or ע starting a
     * word an a; ב כ פ are then b k p at a word's start.
     */
    fun hebrew(text: String): String = buildString {
        val s = hebrewLetters(text)
        val pointed = s.any { it is G && it.marks.any { m -> m in HebrewPoints || m == SHVA || m == DAGESH } }
        fun g(k: Int) = s.getOrNull(k) as? G
        var i = 0
        while (i < s.size) {
            val x = s[i]
            if (x !is G) {
                append(x)
                i++
                continue
            }
            val start = g(i - 1) == null
            val end = g(i + 1) == null
            val m = x.marks
            val vowel = m.firstNotNullOfOrNull { HebrewPoints[it] } ?: if (SHVA in m && start) "e" else ""
            val dagesh = DAGESH in m
            val consonant = when {
                GERESH in m || '\'' in m -> HebrewGeresh.getValue(x.c)
                x.c == 'ש' && SIN_DOT in m -> "s"
                x.c in HebrewHard && (if (pointed) dagesh else start) -> HebrewHard.getValue(x.c)
                else -> HebrewConsonants[x.c].orEmpty()
            }
            var used = 1
            val latin = if (pointed) {
                val before = g(i - 1)?.marks?.firstNotNullOfOrNull { HebrewPoints[it] }
                when {
                    // ו with a holam, or a dagesh and no vowel, is itself the vowel: o, u
                    x.c == 'ו' && (HOLAM in m || HOLAM_VAV in m) && m.count { it in HebrewPoints } == 1 -> "o"
                    x.c == 'ו' && dagesh && vowel.isEmpty() -> "u"
                    // י with nothing of its own after an i or e only lengthens it
                    x.c == 'י' && vowel.isEmpty() && !dagesh && before in setOf("i", "e") -> ""
                    // a last ה without a mappiq is silent
                    x.c == 'ה' && end && !dagesh && vowel.isEmpty() -> ""
                    // a patah under a last ח ע ה is said before it: ruah
                    x.c in "חעה" && end && PATAH in m -> "a$consonant"
                    else -> consonant + vowel
                }
            } else {
                val next = g(i + 1)?.c
                when (x.c) {
                    'א', 'ע' -> if (start && !end && next != 'ו' && next != 'י') "a" else if (end && !start) "a" else ""
                    'ו' -> if (start) "v" else if (next == 'ו') { used = 2; "v" } else "o"
                    'י' -> when {
                        start -> "y"
                        next == 'י' -> { used = 2; "y" }
                        end -> "i"
                        next == 'ו' || next == 'א' -> "y"
                        else -> "i"
                    }
                    'ה' -> if (end && !start) "a" else "h"
                    else -> consonant
                }
            }
            append(latin)
            i += used
        }
    }

    private val ArabicEn = mapOf(
        'ء' to "ʾ", 'أ' to "ʾ", 'إ' to "ʾ", 'ؤ' to "ʾ", 'ئ' to "ʾ", 'آ' to "ʾā", 'ا' to "ā", 'ى' to "ā", 'ب' to "b", 'ت' to "t", 'ث' to "th",
        'ج' to "j", 'ح' to "ḥ", 'خ' to "kh", 'د' to "d", 'ذ' to "dh", 'ر' to "r", 'ز' to "z", 'س' to "s", 'ش' to "sh", 'ص' to "ṣ", 'ض' to "ḍ",
        'ط' to "ṭ", 'ظ' to "ẓ", 'ع' to "ʿ", 'غ' to "gh", 'ف' to "f", 'ق' to "q", 'ك' to "k", 'ل' to "l", 'م' to "m", 'ن' to "n", 'ه' to "h",
        'و' to "w", 'ي' to "y", 'ة' to "ah",
        // Persian and Urdu letters, as Arabic text borrows them
        'پ' to "p", 'چ' to "ch", 'ژ' to "zh", 'گ' to "g",
    )
    private val ArabicDe = ArabicEn + mapOf('ث' to "ṯ", 'ج' to "ǧ", 'خ' to "ḫ", 'ذ' to "ḏ", 'ش' to "š", 'غ' to "ġ", 'ة' to "a", 'چ' to "č", 'ژ' to "ž")

    private const val SUKUN = '\u0652'
    private const val SHADDA = '\u0651'

    /** The short vowels and the endings in -n (tanwin), when the text marks them. */
    private val Harakat = mapOf('\u064E' to "a", '\u0650' to "i", '\u064F' to "u", '\u064B' to "an", '\u064C' to "un", '\u064D' to "in", '\u0670' to "ā")

    /** Arabic letters with their marks, its punctuation and digits as Latin ones; anything else as a plain Char. */
    private fun arabicLetters(text: String): List<Any> {
        val out = mutableListOf<Any>()
        // NFKC joins presentation forms (ﻻ) back into letters; Persian ی and ک are Arabic's ي and ك
        for (ch in Normalizer.normalize(text, Normalizer.Form.NFKC).replace('ی', 'ي').replace('ک', 'ك')) {
            val last = out.lastOrNull() as? G
            when {
                ch in 'ء'..'ي' && ch != 'ـ' || ch in "پچژگ" -> out += G(ch, false, "")
                Character.getType(ch) == Character.NON_SPACING_MARK.toInt() && last != null -> out[out.size - 1] = G(last.c, false, last.marks + ch)
                ch == 'ـ' -> {}
                ch in '٠'..'٩' -> out += '0' + (ch - '٠')
                ch in '۰'..'۹' -> out += '0' + (ch - '۰')
                else -> out += when (ch) { '،' -> ','; '؛' -> ';'; '؟' -> '?'; else -> ch }
            }
        }
        return out
    }

    /**
     * Arabic the way scholars write it: ALA-LC in English, DIN 31635 in German (ث ṯ, ج ǧ, خ ḫ, ش š).
     * The article is al- whatever letter follows, a hamza starting a word unwritten, ا ى ā; و and ي
     * are ū and ī between consonants, w and y at a word's start, after ا, or after an a (aw, ay).
     * Short vowels only show where the text marks them, a shadda doubles its letter.
     */
    fun arabic(text: String, german: Boolean): String = buildString {
        val map = if (german) ArabicDe else ArabicEn
        val s = arabicLetters(text)
        fun g(k: Int) = s.getOrNull(k) as? G
        var i = 0
        var afterArticle = false
        while (i < s.size) {
            val x = s[i]
            if (x !is G) {
                append(x)
                i++
                continue
            }
            val start = g(i - 1) == null
            val end = g(i + 1) == null
            if (start && x.c == 'ا' && g(i + 1)?.c == 'ل' && g(i + 2) != null) {
                append("al-")
                i += 2
                afterArticle = true
                continue
            }
            // the shadda on a word's first letter after the article is the article's l said as that letter
            val doubled = SHADDA in x.marks && !afterArticle
            afterArticle = false
            val m = x.marks
            val vowel = m.firstNotNullOfOrNull { Harakat[it] }.orEmpty()
            val before = g(i - 1)?.marks?.firstNotNullOfOrNull { Harakat[it] }
            val letter = map[x.c] ?: x.c.toString()
            val consonant = if (doubled) letter + letter else letter
            append(
                when (x.c) {
                    'ا' -> when {
                        start -> vowel.ifEmpty { "a" }
                        // the alif after an -an only carries it
                        before == "an" -> ""
                        else -> "ā"
                    }
                    'أ', 'إ', 'آ' -> if (!start) consonant + vowel else if (x.c == 'آ') "ā" else vowel.ifEmpty { if (x.c == 'إ') "i" else "a" }
                    'و', 'ي' -> when {
                        vowel.isNotEmpty() || SUKUN in m || doubled || start || g(i - 1)?.c == 'ا' || before == "a" -> consonant + vowel
                        else -> if (x.c == 'و') "ū" else "ī"
                    }
                    'ة' -> if (vowel.isNotEmpty()) "t$vowel" else letter
                    'ء' -> if (start) vowel else consonant + vowel
                    else -> consonant + vowel
                },
            )
            i++
        }
    }.replace("aā", "ā").replace("iī", "ī").replace("uū", "ū")

    // Back from Latin letters: the longest Latin spelling that matches wins, a language's rules
    // can turn one down (SKIP) or pick another letter by where it stands.

    private const val SKIP = "\u0000"

    /** A rule: for a Latin spelling, at a word's [start], after the letter [prev] (as written so far), before [next]. */
    private fun interface Rule {
        fun pick(latin: String, start: Boolean, prev: Char?, next: Char?): String?
    }

    /** The Latin spellings of [map], each to the first letter that has it, plus [extra]; longest first. */
    private fun reverse(map: Map<Char, String>, extra: Map<String, String> = emptyMap()): List<Pair<String, String>> {
        val out = LinkedHashMap<String, String>()
        map.forEach { (c, l) -> if (l.isNotEmpty() && l !in out) out[l] = c.toString() }
        out += extra
        return out.toList().sortedByDescending { it.first.length }
    }

    private fun spell(text: String, pairs: List<Pair<String, String>>, rule: Rule = Rule { _, _, _, _ -> null }): String = buildString {
        val t = Normalizer.normalize(text, Normalizer.Form.NFC)
        var i = 0
        while (i < t.length) {
            val start = i == 0 || !t[i - 1].isLetter()
            val prev = lastOrNull()?.lowercaseChar()?.takeIf { !start }
            var hit: Pair<String, String>? = null
            for ((latin, letter) in pairs) {
                if (!t.regionMatches(i, latin, 0, latin.length, ignoreCase = true)) continue
                val r = rule.pick(latin, start, prev, t.getOrNull(i + latin.length)?.lowercaseChar())
                if (r == SKIP) continue
                hit = latin to (r ?: letter)
                break
            }
            if (hit == null) {
                append(t[i++])
                continue
            }
            val src = t.substring(i, i + hit.first.length)
            val up = src.first().isUpperCase()
            val wordUpper = up && (src.length > 1 && src.all { it.isUpperCase() } || t.getOrNull(i + src.length)?.isUpperCase() == true || t.getOrNull(i - 1)?.isUpperCase() == true)
            append(cased(hit.second, src, wordUpper))
            i += src.length
        }
    }

    /** σ at a word's end as ς. */
    private fun finalSigma(text: String) = text.replace(Regex("σ(?![\\p{L}\\p{M}])"), "ς")

    private val ModernGreekBack = listOf(
        "nch" to "γχ", "ou" to "ου", "mp" to "μπ", "nt" to "ντ", "ng" to "γγ", "nk" to "γκ", "nx" to "γξ", "th" to "θ", "ch" to "χ",
        "ps" to "ψ", "ks" to "ξ", "b" to "μπ", "u" to "ου", "i" to "ι", "x" to "ξ", "w" to "ω", "c" to "κ", "h" to "χ",
    ) + reverse(ModernGreek)

    /** Upper and small h at a word's start: a rough breathing for the vowel after it. */
    private const val H_UP = '\u0002'
    private const val H = '\u0001'

    private val AncientGreekBack = listOf(
        "nch" to "γχ", "ng" to "γγ", "nk" to "γκ", "nx" to "γξ", "kh" to "χ", "rh" to "ρ", "ê" to "η", "ô" to "ω", "u" to "υ", "c" to "κ",
    ) + reverse(AncientGreek)

    /** Ancient Greek's breathings: rough for an h (and on every ρ that starts a word), else smooth; on a diphthong's second vowel. */
    private fun breathings(text: String): String = buildString {
        var i = 0
        while (i < text.length) {
            val c = text[i]
            val start = i == 0 || !text[i - 1].isLetter()
            val h = c == H || c == H_UP
            val at = if (h) i + 1 else i
            val v = text.getOrNull(at)?.lowercaseChar()
            if (!start && !h || v == null || (v !in GreekVowels && v != 'ρ')) {
                if (!h) append(c)
                i++
                continue
            }
            val n = text.getOrNull(at + 1)?.lowercaseChar()
            val diphthong = v in "αεηου" && n != null && n in "ιυ"
            val mark = if (h || v == 'ρ') ROUGH else SMOOTH
            val first = text[at].let { if (c == H_UP) it.uppercaseChar() else it }
            if (diphthong) append(first).append(text[at + 1]).append(mark) else append(first).append(mark)
            i = at + if (diphthong) 2 else 1
        }
    }

    private val RussianEnBack = reverse(RussianEn, mapOf("ye" to "е"))
    private val RussianDeBack = reverse(RussianDe, mapOf("je" to "е", "sch" to "ш", "s" to "с", "v" to "в", "j" to "й", "y" to "ы"))
    private val RussianIsoBack = reverse(RussianIso, mapOf("'" to "ь", "\"" to "ъ"))
    // ie is и plus е far more often than ъ
    private val RussianIcaoBack = reverse(RussianIcao.filterKeys { it != 'ъ' })
    private val UkrainianBack = reverse(Ukrainian, UkrainianStart.entries.filter { it.value != "y" }.associate { it.value to it.key.toString() })
    private val BelarusianBack = reverse(Belarusian, BelarusianStart.entries.associate { it.value to it.key.toString() } + mapOf("'" to "ь", "g" to "г"))
    private val BulgarianBack = reverse(Bulgarian)
    private val SerbianBack = reverse(Serbian)
    private val MacedonianBack = reverse(Macedonian)

    private fun hebrewFinals(text: String) = Regex("[כמנפצ](?![\\p{L}\\p{M}])").replace(text) { HebrewFinal.getValue(it.value[0]).toString() }

    private val HebrewBack = listOf(
        "sh" to "ש", "ts" to "צ", "tz" to "צ", "kh" to "כ", "ch" to "ח", "zh" to "ז׳", "j" to "ג׳", "b" to "ב", "v" to "ב", "g" to "ג",
        "d" to "ד", "h" to "ה", "z" to "ז", "t" to "ת", "y" to "י", "k" to "כ", "c" to "כ", "q" to "ק", "l" to "ל", "m" to "מ", "n" to "נ",
        "s" to "ס", "p" to "פ", "f" to "פ", "r" to "ר", "w" to "ו", "x" to "קס",
        "a" to "", "e" to "", "i" to "י", "o" to "ו", "u" to "ו",
    )

    /** Both systems' spellings and the plain ones people type (aa, ee, ou); short vowels go unwritten. */
    private val ArabicBack = (
        listOf(
            "al-" to "ال", "el-" to "ال", "ah" to "ة", "aa" to "ا", "ee" to "ي", "ii" to "ي", "oo" to "و", "uu" to "و", "ou" to "و",
            "g" to "ج", "v" to "ف", "p" to "ب", "c" to "ك", "x" to "كس",
        ) +
            reverse(
                ArabicEn.filterKeys { it !in "ءاةپچژگ" },
                mapOf("'" to "ء", "ʾ" to "ء", "ā" to "ا", "ī" to "ي", "ū" to "و", "h" to "ح", "a" to "", "e" to "", "i" to "", "o" to "", "u" to ""),
            ) +
            reverse(ArabicDe.filterKeys { it in "ثجخذشغ" })
        ).sortedByDescending { it.first.length }

    /** Duden's or BGN/PCGN's Latin back in Russian letters. */
    private fun russianBack(text: String, german: Boolean) = spell(text, if (german) RussianDeBack else RussianEnBack) { latin, start, prev, _ ->
        when {
            // ye / je is е; a plain e at a word's start is э
            latin == "e" && start -> "э"
            // y after a consonant is ы, else й
            latin == "y" && !german -> if (prev != null && prev !in CyrillicVowels) "ы" else "й"
            else -> null
        }
    }

    fun fromLatin(text: String, lang: Alphabet, german: Boolean, system: Romanization? = null): String = when (lang) {
        Alphabet.HIRAGANA -> MoreScripts.kanaFromLatin(text, false)
        Alphabet.KATAKANA -> MoreScripts.kanaFromLatin(text, true)
        Alphabet.HANGUL -> MoreScripts.hangulFromLatin(text)
        Alphabet.GEORGIAN -> MoreScripts.letterFromLatin(text, false)
        Alphabet.ARMENIAN -> MoreScripts.letterFromLatin(text, true)
        Alphabet.BRAILLE_DE -> Braille.fromLatin(text, german = true)
        Alphabet.BRAILLE_EN -> Braille.fromLatin(text, german = false)
        Alphabet.GREEK -> finalSigma(spell(text, ModernGreekBack))
        Alphabet.ANCIENT_GREEK -> {
            // an h before a vowel at a word's start is the breathing; elsewhere it stays as typed
            val marked = Regex("(?<![\\p{L}\\p{M}])([hH])(?=[aeiouyēōêôAEIOUYĒŌÊÔ])").replace(Normalizer.normalize(text, Normalizer.Form.NFC)) {
                if (it.value == "H") "$H_UP" else "$H"
            }
            Normalizer.normalize(finalSigma(breathings(spell(marked, AncientGreekBack))), Normalizer.Form.NFC)
        }
        Alphabet.RUSSIAN -> when (system ?: if (german) Romanization.DUDEN else Romanization.BGN) {
            Romanization.ISO9 -> spell(text, RussianIsoBack)
            Romanization.ICAO -> spell(text, RussianIcaoBack)
            else -> russianBack(text, german = system == Romanization.DUDEN || system == null && german)
        }
        Alphabet.UKRAINIAN -> spell(text, UkrainianBack) { latin, start, prev, next ->
            when {
                latin.length == 2 && latin[0] == 'y' && !start -> SKIP
                latin == "y" && start && next != null && next in "aeiou" -> "й"
                // ї after a vowel: Україна, Київ
                latin == "i" && prev != null && prev in CyrillicVowels -> "ї"
                else -> null
            }
        }
        Alphabet.BELARUSIAN -> spell(text, BelarusianBack)
        Alphabet.BULGARIAN -> spell(text, BulgarianBack)
        Alphabet.SERBIAN -> spell(text, SerbianBack)
        Alphabet.MACEDONIAN -> spell(text, MacedonianBack)
        Alphabet.HEBREW -> hebrewFinals(
            spell(text, HebrewBack) { latin, start, prev, next ->
                val end = next == null || !next.isLetter()
                when (latin) {
                    // a vowel starting a word is written with an א, a last a or e with a ה
                    "a", "e" -> if (start) "א" else if (end) "ה" else null
                    "i" -> if (start) "אי" else if (prev == 'י') "" else null
                    "o", "u" -> if (start) "או" else null
                    // a v starting a word is a ו
                    "v" -> if (start) "ו" else null
                    else -> null
                }
            },
        )
        Alphabet.ARABIC -> {
            // with long vowels or dotted letters it is a scholar's spelling: there h is ه, a last -ah ة
            val scholarly = text.any { it in "āīūḥṣḍṭẓʿʾṯǧḫḏšġĀĪŪḤṢḌṬẒṮǦḪḎŠĠ" }
            val out = spell(text, ArabicBack) { latin, start, _, next ->
                val end = next == null || !next.isLetter()
                when {
                    latin == "al-" || latin == "el-" -> if (start) null else SKIP
                    latin == "ah" -> if (scholarly && end) null else SKIP
                    // a short vowel starting a word sits on an alif; at the end a is ة, i ي, u و
                    latin in setOf("a", "e", "i", "o", "u") -> if (start) "ا" else if (!end) null else when (latin) { "a" -> "ة"; "i", "e" -> "ي"; else -> "و" }
                    // a plain h is ح, but ه at a word's end (Allah) and in a scholar's spelling
                    latin == "h" && (end || scholarly) -> "ه"
                    else -> null
                }
            }
            // a doubled letter is written once (its shadda unwritten); لل stays, as in الله
            Regex("([ء-كم-ي])\\1").replace(out, "$1")
        }
    }
}
