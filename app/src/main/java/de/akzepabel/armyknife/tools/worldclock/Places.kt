package de.akzepabel.armyknife.tools.worldclock

import android.icu.text.TimeZoneNames
import android.icu.util.ULocale
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import java.util.TimeZone

/**
 * Everything the world clock can show: the time zones themselves (UTC, Central European Time,
 * Pacific Time), the built-in cities, and a place for every other zone the phone knows, named
 * after the zone's own place (Port Moresby, Ushuaia). All of it comes from the phone's own time
 * zone data, so nothing goes online.
 */
object Places {
    const val ZONE_PREFIX = "zone:"
    const val TIME_ZONE_PREFIX = "tz:"
    /** A spot picked on the map: "pt:lat;lon;zone;English name;German name;country" (the list is stored comma-separated). */
    const val POINT_PREFIX = "pt:"
    val Utc = City("utc", "UTC", "UTC", "", isZone = true)

    /** UTC first, then each time zone in use, west to east. */
    val timeZones: List<City> by lazy {
        listOf(Utc) + (runCatching { timeZoneEntries(AndroidZoneNames, System.currentTimeMillis()) }.getOrNull() ?: emptyList())
    }

    private val regions = Regex("^(Africa|America|Antarctica|Arctic|Asia|Atlantic|Australia|Europe|Indian|Pacific)/.+")

    /** Built-in cities, then the zones none of them covers. */
    val places: List<City> by lazy {
        val covered = Cities.map { canonical(it.zone) }.toSet()
        val zones = ZoneId.getAvailableZoneIds()
            .filter { regions.matches(it) && canonical(it) == it && it !in covered }
            .sorted()
            .mapNotNull(::zonePlace)
        Cities + zones
    }

    val all: List<City> get() = timeZones + places

    fun byId(id: String): City? = when {
        id == Utc.id -> Utc
        id.startsWith(TIME_ZONE_PREFIX) ->
            runCatching { timeZoneEntry(AndroidZoneNames, id.removePrefix(TIME_ZONE_PREFIX)) }.getOrNull()
        id.startsWith(ZONE_PREFIX) -> zonePlace(id.removePrefix(ZONE_PREFIX))
        id.startsWith(POINT_PREFIX) -> pointPlace(id)
        else -> cityById(id)
    }

    /** A spot from the map, named after its nearest town ([en], [de]) or by its coordinates. */
    fun point(lat: Double, lon: Double, zone: String, en: String, de: String, country: String): City {
        fun clean(s: String) = s.replace(Regex("[;,]"), " ").trim()
        val id = POINT_PREFIX + listOf("%.2f".format(Locale.ROOT, lat), "%.2f".format(Locale.ROOT, lon), zone, clean(en), clean(de), country).joinToString(";")
        return pointPlace(id)!!
    }

    private fun pointPlace(id: String): City? {
        val f = id.removePrefix(POINT_PREFIX).split(';')
        if (f.size < 6 || f[0].toDoubleOrNull() == null || f[1].toDoubleOrNull() == null) return null
        if (runCatching { ZoneId.of(f[2]) }.isFailure) return null
        return City(id, f[3], f[2], f[5], f[4].takeIf { it.isNotEmpty() && it != f[3] })
    }

    /** Where a place is on the map: a built-in city's coordinates or a map spot's; null for time zones. */
    fun position(city: City): Pair<Double, Double>? {
        de.akzepabel.armyknife.tools.sun.CityCoordinates[city.id]?.let { return it }
        if (!city.id.startsWith(POINT_PREFIX)) return null
        val f = city.id.removePrefix(POINT_PREFIX).split(';')
        return (f.getOrNull(0)?.toDoubleOrNull() ?: return null) to (f.getOrNull(1)?.toDoubleOrNull() ?: return null)
    }

