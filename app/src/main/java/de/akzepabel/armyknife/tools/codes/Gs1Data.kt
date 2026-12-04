package de.akzepabel.armyknife.tools.codes

import com.google.zxing.BarcodeFormat
import java.math.BigDecimal
import java.text.DateFormat
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

data class Gs1Element(val ai: String, val value: String, val title: String, val germanTitle: String)

/** GS1 General Specifications 26.0, §§ 3.2, 5.1.3 and 7.8; Syntax Dictionary 2026-01-27. */
fun parseGs1(scan: CodeScan): List<Gs1Element>? {
    // GS1 General Specifications 26.0, § 5.11: GS1 DataBar Omnidirectional carries AI (01) only.
    if (scan.format == BarcodeFormat.RSS_14 && scan.payload.length == 14 && scan.payload.all(Char::isDigit))
        return listOf(gs1AiRules.getValue("01").let { Gs1Element("01", scan.payload, it.title, it.germanTitle) })
    val bracketed = scan.payload.startsWith("(")
    // ZXing 3.5.4 labels GS1 Data Matrix "]d1" (FNC1 dropped), so plain Data Matrix is tried too;
    // the strict field checks below keep ordinary text out.
    val dataMatrix = scan.format == BarcodeFormat.DATA_MATRIX && scan.symbology == "]d1"
    if (!bracketed && !dataMatrix && scan.symbology !in setOf("]C1", "]d2", "]Q3", "]e0") &&
        scan.format !in setOf(BarcodeFormat.RSS_14, BarcodeFormat.RSS_EXPANDED)) return null
    val text = if (dataMatrix) scan.payload.removePrefix("\u001d") else scan.payload
    val fields = mutableListOf<Gs1Element>()
    var pos = 0
    while (pos < text.length) {
        val ai: String
        val rule: Gs1AiRule
        if (bracketed) {
            if (text[pos] != '(') return null
            val end = text.indexOf(')', pos + 1)
            if (end < 0) return null
            ai = text.substring(pos + 1, end)
            rule = gs1AiRules[ai] ?: return null
            pos = end + 1
            val next = text.indexOf('(', pos).let { if (it < 0) text.length else it }
            val value = text.substring(pos, next)
            if (!validGs1Value(ai, value, rule) || value.contains('\u001d') || value.contains('(') || value.contains(')')) return null
            fields += Gs1Element(ai, value, rule.title, rule.germanTitle)
            pos = next
        } else {
            ai = (4 downTo 2).firstNotNullOfOrNull { length ->
                text.substring(pos).takeIf { it.length >= length }?.substring(0, length)
                    ?.takeIf { gs1AiRules.containsKey(it) }
            } ?: return null
            rule = gs1AiRules.getValue(ai)
            pos += ai.length
            val end = if (rule.predefined) pos + rule.max else text.indexOf('\u001d', pos).let { if (it < 0) text.length else it }
            if (end > text.length) return null
            val value = text.substring(pos, end)
            if (!validGs1Value(ai, value, rule)) return null
            fields += Gs1Element(ai, value, rule.title, rule.germanTitle)
            pos = end
            if (pos < text.length && text[pos] == '\u001d') {
                pos++
                if (pos == text.length) return null
            }
        }
    }
    return fields.takeIf { it.isNotEmpty() }
}

private fun validGs1Value(ai: String, value: String, rule: Gs1AiRule): Boolean =
    value.length in rule.min..rule.max && (rule.numeric && value.all { it in '0'..'9' } ||
        !rule.numeric && value.none { it.isISOControl() }) &&
        (ai !in setOf("11", "13", "15", "16", "17") || gs1Date(value, Locale.ROOT) != null)

/** GS1 General Specifications 26.0, §§ 3.4.2–3.4.7 and 7.12: YY century and optional day. */
fun gs1Date(value: String, locale: Locale, currentYear: Int = Calendar.getInstance().get(Calendar.YEAR)): String? {
    if (value.length != 6 || value.any { it !in '0'..'9' }) return null
    val yy = value.substring(0, 2).toInt()
    val year = ((currentYear - 49 + 99) / 100 * 100 + yy).let { if (it > currentYear + 50) it - 100 else it }
    val month = value.substring(2, 4).toInt()
    val day = value.substring(4, 6).toInt()
    if (month !in 1..12 || day !in 0..31) return null
    val calendar = Calendar.getInstance().apply {
        isLenient = false
        clear()
        set(year, month - 1, if (day == 0) 1 else day)
    }
    return runCatching {
        val date = calendar.time
        if (day == 0) SimpleDateFormat("MM/yyyy", locale).format(date)
        else DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(date)
    }.getOrNull()
}

/** GS1 General Specifications 26.0, § 7.8.7: final AI digit is decimal places. */
fun gs1Decimal(ai: String, value: String, locale: Locale): String =
    NumberFormat.getNumberInstance(locale).apply {
        minimumFractionDigits = ai.last().digitToInt()
        maximumFractionDigits = ai.last().digitToInt()
    }
        .format(BigDecimal(value).movePointLeft(ai.last().digitToInt()))

/** IFA PPN specification V3.06, § 5.2.4: expiry years are 2000–2099. */
fun ifaExpiryDate(value: String, locale: Locale): String? = gs1Date(value, locale, 2049)

fun gs1Isbn(elements: List<Gs1Element>): String? = elements.firstOrNull { it.ai == "01" }?.value
    ?.takeIf { it.length == 14 && it.startsWith("0") && (it.startsWith("0978") || it.startsWith("0979")) }
    ?.drop(1)

fun visibleCodeText(text: String): String = text.replace("\u001d", "␝").replace("\u001e", "␞")
