package de.akzepabel.armyknife.tools.codes

import android.content.Context
import android.net.Uri
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.graphics.Bitmap
import android.graphics.Color
import androidx.core.content.edit
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.ResultMetadataType
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

val codeFormats = listOf(BarcodeFormat.QR_CODE, BarcodeFormat.EAN_13, BarcodeFormat.EAN_8,
    BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_39, BarcodeFormat.CODE_128,
    BarcodeFormat.ITF, BarcodeFormat.CODABAR, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC,
    BarcodeFormat.RSS_14, BarcodeFormat.RSS_EXPANDED)

/**
 * Live camera only: a 1D result counts once the same value came from 2 frames in a row (3 for
 * UPC-E and EAN-8, whose single check digit lets stray bar slices through); 2D codes count at once.
 * A different result restarts the count, and a match older than [windowMs] expires.
 */
class ScanConfirmation(private val windowMs: Long = 1500) {
    private var last: CodeScan? = null
    private var count = 0
    private var at = 0L
    @Synchronized fun reset() { last = null; count = 0 }
    @Synchronized fun offer(scan: CodeScan?, now: Long): CodeScan? {
        if (scan == null) return null
        val needed = when (scan.format) {
            BarcodeFormat.QR_CODE, BarcodeFormat.DATA_MATRIX, BarcodeFormat.AZTEC -> 1
            BarcodeFormat.UPC_E, BarcodeFormat.EAN_8 -> 3
            else -> 2
        }
        val previous = last
        count = if (previous != null && previous.format == scan.format && previous.payload == scan.payload && now - at <= windowMs) count + 1 else 1
        last = scan; at = now
        return if (count >= needed) scan.also { reset() } else null
    }
}

data class CodeScan(val format: BarcodeFormat, val payload: String, val symbology: String? = null, val at: Long? = null)

fun decodeCode(bitmap: Bitmap, rotationDegrees: Int = 0): CodeScan? = runCatching {
    val oriented = if (rotationDegrees == 0) bitmap else Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height,
        Matrix().apply { postRotate(rotationDegrees.toFloat()) }, true)
    try {
        val pixels = IntArray(oriented.width * oriented.height)
        oriented.getPixels(pixels, 0, oriented.width, 0, 0, oriented.width, oriented.height)
        val source = RGBLuminanceSource(oriented.width, oriented.height, pixels)
        val reader = MultiFormatReader().apply { setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to codeFormats, DecodeHintType.TRY_HARDER to true)) }
        val result = reader.decodeWithState(BinaryBitmap(HybridBinarizer(source)))
        CodeScan(result.barcodeFormat, result.text,
            result.resultMetadata?.get(ResultMetadataType.SYMBOLOGY_IDENTIFIER) as? String)
    } finally { if (oriented !== bitmap) oriented.recycle() }
}.getOrNull()

/** Bounds photo memory and respects the camera's EXIF rotation. Call from a worker thread. */
fun decodePhoto(context: Context, uri: Uri): CodeScan? = runCatching {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > 2048) sample *= 2
    options.inJustDecodeBounds = false; options.inSampleSize = sample
    val rotation = context.contentResolver.openInputStream(uri)?.use { stream ->
        when (ExifInterface(stream).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90
            ExifInterface.ORIENTATION_ROTATE_180 -> 180
            ExifInterface.ORIENTATION_ROTATE_270 -> 270
            else -> 0
        }
    } ?: 0
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }?.let { bitmap ->
        try { decodeCode(bitmap, rotation) } finally { bitmap.recycle() }
    }
}.onFailure { android.util.Log.d("Codes", "photo: $it") }.getOrNull()

fun makeQr(payload: String, level: String, size: Int = 960): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size,
        mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.valueOf(level), EncodeHintType.MARGIN to 4,
            EncodeHintType.CHARACTER_SET to "UTF-8"))
    Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
        val pixels = IntArray(size * size) { i -> if (matrix[i % size, i / size]) Color.BLACK else Color.WHITE }
        bitmap.setPixels(pixels, 0, size, 0, 0, size, size)
    }
}.getOrNull()