    private fun zonePlace(zone: String): City? {
        if (runCatching { ZoneId.of(zone) }.isFailure) return null
        val en = exemplar(zone, Locale.ENGLISH)
        return City(ZONE_PREFIX + zone, en, zone, region(zone), exemplar(zone, Locale.GERMAN).takeIf { it != en })
    }

    /** The zone's canonical ID (Asia/Calcutta → Asia/Kolkata); the ID itself where ICU is missing (unit tests). */
    private fun canonical(zone: String): String =
        runCatching { android.icu.util.TimeZone.getCanonicalID(zone) }.getOrNull() ?: zone

    private fun region(zone: String): String =
        runCatching { android.icu.util.TimeZone.getRegion(zone) }.getOrNull()?.takeIf { it.length == 2 } ?: ""

    private fun exemplar(zone: String, locale: Locale): String =
        runCatching { TimeZoneNames.getInstance(ULocale.forLocale(locale)).getExemplarLocationName(zone) }.getOrNull()
            ?: zone.substringAfterLast('/').replace('_', ' ')
}

private val offsetLike = Regex("^(GMT|UTC)?\\s*[+\\-−]\\d.*")

/** A name that is just an offset ("GMT+09:00", "UTC−3"), which locales use where a zone has no abbreviation. */
fun isOffsetName(name: String): Boolean = offsetLike.matches(name)

/** A zone's real abbreviation (CET, MESZ, JST) at [at], or null where the locale only has "GMT+9". */
fun zoneAbbreviation(zone: ZoneId, at: Instant, locale: Locale): String? =
    TimeZone.getTimeZone(zone.id).getDisplayName(zone.rules.isDaylightSavings(at), TimeZone.SHORT, locale).takeUnless(::isOffsetName)

/** English-speaking places whose locales name their zones' abbreviations (BST, AEST, IST, SAST…). */
private val AbbreviationLocales = listOf("en-GB", "en-US", "en-AU", "en-NZ", "en-IN", "en-ZA", "en-CA", "en-IE", "en-SG", "en-HK", "en-PH", "en-KE", "en-NG")
    .map(Locale::forLanguageTag)

/** Well-known abbreviations the phone's locales don't carry (standard, summer). */
private val KnownAbbreviations = mapOf(
    "Asia/Tokyo" to ("JST" to "JST"), "Asia/Seoul" to ("KST" to "KST"), "Asia/Shanghai" to ("CST" to "CST"),
    "Asia/Hong_Kong" to ("HKT" to "HKT"), "Asia/Taipei" to ("CST" to "CST"), "Asia/Singapore" to ("SGT" to "SGT"),
    "Asia/Kuala_Lumpur" to ("MYT" to "MYT"), "Asia/Manila" to ("PHT" to "PHT"), "Asia/Bangkok" to ("ICT" to "ICT"),
    "Asia/Ho_Chi_Minh" to ("ICT" to "ICT"), "Asia/Jakarta" to ("WIB" to "WIB"), "Asia/Dubai" to ("GST" to "GST"),
    "Asia/Karachi" to ("PKT" to "PKT"), "Asia/Dhaka" to ("BST" to "BST"), "Asia/Kathmandu" to ("NPT" to "NPT"),
    "Asia/Tehran" to ("IRST" to "IRDT"), "Asia/Riyadh" to ("AST" to "AST"), "Asia/Qatar" to ("AST" to "AST"),
    "Asia/Baghdad" to ("AST" to "AST"), "Asia/Jerusalem" to ("IST" to "IDT"), "Europe/Moscow" to ("MSK" to "MSK"),
    "Europe/Istanbul" to ("TRT" to "TRT"), "America/Sao_Paulo" to ("BRT" to "BRST"), "America/Argentina/Buenos_Aires" to ("ART" to "ART"),
    "America/Santiago" to ("CLT" to "CLST"), "America/Bogota" to ("COT" to "COT"), "America/Lima" to ("PET" to "PET"),
    "America/Caracas" to ("VET" to "VET"), "America/Mexico_City" to ("CST" to "CDT"), "Africa/Lagos" to ("WAT" to "WAT"),
    "Africa/Nairobi" to ("EAT" to "EAT"), "Africa/Addis_Ababa" to ("EAT" to "EAT"), "Africa/Casablanca" to ("WET" to "WEST"),
    "Asia/Almaty" to ("ALMT" to "ALMT"), "Asia/Baku" to ("AZT" to "AZT"), "Asia/Tashkent" to ("UZT" to "UZT"),
)

