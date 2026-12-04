package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.fold

/** The classes German Wikipedia's list gives additives, by the letter data/lookup/build_enumbers.py writes. */
enum class AdditiveClass(val letter: Char, @param:StringRes val label: Int) {
    ANTIOXIDANT('a', R.string.additive_antioxidant),
    RAISING('b', R.string.additive_raising),
    BLEACH('l', R.string.additive_bleach),
    EMULSIFIER('e', R.string.additive_emulsifier),
    COLOUR('f', R.string.additive_colour),
    COLOUR_STABILISER('n', R.string.additive_colour_stabiliser),
    FIRMING('t', R.string.additive_firming),
    HUMECTANT('h', R.string.additive_humectant),
    BULKING('u', R.string.additive_bulking),
    GELLING('g', R.string.additive_gelling),
    FLAVOUR('v', R.string.additive_flavour),
    SEQUESTRANT('k', R.string.additive_sequestrant),
    PRESERVATIVE('o', R.string.additive_preservative),
    FLOUR('m', R.string.additive_flour),
    PACKAGING_GAS('p', R.string.additive_packaging_gas),
    ACID('s', R.string.additive_acid),
    ACIDITY('r', R.string.additive_acidity),
    FOAMING('c', R.string.additive_foaming),
    ANTIFOAM('x', R.string.additive_antifoam),
    MELTING_SALT('z', R.string.additive_melting_salt),
    STABILISER('y', R.string.additive_stabiliser),
    SWEETENER('w', R.string.additive_sweetener),
    PROPELLANT('d', R.string.additive_propellant),
    CARRIER('i', R.string.additive_carrier),
    ANTICAKING('j', R.string.additive_anticaking),
    GLAZING('q', R.string.additive_glazing),
    THICKENER('V', R.string.additive_thickener),
    MINERAL('M', R.string.additive_mineral),
    VITAMIN('W', R.string.additive_vitamin);

    companion object {
        private val byLetter = entries.associateBy { it.letter }
        fun of(letter: Char) = byLetter[letter]
    }
}

/**
 * A food additive. Numbers and names as in the EU's Union list (Regulation 1333/2008, Annex II Part B), or for what isn't on
 * it German Wikipedia's "Liste der Lebensmittelzusatzstoffe" (CC BY-SA 4.0) and English Wikipedia's "E number". [adi] and
 * [note] are the German article's own words. [struck]: not usable in food, because it's off the list or [footnoteDe] says so
 * in the regulation's words. [otherNames] are the articles' names, for searching.
 */
data class ENumber(
    val code: String,
    val nameDe: String,
    val nameEn: String,
    val classes: List<AdditiveClass>,
    val adi: String,
    val note: String,
    val struck: Boolean,
    val footnoteDe: String = "",
    val footnoteEn: String = "",
    val otherNames: String = "",
) {
    fun name(german: Boolean) = if (german || nameEn.isEmpty()) nameDe else nameEn
    fun footnote(german: Boolean) = if (german) footnoteDe else footnoteEn

    /** "E 330" and "e330" alike. */
    val key: String = code.replace(" ", "").lowercase()
}

class ENumberIndex(val all: List<ENumber>) {
    private val byKey = all.associateBy { it.key }

    /** Exactly this number: "E 330", "e330". */
    fun find(query: String): ENumber? = if (looksLikeCode(query)) byKey[normal(query)] else null

    /**
     * By number ("330", "E 33"), by name in either language, or by class ([classNames] the labels the
     * app shows, so "Süßungsmittel" lists the sweeteners).
     */
    fun search(query: String, classNames: (AdditiveClass) -> String): List<ENumber> {
        val f = fold(query.trim()).replace(" ", "")
        if (f.isEmpty()) return all
        val number = f.removePrefix("e").takeIf { it.isNotEmpty() && it[0].isDigit() }
        if (number != null) return all.filter { it.key.removePrefix("e").startsWith(number) }
        return all.filter { e ->
            fold(e.nameDe).replace(" ", "").contains(f) || fold(e.nameEn).replace(" ", "").contains(f) ||
                fold(e.otherNames).replace(" ", "").contains(f) ||
                e.classes.any { fold(classNames(it)).replace(" ", "").contains(f) }
        }
    }

    companion object {
        private val CODE = Regex("^[eE]\\s?\\d{3,4}\\s?[a-z]?(\\([iv]+\\))?$")
        fun looksLikeCode(query: String) = CODE.matches(query.trim())
        private fun normal(query: String) = query.trim().replace(" ", "").lowercase()

        fun parse(lines: Sequence<String>) = ENumberIndex(
            lines.filter { it.isNotBlank() }.map { it.split('\t') }.map { c ->
                ENumber(
                    c[0], c[1], c[2],
                    c[3].split(',').filter { it.isNotEmpty() }.mapNotNull { AdditiveClass.of(it[0]) },
                    c[4], c[5].replace("\\n", "\n"), c[6] == "1", c[7], c[8], c[9],
                )
            }.toList(),
        )

        @Volatile private var cached: ENumberIndex? = null

        fun get(context: Context): ENumberIndex = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/enumbers.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
