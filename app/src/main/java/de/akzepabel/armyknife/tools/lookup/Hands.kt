package de.akzepabel.armyknife.tools.lookup

import java.util.Locale

/** Fingerspelling signs are pictures, so keep the Latin input and segment only for display. */
object Hands {
    private val letters = ('A'..'Z').map(Char::toString)
    val dgsLetters: List<String> = letters + listOf("Ä", "Ö", "Ü", "ß", "SCH")
    val aslLetters: List<String> = letters

    fun tokens(text: String, dgs: Boolean): List<String> = buildList {
        var i = 0
        while (i < text.length) {
            val rest = text.substring(i)
            val sign = when {
                dgs && rest.startsWith("sch", ignoreCase = true) -> "SCH"
                rest[0].toString().uppercase(Locale.ROOT) in letters -> rest[0].toString().uppercase(Locale.ROOT)
                dgs && rest[0] in "ÄäÖöÜüẞß" -> if (rest[0] == 'ẞ' || rest[0] == 'ß') "ß" else rest[0].toString().uppercase(Locale.ROOT)
                else -> null
            }
            add(sign ?: rest[0].toString())
            i += if (sign == "SCH") 3 else 1
        }
    }

    fun drawableName(letter: String, dgs: Boolean): String? {
        if (letter !in (if (dgs) dgsLetters else aslLetters)) return null
        val suffix = when (letter) { "Ä" -> "ae"; "Ö" -> "oe"; "Ü" -> "ue"; "ß" -> "ss"; else -> letter.lowercase(Locale.ROOT) }
        return "hand_${if (dgs) "dgs" else "asl"}_$suffix"
    }

    /** Validate the source manifest's columns, used for the build's source audit. */
    fun parseSources(lines: Sequence<String>): List<Pair<String, String>> = lines.drop(1).filter { it.isNotBlank() }.map { line ->
        val fields = line.split('\t')
        require(fields.size == 8 && fields[3].isNotBlank() && fields[4] == "Public domain" && fields[5].toLongOrNull() != null && fields[6].length == 40)
        fields[0] to fields[1]
    }.toList()
}