/**
 * A zone's abbreviation at [at]: the phone's own in [locale] (MEZ, EDT), else the one used in
 * English-speaking places (BST, AEST, IST), else a well-known one (JST, MSK), else the initials of
 * its English name ("Gulf Standard Time" → GST). The offset ("UTC+5") only for zones without a name.
 */
fun zoneShort(zone: ZoneId, at: Instant, locale: Locale): String {
    zoneAbbreviation(zone, at, locale)?.let { return it }
    for (l in AbbreviationLocales) zoneAbbreviation(zone, at, l)?.let { return it }
    val summer = zone.rules.isDaylightSavings(at)
    val id = runCatching { android.icu.util.TimeZone.getCanonicalID(zone.id) }.getOrNull() ?: zone.id
    KnownAbbreviations[id]?.let { return if (summer) it.second else it.first }
    val english = TimeZone.getTimeZone(zone.id).getDisplayName(summer, TimeZone.LONG, Locale.ENGLISH)
    if (isOffsetName(english)) return utcOffsetText(zone.rules.getOffset(at).totalSeconds)
    return english.split(' ', '-').filter { it.isNotEmpty() && it[0].isUpperCase() }.joinToString("") { it.take(1) }
}

private val offsetQuery = Regex("^(?:utc|gmt)?\\s*([+\\-−])\\s*(\\d{1,2})(?:[:.]?(\\d{2}))?$")

/** "UTC+5:30", "gmt-3", "+9": the offset in seconds, or null when [query] is not one. */
fun parseOffset(query: String): Int? {
    val m = offsetQuery.matchEntire(fold(query.trim()).replace(" ", "")) ?: return null
    val (sign, h, min) = m.destructured
    val hours = h.toInt()
    val minutes = min.ifEmpty { "0" }.toInt()
    if (hours > 14 || minutes >= 60) return null
    return (if (sign == "+") 1 else -1) * (hours * 3600 + minutes * 60)
}

/**
 * Words to search each place by in [locale]: its names in both languages, its country, and its
 * zone's names (Central European Standard Time, CET, MEZ). Slow to build, so build it off the
 * main thread once per sheet.
 */
class PlaceIndex(private val places: List<City>, locale: Locale) {
    private val keys: List<List<String>> = places.map { p ->
        val tz = TimeZone.getTimeZone(p.zone)
        val zoneNames = listOf(locale, Locale.ENGLISH).distinct().flatMap { l ->
            listOf(false, true).flatMap { dst -> listOf(tz.getDisplayName(dst, TimeZone.SHORT, l), tz.getDisplayName(dst, TimeZone.LONG, l)) }
        }.filterNot(::isOffsetName)
        (listOfNotNull(p.name, p.nameDe, p.country(locale), p.country(Locale.ENGLISH)) + zoneNames).distinct().map(::fold)
    }

    /** Places matching [query] by a word start, or by their offset from UTC at [at] for "UTC+5:30". */
    fun search(query: String, at: Instant): List<City> {
        val q = fold(query.trim())
        if (q.isEmpty()) return places
        parseOffset(q)?.let { offset ->
            return places.filter { ZoneId.of(it.zone).rules.getOffset(at).totalSeconds == offset }
        }
        return places.filterIndexed { i, _ -> keys[i].any { key -> key.startsWith(q) || key.split(' ', '-', ',', '(', '/').any { it.startsWith(q) } } }
    }
}

