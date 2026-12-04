package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** A street address in two lines: "Hauptstraße 12" and "66424 Homburg". */
data class StreetAddress(val street: String, val place: String)

/**
 * The street address at a position, from OpenStreetMap's Nominatim (online; only on the user's
 * tap or with the Settings switch on). One request per lookup, well inside Nominatim's 1 per second.
 */
object ReverseGeocoder {
    private const val URL_REVERSE = "https://nominatim.openstreetmap.org/reverse"

    /** The address, or null when Nominatim knows none there or can't be reached. */
    suspend fun lookup(context: Context, lat: Double, lon: Double, language: String): StreetAddress? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(String.format(Locale.ROOT, "%s?format=jsonv2&lat=%.6f&lon=%.6f&zoom=18&addressdetails=1&accept-language=%s", URL_REVERSE, lat, lon, language))
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.useCaches = false
                // Nominatim asks every app to name itself
                connection.setRequestProperty("User-Agent", "ArmyKnife/${appVersion(context)} (${context.packageName}; Android)")
                check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
                val json = JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
                val address = json.optJSONObject("address") ?: return@runCatching null
                format(address.keys().asSequence().associateWith { address.optString(it) })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    private fun appVersion(context: Context) =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"

    /** Street and number, then postcode and place, from Nominatim's address fields; null without a place. */
    fun format(a: Map<String, String>): StreetAddress? {
        fun first(vararg keys: String) = keys.firstNotNullOfOrNull { k -> a[k]?.takeIf { it.isNotBlank() } }
        val road = first("road", "pedestrian", "footway", "path", "cycleway", "track", "square", "place")
        val street = listOfNotNull(road, a["house_number"]?.takeIf { road != null && it.isNotBlank() }).joinToString(" ")
        val place = first("city", "town", "village", "hamlet", "municipality", "suburb", "county") ?: return null
        val district = first("village", "hamlet", "suburb")?.takeIf { it != place && first("city", "town") != null }
        val placeLine = listOfNotNull(a["postcode"]?.takeIf { it.isNotBlank() }, place).joinToString(" ") +
            (district?.let { " ($it)" } ?: "")
        return StreetAddress(street, placeLine)
    }
}
