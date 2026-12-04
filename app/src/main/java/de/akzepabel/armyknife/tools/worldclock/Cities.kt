package de.akzepabel.armyknife.tools.worldclock

import java.text.Normalizer
import java.util.Locale
import java.util.TimeZone

/**
 * A place or time zone the world clock can show. [id] is stored, so never change one. [country]
 * is an ISO code (the locale names it), or empty for time zones and zones without a country,
 * which are described by their zone's name instead; [nameDe] is the German name where it differs
 * from the English one. A time zone entry ([isZone]) shows the clock of its [zone]'s reference place.
 */
data class City(
    val id: String,
    val name: String,
    val zone: String,
    val country: String,
    val nameDe: String? = null,
    val isZone: Boolean = false,
) {
    fun name(locale: Locale): String = if (locale.language == "de") nameDe ?: name else name
    fun country(locale: Locale): String =
        if (country.isEmpty()) TimeZone.getTimeZone(zone).getDisplayName(false, TimeZone.LONG, locale)
        else Locale.Builder().setRegion(country).build().getDisplayCountry(locale)
}

/** Built in and searched offline: the world clock never goes online. */
val Cities: List<City> = listOf(
    City("abu-dhabi", "Abu Dhabi", "Asia/Dubai", "AE"),
    City("accra", "Accra", "Africa/Accra", "GH"),
    City("adelaide", "Adelaide", "Australia/Adelaide", "AU"),
    City("addis-ababa", "Addis Ababa", "Africa/Addis_Ababa", "ET", "Addis Abeba"),
    City("algiers", "Algiers", "Africa/Algiers", "DZ", "Algier"),
    City("almaty", "Almaty", "Asia/Almaty", "KZ"),
    City("amsterdam", "Amsterdam", "Europe/Amsterdam", "NL"),
    City("anchorage", "Anchorage", "America/Anchorage", "US"),
    City("athens", "Athens", "Europe/Athens", "GR", "Athen"),
    City("atlanta", "Atlanta", "America/New_York", "US"),
    City("auckland", "Auckland", "Pacific/Auckland", "NZ"),
    City("baghdad", "Baghdad", "Asia/Baghdad", "IQ", "Bagdad"),
    City("baku", "Baku", "Asia/Baku", "AZ"),
    City("bangkok", "Bangkok", "Asia/Bangkok", "TH"),
    City("barcelona", "Barcelona", "Europe/Madrid", "ES"),
    City("beijing", "Beijing", "Asia/Shanghai", "CN", "Peking"),
    City("beirut", "Beirut", "Asia/Beirut", "LB"),
    City("belgrade", "Belgrade", "Europe/Belgrade", "RS", "Belgrad"),
    City("bengaluru", "Bengaluru", "Asia/Kolkata", "IN"),
    City("berlin", "Berlin", "Europe/Berlin", "DE"),
    City("bogota", "Bogotá", "America/Bogota", "CO"),
    City("boston", "Boston", "America/New_York", "US"),
    City("brisbane", "Brisbane", "Australia/Brisbane", "AU"),
    City("brussels", "Brussels", "Europe/Brussels", "BE", "Brüssel"),
    City("bucharest", "Bucharest", "Europe/Bucharest", "RO", "Bukarest"),
    City("budapest", "Budapest", "Europe/Budapest", "HU"),
    City("buenos-aires", "Buenos Aires", "America/Argentina/Buenos_Aires", "AR"),
    City("cairo", "Cairo", "Africa/Cairo", "EG", "Kairo"),
    City("calgary", "Calgary", "America/Edmonton", "CA"),
    City("cape-town", "Cape Town", "Africa/Johannesburg", "ZA", "Kapstadt"),
    City("caracas", "Caracas", "America/Caracas", "VE"),
    City("casablanca", "Casablanca", "Africa/Casablanca", "MA"),
    City("chicago", "Chicago", "America/Chicago", "US"),
    City("copenhagen", "Copenhagen", "Europe/Copenhagen", "DK", "Kopenhagen"),
    City("dallas", "Dallas", "America/Chicago", "US"),
    City("dar-es-salaam", "Dar es Salaam", "Africa/Dar_es_Salaam", "TZ"),
    City("delhi", "Delhi", "Asia/Kolkata", "IN", "Neu-Delhi"),
    City("denver", "Denver", "America/Denver", "US"),
    City("dhaka", "Dhaka", "Asia/Dhaka", "BD"),
    City("doha", "Doha", "Asia/Qatar", "QA"),
    City("dubai", "Dubai", "Asia/Dubai", "AE"),
    City("dublin", "Dublin", "Europe/Dublin", "IE"),
    City("edinburgh", "Edinburgh", "Europe/London", "GB"),
    City("frankfurt", "Frankfurt", "Europe/Berlin", "DE"),
    City("geneva", "Geneva", "Europe/Zurich", "CH", "Genf"),
    City("hamburg", "Hamburg", "Europe/Berlin", "DE"),
    City("hanoi", "Hanoi", "Asia/Ho_Chi_Minh", "VN"),
    City("havana", "Havana", "America/Havana", "CU", "Havanna"),
    City("helsinki", "Helsinki", "Europe/Helsinki", "FI"),
    City("ho-chi-minh", "Ho Chi Minh City", "Asia/Ho_Chi_Minh", "VN", "Ho-Chi-Minh-Stadt"),
    City("hong-kong", "Hong Kong", "Asia/Hong_Kong", "HK", "Hongkong"),
    City("honolulu", "Honolulu", "Pacific/Honolulu", "US"),
    City("houston", "Houston", "America/Chicago", "US"),
    City("istanbul", "Istanbul", "Europe/Istanbul", "TR"),
    City("jakarta", "Jakarta", "Asia/Jakarta", "ID"),
    City("jerusalem", "Jerusalem", "Asia/Jerusalem", "IL"),
    City("johannesburg", "Johannesburg", "Africa/Johannesburg", "ZA"),
    City("kabul", "Kabul", "Asia/Kabul", "AF"),
    City("karachi", "Karachi", "Asia/Karachi", "PK", "Karatschi"),
    City("kathmandu", "Kathmandu", "Asia/Kathmandu", "NP"),
    City("kyiv", "Kyiv", "Europe/Kiev", "UA", "Kyjiw"),
    City("kolkata", "Kolkata", "Asia/Kolkata", "IN", "Kalkutta"),
    City("kuala-lumpur", "Kuala Lumpur", "Asia/Kuala_Lumpur", "MY"),
    City("lagos", "Lagos", "Africa/Lagos", "NG"),
    City("las-vegas", "Las Vegas", "America/Los_Angeles", "US"),
    City("lima", "Lima", "America/Lima", "PE"),
    City("lisbon", "Lisbon", "Europe/Lisbon", "PT", "Lissabon"),
    City("london", "London", "Europe/London", "GB"),
    City("los-angeles", "Los Angeles", "America/Los_Angeles", "US"),
    City("luxembourg", "Luxembourg", "Europe/Luxembourg", "LU", "Luxemburg"),
    City("madrid", "Madrid", "Europe/Madrid", "ES"),
    City("manila", "Manila", "Asia/Manila", "PH"),
    City("melbourne", "Melbourne", "Australia/Melbourne", "AU"),
    City("mexico-city", "Mexico City", "America/Mexico_City", "MX", "Mexiko-Stadt"),
    City("miami", "Miami", "America/New_York", "US"),
    City("milan", "Milan", "Europe/Rome", "IT", "Mailand"),
    City("minsk", "Minsk", "Europe/Minsk", "BY"),
    City("montevideo", "Montevideo", "America/Montevideo", "UY"),
    City("montreal", "Montreal", "America/Toronto", "CA"),
    City("moscow", "Moscow", "Europe/Moscow", "RU", "Moskau"),
    City("mumbai", "Mumbai", "Asia/Kolkata", "IN"),
    City("munich", "Munich", "Europe/Berlin", "DE", "München"),
    City("nairobi", "Nairobi", "Africa/Nairobi", "KE"),
    City("new-york", "New York", "America/New_York", "US"),
    City("oslo", "Oslo", "Europe/Oslo", "NO"),
    City("ottawa", "Ottawa", "America/Toronto", "CA"),
    City("panama", "Panama City", "America/Panama", "PA", "Panama-Stadt"),
    City("paris", "Paris", "Europe/Paris", "FR"),
    City("perth", "Perth", "Australia/Perth", "AU"),
    City("philadelphia", "Philadelphia", "America/New_York", "US"),
    City("phoenix", "Phoenix", "America/Phoenix", "US"),
    City("prague", "Prague", "Europe/Prague", "CZ", "Prag"),
    City("reykjavik", "Reykjavík", "Atlantic/Reykjavik", "IS"),
    City("riga", "Riga", "Europe/Riga", "LV"),
    City("rio-de-janeiro", "Rio de Janeiro", "America/Sao_Paulo", "BR"),
    City("riyadh", "Riyadh", "Asia/Riyadh", "SA", "Riad"),
    City("rome", "Rome", "Europe/Rome", "IT", "Rom"),
    City("san-francisco", "San Francisco", "America/Los_Angeles", "US"),
    City("santiago", "Santiago", "America/Santiago", "CL", "Santiago de Chile"),
    City("santo-domingo", "Santo Domingo", "America/Santo_Domingo", "DO"),
    City("sao-paulo", "São Paulo", "America/Sao_Paulo", "BR"),
    City("seattle", "Seattle", "America/Los_Angeles", "US"),
    City("seoul", "Seoul", "Asia/Seoul", "KR"),
    City("shanghai", "Shanghai", "Asia/Shanghai", "CN", "Schanghai"),
    City("singapore", "Singapore", "Asia/Singapore", "SG", "Singapur"),
    City("sofia", "Sofia", "Europe/Sofia", "BG"),
    City("stockholm", "Stockholm", "Europe/Stockholm", "SE"),
    City("sydney", "Sydney", "Australia/Sydney", "AU"),
    City("taipei", "Taipei", "Asia/Taipei", "TW"),
    City("tallinn", "Tallinn", "Europe/Tallinn", "EE"),
    City("tashkent", "Tashkent", "Asia/Tashkent", "UZ", "Taschkent"),
    City("tbilisi", "Tbilisi", "Asia/Tbilisi", "GE", "Tiflis"),
    City("tehran", "Tehran", "Asia/Tehran", "IR", "Teheran"),
    City("tel-aviv", "Tel Aviv", "Asia/Jerusalem", "IL"),
    City("tokyo", "Tokyo", "Asia/Tokyo", "JP", "Tokio"),
    City("toronto", "Toronto", "America/Toronto", "CA"),
    City("tunis", "Tunis", "Africa/Tunis", "TN"),
    City("vancouver", "Vancouver", "America/Vancouver", "CA"),
    City("vienna", "Vienna", "Europe/Vienna", "AT", "Wien"),
    City("vilnius", "Vilnius", "Europe/Vilnius", "LT"),
    City("warsaw", "Warsaw", "Europe/Warsaw", "PL", "Warschau"),
    City("washington", "Washington, D.C.", "America/New_York", "US"),
    City("wellington", "Wellington", "Pacific/Auckland", "NZ"),
    City("yangon", "Yangon", "Asia/Yangon", "MM"),
    City("zurich", "Zurich", "Europe/Zurich", "CH", "Zürich"),
)

private val byId = Cities.associateBy { it.id }

fun cityById(id: String): City? = byId[id]

/** Lower case without accents, so "sao" finds São Paulo and "zurich" Zürich. */
fun fold(s: String): String =
    Normalizer.normalize(s, Normalizer.Form.NFD).replace(MARKS, "").lowercase(Locale.ROOT)

private val MARKS = Regex("\\p{M}+")
