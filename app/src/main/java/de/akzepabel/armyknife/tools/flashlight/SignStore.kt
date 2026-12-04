package de.akzepabel.armyknife.tools.flashlight

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

/** A sign's colours: text on background. */
enum class SignColors(val id: String, val background: Color, val text: Color) {
    BlackOnWhite("bw", Color.White, Color.Black),
    WhiteOnBlack("wb", Color.Black, Color.White),
    YellowOnBlack("yb", Color.Black, Color(0xFFFFD60A)),
    WhiteOnRed("wr", Color(0xFFC1121F), Color.White);

    companion object {
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: BlackOnWhite
    }
}

/** Laufschrift speeds, in characters per second (roughly; a character is taken as 0.6 em wide). */
enum class SignSpeed(val id: Int, val charsPerSecond: Float) {
    Slow(1, 2.5f), Medium(2, 4f), Fast(3, 6.5f);

    companion object {
        fun fromId(id: Int) = entries.firstOrNull { it.id == id } ?: Medium
    }
}

data class SignState(
    val text: String = "",
    val colors: SignColors = SignColors.BlackOnWhite,
    val scroll: Boolean = false,
    val speed: SignSpeed = SignSpeed.Medium,
    val recent: List<String> = emptyList(),
)

/** The sign's text, look and last texts, kept on the phone only. */
object SignStore {
    const val MAX_RECENT = 8
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(SignState())
    val state: StateFlow<SignState> = _state.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("sign", Context.MODE_PRIVATE)
        reload()
    }

    /** Reads the prefs again (after a backup import). */
    fun reload() {
        val recent = runCatching {
            JSONArray(prefs.getString("recent", "[]")).let { a -> (0 until a.length()).map { a.getString(it) } }
        }.getOrDefault(emptyList())
        _state.value = SignState(
            text = prefs.getString("text", null) ?: recent.firstOrNull().orEmpty(),
            colors = SignColors.fromId(prefs.getString("pair", null)),
            scroll = prefs.getBoolean("scroll", false),
            speed = SignSpeed.fromId(prefs.getInt("speed", SignSpeed.Medium.id)),
            recent = recent,
        )
    }

    fun setText(text: String) = update(_state.value.copy(text = text))
    fun setColors(colors: SignColors) = update(_state.value.copy(colors = colors))
    fun setScroll(scroll: Boolean) = update(_state.value.copy(scroll = scroll))
    fun setSpeed(speed: SignSpeed) = update(_state.value.copy(speed = speed))
    fun remove(text: String) = update(_state.value.let { it.copy(recent = it.recent - text) })

    /** Called when the sign is shown: puts its text first among the recent ones. */
    fun shown() = update(_state.value.let { s ->
        val t = s.text.trim()
        if (t.isEmpty()) s else s.copy(recent = (listOf(t) + s.recent.filter { it != t }).take(MAX_RECENT))
    })

    private fun update(s: SignState) {
        _state.value = s
        prefs.edit {
            putString("text", s.text)
            putString("pair", s.colors.id)
            putBoolean("scroll", s.scroll)
            putInt("speed", s.speed.id)
            putString("recent", JSONArray(s.recent).toString())
        }
    }
}
