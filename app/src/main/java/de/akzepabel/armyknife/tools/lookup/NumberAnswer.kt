package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import android.content.res.Resources
import de.akzepabel.armyknife.R
import java.util.Locale

/** Home search's answer to a number that is one of ours: an IBAN, a held BIC, an ISBN or an E number. */
internal class NumberAnswerText(val section: LookupSection, val kind: String, val big: String, val small: String)

/**
 * Only what is unmistakably such a number. An IBAN or an ISBN-13 answers even with a wrong check digit, which is what
 * someone pasting one wants to know. A bare ten-digit number stays out (it could be a phone number): an ISBN-10 needs
 * its hyphens or an X.
 */
internal fun numberAnswer(q: String, context: Context, res: Resources, locale: Locale): NumberAnswerText? {
    val german = locale.language == "de"
    ENumberIndex.get(context).find(q)?.let { e ->
        val classes = e.classes.joinToString(" · ") { res.getString(it.label) }
        return NumberAnswerText(LookupSection.ENUMBERS, res.getString(R.string.lookup_enumbers), e.code, listOf(e.name(german), classes).filter { it.isNotEmpty() }.joinToString(" · "))
    }
    val n = Iban.normal(q)
    if (Iban.looksLike(n) && q.length >= 15) {
        IbanFormats.get(context)[n.take(2)]?.let { format ->
            if (n.length != format.length) return@let
            val r = Iban.read(n, format, BankIndex.get(context))
            val check = if (r.ok) res.getString(R.string.banks_check_ok) else res.getString(R.string.banks_check_bad, r.computed, r.checkDigits)
            return NumberAnswerText(LookupSection.BANKS, "IBAN", r.bank?.name ?: r.grouped, listOfNotNull(check, r.bank?.bic).joinToString(" · "))
        }
    }
    if (Bic.looksLike(n)) {
        BankIndex.get(context).byBic(n).firstOrNull()?.let { b ->
            return NumberAnswerText(LookupSection.BANKS, "BIC", b.name, b.town)
        }
    }
    val digits = Isbns.normal(q)
    val isbnShaped = q.all { it.isDigit() || it == '-' || it == ' ' || it == 'x' || it == 'X' } && when (digits.length) {
        13 -> digits.startsWith("978") || digits.startsWith("979")
        10 -> q.contains('-') || digits.last() == 'X'
        else -> false
    }
    if (isbnShaped) {
        val read = Isbns.read(q, IsbnIndex.get(context)) as? IsbnQuery.Read ?: return null
        val r = read.reading
        val check = if (r.ok) res.getString(R.string.isbn_check_ok) else res.getString(R.string.isbn_check_bad, r.computedCheck.toString(), r.typedCheck.toString())
        return NumberAnswerText(LookupSection.ISBN, "ISBN", r.hyphenated, listOfNotNull(check, r.group?.let { Isbns.groupName(it.agency, locale) }, r.publisherName?.name(german)).joinToString(" · "))
    }
    return null
}
