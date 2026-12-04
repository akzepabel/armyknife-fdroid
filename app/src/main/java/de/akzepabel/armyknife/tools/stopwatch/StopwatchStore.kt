package de.akzepabel.armyknife.tools.stopwatch

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Saved on every change, so a running stopwatch keeps running after the app is closed. Times are
 * elapsedRealtime, which resets at boot; a stopwatch left running across a reboot is cleared.
 */
@SuppressLint("StaticFieldLeak") // Holds only the application context.
object StopwatchStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private var bootCount = -1
    private val _state = MutableStateFlow(StopwatchState())
    val state: StateFlow<StopwatchState> = _state.asStateFlow()

    fun now() = SystemClock.elapsedRealtime()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = context.getSharedPreferences("stopwatch", Context.MODE_PRIVATE)
        bootCount = Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        StopwatchNotifier.createChannel(app)
        val started = prefs.getLong("startedAt", -1).takeIf { it >= 0 }
        val restored = StopwatchState(
            accumulatedMs = prefs.getLong("accumulated", 0),
            startedAt = started,
            laps = prefs.getString("laps", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() },
        )
        val previousBoot = prefs.getInt("boot_count", bootCount)
        set(restored.restored(now(), rebooted = previousBoot != bootCount))
    }

    fun toggle() = set(_state.value.let { if (it.running) it.stop(now()) else it.start(now()) })
    fun lap() = set(_state.value.lap(now()))
    fun reset() = set(StopwatchState())

    private fun set(s: StopwatchState) {
        _state.value = s
        StopwatchNotifier.update(app, s, now())
        prefs.edit {
            putInt("boot_count", bootCount)
            putLong("accumulated", s.accumulatedMs)
            putLong("startedAt", s.startedAt ?: -1)
            putString("laps", s.laps.joinToString(","))
        }
    }
}