/**
 * What the world clock needs from ICU's time zone names. ICU groups zones that keep the same time
 * into "metazones" (Europe_Central: Berlin, Paris, Rome…), each with a generic name ("Central
 * European Time") and a reference zone whose clock it shows. The app reads android.icu; the tests
 * read icu4j, the same library.
 */
interface ZoneNames {
    fun metazones(): Set<String>
    /** The zone that stands for [metazone] worldwide (Europe_Central → Europe/Paris). */
    fun referenceZone(metazone: String): String?
    /** The metazone [zone] belongs to at [atMs]; zones move between them over the years. */
    fun metazoneOf(zone: String, atMs: Long): String?
    /** "Central European Time", "Mitteleuropäische Zeit". */
    fun name(metazone: String, locale: Locale): String?
}

object AndroidZoneNames : ZoneNames {
    private fun names(locale: Locale) = TimeZoneNames.getInstance(ULocale.forLocale(locale))
    override fun metazones(): Set<String> = names(Locale.ENGLISH).availableMetaZoneIDs
    override fun referenceZone(metazone: String): String? = names(Locale.ENGLISH).getReferenceZoneID(metazone, "001")
    override fun metazoneOf(zone: String, atMs: Long): String? = names(Locale.ENGLISH).getMetaZoneID(zone, atMs)
    override fun name(metazone: String, locale: Locale): String? = names(locale).let {
        it.getMetaZoneDisplayName(metazone, TimeZoneNames.NameType.LONG_GENERIC)
            ?: it.getMetaZoneDisplayName(metazone, TimeZoneNames.NameType.LONG_STANDARD)
    }
}

/** The entry for [metazone], or null when ICU has no reference zone or name for it. */
fun timeZoneEntry(names: ZoneNames, metazone: String): City? {
    val zone = names.referenceZone(metazone)?.takeIf { runCatching { ZoneId.of(it) }.isSuccess } ?: return null
    val en = names.name(metazone, Locale.ENGLISH) ?: return null
    val de = names.name(metazone, Locale.GERMAN)
    return City(Places.TIME_ZONE_PREFIX + metazone, en, zone, "", de?.takeIf { it != en }, isZone = true)
}

/**
 * One entry per time zone in use at [atMs], west to east by their offset then. Metazones no zone
 * belongs to any more (old Soviet or Yukon time) are left out, as are names already taken.
 */
fun timeZoneEntries(names: ZoneNames, atMs: Long): List<City> {
    val at = Instant.ofEpochMilli(atMs)
    return names.metazones()
        .mapNotNull { mz -> timeZoneEntry(names, mz)?.takeIf { names.metazoneOf(it.zone, atMs) == mz } }
        .sortedWith(compareBy({ ZoneId.of(it.zone).rules.getOffset(at).totalSeconds }, { it.name }))
        .distinctBy { it.name }
}

/** "UTC+1", "UTC+5:30", "UTC−8", or "UTC" for no offset. */
fun utcOffsetText(seconds: Int): String {
    if (seconds == 0) return "UTC"
    val m = kotlin.math.abs(seconds) / 60
    val sign = if (seconds > 0) "+" else "−"
    return "UTC$sign${m / 60}" + if (m % 60 != 0) ":" + (m % 60).toString().padStart(2, '0') else ""
}

/** A time zone entry's second line: "CET · UTC+1", or its long name where that says nothing new (UTC). */
fun timeZoneSubtitle(entry: City, at: Instant, locale: Locale): String {
    val zone = ZoneId.of(entry.zone)
    val name = entry.name(locale)
    val parts = listOfNotNull(zoneAbbreviation(zone, at, locale), utcOffsetText(zone.rules.getOffset(at).totalSeconds))
        .distinct().filter { it != name }
    return parts.joinToString(" · ").ifEmpty { entry.country(locale) }
}
