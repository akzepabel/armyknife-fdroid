package de.akzepabel.armyknife.tools.lookup

/** One spelled character: what to say for it. A space has an empty [word]. */
data class Spelled(val letter: String, val word: String)

/**
 * Spelling alphabets: DIN 5009 as revised in 2022 (city names), the older DIN names everyone in
 * Germany still knows (Anton, Berta, …) and NATO/ICAO.
 */
enum class SpellingAlphabet(
    private val words: List<String>,
    private val digits: List<String>,
    /** Extra letters, and for the classic one the groups Ch and Sch, read as one. */
    private val extra: Map<String, String>,
) {
    DIN_CITIES(
        "Aachen Berlin Chemnitz Düsseldorf Essen Frankfurt Goslar Hamburg Ingelheim Jena Köln Leipzig München Nürnberg Offenbach Potsdam Quickborn Rostock Salzwedel Tübingen Unna Völklingen Wuppertal Xanten Ypsilon Zwickau".split(' '),
        GermanDigits,
        mapOf("Ä" to "Umlaut Aachen", "Ö" to "Umlaut Offenbach", "Ü" to "Umlaut Unna", "ß" to "Eszett"),
    ),
    DIN_CLASSIC(
        "Anton Berta Cäsar Dora Emil Friedrich Gustav Heinrich Ida Julius Kaufmann Ludwig Martha Nordpol Otto Paula Quelle Richard Samuel Theodor Ulrich Viktor Wilhelm Xanthippe Ypsilon Zacharias".split(' '),
        GermanDigits,
        mapOf("Ä" to "Ärger", "Ö" to "Ökonom", "Ü" to "Übermut", "ß" to "Eszett", "Ch" to "Charlotte", "Sch" to "Schule"),
    ),
    NATO(
        "Alfa Bravo Charlie Delta Echo Foxtrot Golf Hotel India Juliett Kilo Lima Mike November Oscar Papa Quebec Romeo Sierra Tango Uniform Victor Whiskey X-ray Yankee Zulu".split(' '),
        "Zero One Two Three Four Five Six Seven Eight Niner".split(' '),
        mapOf("Ä" to "Alfa Echo", "Ö" to "Oscar Echo", "Ü" to "Uniform Echo", "ß" to "Sierra Sierra"),
    );

    /** A–Z, then the extra letters (and groups). */
    val table: List<Spelled>
        get() = words.mapIndexed { i, w -> Spelled(('A' + i).toString(), w) } + extra.map { (k, v) -> Spelled(k, v) }

    /**
     * [text] letter by letter, in upper case; Sch and Ch as one where the alphabet has them.
     * Characters without a word keep an empty one, so the reader still sees them.
     */
    fun spell(text: String): List<Spelled> {
        val out = mutableListOf<Spelled>()
        var i = 0
        while (i < text.length) {
            val group = listOf("Sch", "Ch").firstOrNull { text.regionMatches(i, it, 0, it.length, ignoreCase = true) && it in extra }
            if (group != null) {
                out += Spelled(group, extra.getValue(group))
                i += group.length
                continue
            }
            val c = text[i]
            out += when {
                c == 'ß' || c == 'ẞ' -> Spelled("ß", extra.getValue("ß"))
                c.isWhitespace() -> Spelled(" ", "")
                c in '0'..'9' -> Spelled(c.toString(), digits[c - '0'])
                else -> {
                    val up = c.uppercase()
                    when {
                        up.length == 1 && up[0] in 'A'..'Z' -> Spelled(up, words[up[0] - 'A'])
                        up in extra -> Spelled(up, extra.getValue(up))
                        else -> Spelled(c.toString(), "")
                    }
                }
            }
            i++
        }
        return out
    }
}

private val GermanDigits = "Null Eins Zwo Drei Vier Fünf Sechs Sieben Acht Neun".split(' ')
