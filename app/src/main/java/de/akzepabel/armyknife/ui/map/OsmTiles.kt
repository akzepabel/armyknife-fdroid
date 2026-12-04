package de.akzepabel.armyknife.ui.map

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.tan

/**
 * OpenStreetMap's standard tiles (online; only on the user's tap or with the Settings switch on).
 * Each tile is kept a week in the cache folder, as the tile usage policy asks, and the app names
 * itself in every request; at most two downloads run at once.
 */
object OsmTiles {
    const val SIZE = 256
    private const val WEEK = 7 * 24 * 60 * 60 * 1000L
    private val memory = LruCache<String, ImageBitmap>(64)
    private val downloads = Semaphore(2)

    /** Where a spot lies in the world at [zoom], in tile pixels. */
    fun worldPixel(lat: Double, lon: Double, zoom: Int): Pair<Double, Double> {
        val n = (1 shl zoom) * SIZE.toDouble()
        val rad = Math.toRadians(lat)
        return (lon + 180) / 360 * n to (1 - ln(tan(rad) + 1 / cos(rad)) / PI) / 2 * n
    }

    /** Metres on the ground per tile pixel at [lat]. */
    fun metresPerPixel(lat: Double, zoom: Int) = 40_075_016.686 * cos(Math.toRadians(lat)) / ((1 shl zoom) * SIZE)

    fun cached(zoom: Int, x: Int, y: Int): ImageBitmap? = memory.get("$zoom/$x/$y")

    /** The tile, from memory, the cache folder or the server; an older cached copy when offline; else null. */
    suspend fun tile(context: Context, zoom: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        val key = "$zoom/$x/$y"
        memory.get(key)?.let { return@withContext it }
        val file = File(context.cacheDir, "osm/$key.png")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < WEEK
        val bytes = (if (fresh) runCatching { file.readBytes() }.getOrNull() else null)
            ?: downloads.withPermit { download(context, key) }?.also { b -> runCatching { file.parentFile?.mkdirs(); file.writeBytes(b) } }
            ?: runCatching { file.readBytes() }.getOrNull()
        bytes?.let { b -> BitmapFactory.decodeByteArray(b, 0, b.size)?.asImageBitmap() }?.also { memory.put(key, it) }
    }

    private fun download(context: Context, key: String): ByteArray? = runCatching {
        val connection = URL("https://tile.openstreetmap.org/$key.png").openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", "ArmyKnife/${appVersion(context)} (${context.packageName}; Android)")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun appVersion(context: Context) =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
}