fun isWebUrl(value: String): Boolean = runCatching {
    val uri = java.net.URI(value.trim())
    uri.scheme?.lowercase() in listOf("http", "https") && !uri.host.isNullOrBlank() && uri.userInfo == null && !value.any(Char::isWhitespace)
}.getOrDefault(false)

fun isIsbnCode(scan: CodeScan): Boolean = scan.format == BarcodeFormat.EAN_13 &&
    scan.payload.length == 13 && scan.payload.all(Char::isDigit) &&
    (scan.payload.startsWith("978") || scan.payload.startsWith("979"))

/** The final digit of an EAN or UPC, calculated from all preceding digits. */
fun gtinCheckDigit(body: String): Char {
    require(body.isNotEmpty() && body.all(Char::isDigit))
    val sum = body.reversed().mapIndexed { i, digit -> digit.digitToInt() * if (i % 2 == 0) 3 else 1 }.sum()
    return ((10 - sum % 10) % 10).digitToChar()
}

fun groupedGtin(scan: CodeScan): String? = when (scan.format) {
    BarcodeFormat.EAN_13 -> scan.payload.takeIf { it.length == 13 && it.all(Char::isDigit) }
        ?.let { "${it.take(1)} ${it.substring(1, 7)} ${it.substring(7)}" }
    BarcodeFormat.EAN_8 -> scan.payload.takeIf { it.length == 8 && it.all(Char::isDigit) }
        ?.let { "${it.take(4)} ${it.drop(4)}" }
    BarcodeFormat.UPC_A -> scan.payload.takeIf { it.length == 12 && it.all(Char::isDigit) }
        ?.let { "${it.take(1)} ${it.substring(1, 6)} ${it.substring(6, 11)} ${it.last()}" }
    BarcodeFormat.UPC_E -> scan.payload.takeIf { it.length == 8 && it.all(Char::isDigit) }
        ?.let { "${it.take(1)} ${it.substring(1, 7)} ${it.last()}" }
    else -> null
}

/** UPC-E expands to UPC-A before validation. */
fun gtinDigits(scan: CodeScan): String? {
    val digits = scan.payload.takeIf { groupedGtin(scan) != null } ?: return null
    if (scan.format != BarcodeFormat.UPC_E) return digits
    val numberSystem = digits.first().takeIf { it == '0' || it == '1' } ?: return null
    val six = digits.substring(1, 7)
    val body = when (six.last()) {
        '0', '1', '2' -> "$numberSystem${six.take(2)}${six.last()}0000${six.substring(2, 5)}"
        '3' -> "$numberSystem${six.take(3)}00000${six.substring(3, 5)}"
        '4' -> "$numberSystem${six.take(4)}00000${six[4]}"
        else -> "$numberSystem${six.take(5)}0000${six.last()}"
    }
    return body + digits.last()
}

fun gtinCheckValid(scan: CodeScan): Boolean? = gtinDigits(scan)?.let { gtinCheckDigit(it.dropLast(1)) == it.last() }

private fun escape(value: String) = value.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace(":", "\\:").replace("\n", "\\n")
private fun unescape(value: String): String {
    val out = StringBuilder(); var i = 0
    while (i < value.length) {
        if (value[i] == '\\' && i + 1 < value.length) { i++; out.append(if (value[i] == 'n') '\n' else value[i]) }
        else out.append(value[i]); i++
    }
    return out.toString()
}
private fun fields(body: String): Map<String, String> {
    val parts = mutableListOf<String>()
    val part = StringBuilder()
    var escaped = false
    for (char in body) {
        if (char == ';' && !escaped) { parts += part.toString(); part.clear() }
        else part.append(char)
        escaped = if (char == '\\') !escaped else false
    }
    if (part.isNotEmpty()) parts += part.toString()
    return parts.mapNotNull { item ->
        val colon = item.indexOf(':')
        if (colon < 0) null else item.substring(0, colon) to unescape(item.substring(colon + 1))
    }.toMap()
}

