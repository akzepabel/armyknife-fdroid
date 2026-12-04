package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.os.Build
import android.util.Log
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * GNU Unifont for the characters no font on the phone draws: loaded on request from Settings,
 * checked against the release's hashes, kept in the app's files. A pixel font, but it has a shape for nearly every character.
 */
object UnicodeFonts {
    private class Part(val name: String, val sha256: String, val bytes: Long) {
        val url get() = "$BASE/$name"
    }

    private const val BASE = "https://ftp.gnu.org/gnu/unifont/unifont-17.0.05"
    private val Parts = listOf(
        // the Basic Multilingual Plane, then the planes above (hieroglyphs, cuneiform, Tangut …)
        Part("unifont-17.0.05.otf", "85701ab9b1e251ee16f4df00b13f22eac311d72b7dab427a7d975fe7f5064702", 5_321_628),
        Part("unifont_upper-17.0.05.otf", "f4fd6d5d752726d384feef175bb780c9f29382cd4941c9e1e6990d7c3822a090", 6_138_788),
    )

    val totalBytes: Long = Parts.sumOf { it.bytes }

    sealed interface State {
        data object Missing : State
        data class Loading(val done: Long) : State
        data object Installed : State
        data object Failed : State
    }

    private val _state = MutableStateFlow<State?>(null)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private fun dir(context: Context) = File(context.filesDir, "fonts")
    private fun file(context: Context, p: Part) = File(dir(context), p.name)

    fun installed(context: Context) = Parts.all { file(context, it).length() == it.bytes }

    fun state(context: Context): StateFlow<State?> {
        if (_state.value == null || _state.value == State.Missing || _state.value == State.Installed) {
            _state.value = if (installed(context)) State.Installed else State.Missing
        }
        return _state
    }

    /** Loads both files in the background; leaving Settings doesn't stop it. */
    fun download(context: Context) {
        if (job?.isActive == true) return
        val app = context.applicationContext
        _state.value = State.Loading(0)
        job = scope.launch {
            val ok = runCatching {
                dir(app).mkdirs()
                var before = 0L
                for (p in Parts) {
                    val target = file(app, p)
                    if (target.length() != p.bytes) fetch(p, target) { n -> _state.value = State.Loading(before + n) }
                    before += p.bytes
                }
            }.onFailure { Log.w("UnicodeFonts", "Download failed", it) }.isSuccess
            typeface = null
            _state.value = if (ok && installed(app)) State.Installed else State.Failed
        }
    }

    private suspend fun fetch(p: Part, target: File, progress: (Long) -> Unit) {
        val part = File(target.path + ".part")
        val digest = MessageDigest.getInstance("SHA-256")
        val connection = (URL(p.url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", "ArmyKnife (Android)")
        }
        try {
            connection.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buffer = ByteArray(64 * 1024)
                    var n = 0L
                    while (true) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                        digest.update(buffer, 0, read)
                        n += read
                        progress(n)
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
        val hash = digest.digest().joinToString("") { "%02x".format(it) }
        if (hash != p.sha256 || part.length() != p.bytes) {
            part.delete()
            error("${p.name}: unexpected file ($hash)")
        }
        if (!part.renameTo(target)) error("${p.name}: could not be saved")
    }

    fun delete(context: Context) {
        job?.cancel()
        dir(context).deleteRecursively()
        typeface = null
        synchronized(covered) { covered.clear() }
        _state.value = State.Missing
    }

    @Volatile private var typeface: Typeface? = null
    private val paint = Paint()
    private val covered = HashMap<Int, Boolean>()

    /**
     * Unifont's two files as one typeface; null when it isn't loaded. Before Android 10 a typeface
     * holds one file, so the plane of [cp] decides which.
     */
    fun typeface(context: Context, cp: Int = 0): Typeface? {
        if (!installed(context)) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            typeface?.let { return it }
            return runCatching {
                val families = Parts.map { FontFamily.Builder(Font.Builder(file(context, it)).build()).build() }
                Typeface.CustomFallbackBuilder(families[0]).addCustomFallback(families[1]).build()
            }.onFailure { Log.w("UnicodeFonts", "Unreadable font", it) }.getOrNull().also { typeface = it }
        }
        return runCatching { Typeface.createFromFile(file(context, Parts[if (cp < 0x10000) 0 else 1])) }.getOrNull()
    }

    /**
     * Whether [t] (from [typeface]) has a shape for [text]'s character. Asked only for those the
     * phone's fonts lack, which Android puts behind Unifont anyway.
     */
    fun has(t: Typeface, cp: Int, text: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return true
        return synchronized(covered) {
            covered.getOrPut(cp) { paint.typeface = t; paint.hasGlyph(text) }
        }
    }
}
