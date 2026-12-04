package de.akzepabel.armyknife.tools.codes

import com.google.zxing.BarcodeFormat
import java.util.Locale

data class PznCode(val number: String, val valid: Boolean)
data class IfaCode(val ppn: String, val pzn: PznCode, val ppnValid: Boolean,
    val batch: String?, val expiry: String?, val serial: String?, val gtin: String?)

/** IFA, Technische Hinweise zur PZN-Codierung, 26.01.2024, pp. 1–2. */
fun pznValid(number: String): Boolean {
    if (number.length !in 7..8 || number.any { it !in '0'..'9' }) return false
    val body = number.dropLast(1)
    val firstWeight = if (number.length == 8) 1 else 2 // PZN-7 is PZN-8 with leading zero: IFA PPN spec V3.06, §4.1.2.
    val digit = body.mapIndexed { i, c -> c.digitToInt() * (i + firstWeight) }.sum() % 11
    return digit != 10 && digit == number.last().digitToInt()
}

/** IFA, Pharmazentralnummer als Strichcode im Code 39, V2.3, §2. */
fun parsePzn(scan: CodeScan): PznCode? = scan.takeIf { it.format == BarcodeFormat.CODE_39 }
    ?.payload?.takeIf { it.matches(Regex("-[0-9]{7,8}")) }
    ?.drop(1)?.let { PznCode(it, pznValid(it)) }

/** IFA, Technische Hinweise zur PZN-Codierung, 26.01.2024, p. 1. */
fun ppnValid(ppn: String): Boolean = ppn.length == 12 && ppn.startsWith("11") && ppn.all { it in '0'..'9' } &&
    ppn.dropLast(2).mapIndexed { i, c -> c.code * (i + 2) }.sum() % 97 == ppn.takeLast(2).toInt()

/** IFA, Spezifikation PPN-Code für Handelspackungen, V3.06, §§ 5.1–5.2 and Annex A. */
fun parseIfa(scan: CodeScan): IfaCode? {
    if (scan.format != BarcodeFormat.DATA_MATRIX) return null
    val prefix = "[)>\u001e06\u001d"
    if (!scan.payload.startsWith(prefix)) return null
    val body = scan.payload.removePrefix(prefix).removeSuffix("\u001e\u0004")
    if ('\u001e' in body || '\u0004' in body) return null
    val parts = body.split('\u001d').filter { it.isNotEmpty() }
    val values = mutableMapOf<String, String>()
    for (part in parts) {
        val identifier = listOf("9N", "1T", "8P", "D", "S").firstOrNull { part.startsWith(it) } ?: return null
        val value = part.removePrefix(identifier)
        if (value.isEmpty() || values.put(identifier, value) != null) return null
    }
    val ppn = values["9N"]?.takeIf { it.length == 12 && it.startsWith("11") && it.all(Char::isDigit) } ?: return null
    val expiry = values["D"]?.takeIf { it.length == 6 && it.all(Char::isDigit) }
    if (values.containsKey("D") && (expiry == null || ifaExpiryDate(expiry, Locale.ROOT) == null)) return null
    val gtin = values["8P"]?.takeIf { it.length == 14 && it.all(Char::isDigit) }
    if (values.containsKey("8P") && gtin == null) return null
    if (values["1T"]?.length?.let { it !in 1..20 } == true || values["S"]?.length?.let { it !in 1..20 } == true) return null
    val pzn = ppn.substring(2, 10)
    return IfaCode(ppn, PznCode(pzn, pznValid(pzn)), ppnValid(ppn), values["1T"], expiry, values["S"], gtin)
}