data class WifiCode(val ssid: String, val password: String, val security: String, val hidden: Boolean = false)
fun buildWifi(value: WifiCode): String = "WIFI:T:${value.security};S:${escape(value.ssid)};P:${escape(value.password)};;"
fun parseWifi(value: String): WifiCode? = if (value.startsWith("WIFI:")) fields(value.removePrefix("WIFI:")).let {
    it["S"]?.let { ssid -> WifiCode(ssid, it["P"].orEmpty(), it["T"].orEmpty().ifEmpty { "nopass" }, it["H"].equals("true", true)) }
} else null

data class ContactCode(val name: String, val phone: String, val email: String)
fun buildVCard(value: ContactCode) = "BEGIN:VCARD\nVERSION:3.0\nFN:${escape(value.name)}\nTEL:${escape(value.phone)}\nEMAIL:${escape(value.email)}\nEND:VCARD"
fun parseVCard(value: String): ContactCode? = if (value.startsWith("BEGIN:VCARD")) value.lines().let { lines ->
    fun get(key: String) = lines.firstOrNull { it.startsWith("$key:") || it.startsWith("$key;") }
        ?.substringAfter(':')?.let(::unescape).orEmpty()
    ContactCode(get("FN"), get("TEL"), get("EMAIL"))
} else null
fun buildMecard(value: ContactCode) = "MECARD:N:${escape(value.name)};TEL:${escape(value.phone)};EMAIL:${escape(value.email)};;"
fun parseMecard(value: String): ContactCode? = if (value.startsWith("MECARD:")) fields(value.removePrefix("MECARD:")).let {
    ContactCode(mecardName(it["N"].orEmpty()), it["TEL"].orEmpty(), it["EMAIL"].orEmpty())
} else null

/** MeCard N is "family,given"; shown as "given family" like a vCard FN. */
private fun mecardName(value: String): String {
    val parts = value.split(',', limit = 2).map(String::trim)
    return if (parts.size == 2 && parts.all(String::isNotEmpty)) "${parts[1]} ${parts[0]}" else value.trim().trim(',').trim()
}

data class EmailCode(val address: String, val subject: String, val body: String)
/** mailto: (RFC 6068) and the MATMSG form many QR generators write. */
fun parseEmail(value: String): EmailCode? = when {
    value.startsWith("mailto:", true) -> {
        val rest = value.substring(7)
        val params = rest.substringAfter('?', "").split('&').mapNotNull { pair ->
            pair.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].lowercase() to decodeUri(it[1]) }
        }.toMap()
        EmailCode(decodeUri(rest.substringBefore('?')), params["subject"].orEmpty(), params["body"].orEmpty())
    }
    value.startsWith("MATMSG:", true) -> fields(value.substring(7)).let { EmailCode(it["TO"].orEmpty(), it["SUB"].orEmpty(), it["BODY"].orEmpty()) }
    else -> null
}?.takeIf { '@' in it.address && it.address.none(Char::isWhitespace) }

fun emailUri(value: EmailCode): String = "mailto:" + encodeUri(value.address).replace("%40", "@") + listOfNotNull(
    value.subject.takeIf(String::isNotEmpty)?.let { "subject=" + encodeUri(it) },
    value.body.takeIf(String::isNotEmpty)?.let { "body=" + encodeUri(it) },
).joinToString("&").let { if (it.isEmpty()) "" else "?$it" }

private fun encodeUri(value: String): String = java.net.URLEncoder.encode(value, "UTF-8").replace("+", "%20")
private fun decodeUri(value: String): String = runCatching { java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8") }.getOrDefault(value)

data class GeoCode(val latitude: Double, val longitude: Double)
fun buildGeo(value: GeoCode) = "geo:${value.latitude},${value.longitude}"
/** RFC 5870: geo:lat,lon[,alt][;params][?query]; altitude and parameters are dropped. */
fun parseGeo(value: String): GeoCode? = if (value.startsWith("geo:", true)) value.substring(4).substringBefore('?').substringBefore(';').split(',')
    .takeIf { it.size == 2 || it.size == 3 && it[2].trim().toDoubleOrNull() != null }?.let {
    val lat = it[0].trim().toDoubleOrNull(); val lon = it[1].trim().toDoubleOrNull()
    if (lat != null && lon != null && lat in -90.0..90.0 && lon in -180.0..180.0) GeoCode(lat, lon) else null
} else null

/** Localized type names are supplied by the screen so the summary itself stays pure. */
data class CodeHistoryLabels(val link: String, val wifi: String, val contact: String, val geo: String,
    val phone: String, val isbn: String, val gs1: String, val pzn: String, val medicine: String, val email: String)

fun historyRowTitle(scan: CodeScan, labels: CodeHistoryLabels, isbnTitle: String? = null): String {
    val wifi = parseWifi(scan.payload)
    val contact = parseVCard(scan.payload) ?: parseMecard(scan.payload)
    val geo = parseGeo(scan.payload)
    val email = parseEmail(scan.payload)
    val ifa = parseIfa(scan)
    val pzn = parsePzn(scan)
    val gs1 = parseGs1(scan)
    val (type, value) = when {
        ifa != null -> labels.medicine to ifa.pzn.number
        pzn != null -> labels.pzn to pzn.number
        gs1 != null -> labels.gs1 to (gs1.firstOrNull { it.ai == "01" || it.ai == "10" }?.value ?: gs1.first().value)
        isIsbnCode(scan) -> labels.isbn to (isbnTitle ?: scan.payload)
        isWebUrl(scan.payload) -> labels.link to (runCatching { java.net.URI(scan.payload).host }.getOrNull() ?: scan.payload)
        wifi != null -> labels.wifi to wifi.ssid
        scan.payload.startsWith("WIFI:", true) -> labels.wifi to ""
        contact != null -> labels.contact to (contact.name.ifBlank { contact.phone.ifBlank { contact.email } })
        email != null -> labels.email to email.address
        geo != null -> labels.geo to String.format(Locale.ROOT, "%.4f, %.4f", geo.latitude, geo.longitude)
        scan.payload.startsWith("tel:", true) -> labels.phone to scan.payload.substringAfter(':')
        groupedGtin(scan) != null -> scan.format.name.replace('_', '-') to groupedGtin(scan).orEmpty()
        else -> "" to scan.payload.lineSequence().firstOrNull().orEmpty()
    }
    return listOf(type, value).filter { it.isNotBlank() }.joinToString(" · ")
}

fun pushHistory(old: List<CodeScan>, scan: CodeScan): List<CodeScan> =
    (listOf(scan) + old.filterNot { it.format == scan.format && it.payload == scan.payload }).take(20)

fun historyFromJson(json: String): List<CodeScan> = runCatching {
    val array = JSONArray(json)
    (0 until array.length()).mapNotNull { i ->
        runCatching { array.getJSONObject(i).let { CodeScan(BarcodeFormat.valueOf(it.getString("format")),
            it.getString("payload"), it.optString("symbology").ifEmpty { null },
            (it.opt("at") as? Number)?.toLong()) } }.getOrNull()
    }.take(20)
}.getOrDefault(emptyList())

fun historyToJson(scans: List<CodeScan>): String = JSONArray().also { array ->
    scans.take(20).forEach { scan ->
        array.put(JSONObject().put("format", scan.format.name).put("payload", scan.payload)
            .apply { scan.symbology?.let { put("symbology", it) }; scan.at?.let { put("at", it) } })
    }
}.toString()

object CodesStore {
    var pendingScan: CodeScan? = null
    var pendingError: Boolean = false
    var pendingCreate: String? = null
    private fun prefs(context: Context) = context.getSharedPreferences("codes", Context.MODE_PRIVATE)
    fun history(context: Context): List<CodeScan> = historyFromJson(prefs(context).getString("history", "[]") ?: "[]")
    fun save(context: Context, scans: List<CodeScan>) {
        prefs(context).edit { putString("history", historyToJson(scans)) }
    }
    fun last(context: Context) = prefs(context).getString("last", null)
    fun setLast(context: Context, value: String) { prefs(context).edit { putString("last", value.take(60)) } }
}
