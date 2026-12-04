package de.akzepabel.armyknife.tools.flashlight

import androidx.core.content.edit
import android.os.SystemClock
import android.annotation.SuppressLint
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.quicksettings.TileService
import android.content.ComponentName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class TorchMode { Steady, Strobe, Sos }

data class TorchState(
    val available: Boolean = false,
    val on: Boolean = false,
    /** 0-based step of [BRIGHTNESS_STEPS]; ignored when [dimmable] is false. */
    val step: Int = BRIGHTNESS_STEPS - 2,
    val dimmable: Boolean = false,
    val mode: TorchMode = TorchMode.Steady,
    /** Flashes a second in strobe mode. */
    val strobeHz: Int = 5,
    /** Minutes after which the torch switches itself off; 0: never. */
    val autoOffMinutes: Int = 0,
    /** When it will switch itself off (elapsedRealtime), while on with [autoOffMinutes]. */
    val offAt: Long? = null,
)

val AUTO_OFF_CHOICES = listOf(0, 5, 10, 30)
val STROBE_HZ = 1..15

const val BRIGHTNESS_STEPS = 5

/**
 * The LED torch, shared by the Flashlight tool, the home switch and the Quick Settings tile.
 * Follows the system torch too, so turning it off from the system panel is reflected here.
 */
@SuppressLint("StaticFieldLeak") // Holds only the application context.
object TorchController {
    private lateinit var app: Context
    private var cameraId: String? = null
    private var maxLevel = 1
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var pattern: Job? = null
    private var autoOff: Job? = null
    private lateinit var prefs: android.content.SharedPreferences
    /** True while a strobe/SOS pattern is driving the LED, so its blinks don't read as "off". */
    private var patternRunning = false
    /** True while a signal (Morse) drives the LED, so its blinks don't read as the torch going on. */
    private var signalling = false
    private var signalEnd: Job? = null

    private val _state = MutableStateFlow(TorchState())
    val state: StateFlow<TorchState> = _state.asStateFlow()

    private val camera get() = app.getSystemService(CameraManager::class.java)

    fun init(context: Context) {
        app = context.applicationContext
        prefs = app.getSharedPreferences("torch", Context.MODE_PRIVATE)
        _state.update {
            it.copy(
                strobeHz = prefs.getInt("strobe_hz", 5).coerceIn(STROBE_HZ),
                autoOffMinutes = prefs.getInt("auto_off", 0).takeIf { m -> m in AUTO_OFF_CHOICES } ?: 0,
            )
        }
        cameraId = runCatching {
            camera.cameraIdList.firstOrNull { id ->
                val c = camera.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
        val id = cameraId ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            maxLevel = camera.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1
        }
        _state.update { it.copy(available = true, dimmable = maxLevel > 1) }
        camera.registerTorchCallback(
            object : CameraManager.TorchCallback() {
                override fun onTorchModeChanged(changedId: String, enabled: Boolean) {
                    if (changedId != id || patternRunning || signalling) return
                    if (_state.value.on != enabled) {
                        _state.update { it.copy(on = enabled) }
                        scheduleAutoOff()
                        refreshTile()
                    }
                }
            },
            Handler(Looper.getMainLooper()),
        )
    }

    /** Re-read preferences without registering another camera callback. */
    fun reloadSettings() {
        _state.update { it.copy(
            strobeHz = prefs.getInt("strobe_hz", 5).coerceIn(STROBE_HZ),
            autoOffMinutes = prefs.getInt("auto_off", 0).takeIf { m -> m in AUTO_OFF_CHOICES } ?: 0,
        ) }
    }

    fun toggle() = setOn(!_state.value.on)

    fun setOn(on: Boolean) {
        if (!_state.value.available) return
        _state.update { it.copy(on = on) }
        apply()
        scheduleAutoOff()
        refreshTile()
    }

    /**
     * Drives the LED directly for a signal (Morse) while the torch itself is off; the torch's own
     * state is left alone, so a signal never leaves it on.
     */
    fun signal(on: Boolean) {
        if (!_state.value.available || _state.value.on) return
        signalEnd?.cancel()
        signalling = true
        led(on)
    }

    /** After a signal: the LED off, then the system torch followed again. */
    fun endSignal() {
        if (!signalling) return
        led(false)
        // the callbacks for the last blinks arrive later on the main thread; let them pass first
        signalEnd = scope.launch {
            delay(500)
            signalling = false
        }
    }

    fun setStrobeHz(hz: Int) {
        _state.update { it.copy(strobeHz = hz.coerceIn(STROBE_HZ)) }
        prefs.edit { putInt("strobe_hz", _state.value.strobeHz) }
        if (_state.value.on && _state.value.mode == TorchMode.Strobe) apply()
    }

    fun setAutoOff(minutes: Int) {
        _state.update { it.copy(autoOffMinutes = minutes) }
        prefs.edit { putInt("auto_off", minutes) }
        scheduleAutoOff()
    }

    /** While on, counts down to switching off by itself, so a forgotten torch doesn't drain the battery. */
    private fun scheduleAutoOff() {
        autoOff?.cancel()
        val s = _state.value
        if (!s.on || s.autoOffMinutes == 0) {
            if (s.offAt != null) _state.update { it.copy(offAt = null) }
            return
        }
        val ms = s.autoOffMinutes * 60_000L
        _state.update { it.copy(offAt = SystemClock.elapsedRealtime() + ms) }
        autoOff = scope.launch {
            delay(ms)
            setOn(false)
        }
    }

    fun setStep(step: Int) {
        _state.update { it.copy(step = step.coerceIn(0, BRIGHTNESS_STEPS - 1)) }
        if (_state.value.on) apply()
    }

    fun setMode(mode: TorchMode) {
        _state.update { it.copy(mode = mode) }
        if (_state.value.on) apply()
    }

    private fun apply() {
        pattern?.cancel()
        patternRunning = false
        val s = _state.value
        if (!s.on) {
            led(false)
            return
        }
        when (s.mode) {
            TorchMode.Steady -> led(true)
            TorchMode.Strobe -> (1000L / s.strobeHz).let { period -> blink(listOf((period * 2 / 5).coerceAtLeast(20) to period * 3 / 5)) }
            TorchMode.Sos -> blink(sosPattern())
        }
    }

    /** Repeats (on, off) millisecond pairs until the mode changes or the torch goes off. */
    private fun blink(steps: List<Pair<Long, Long>>) {
        patternRunning = true
        pattern = scope.launch {
            while (isActive) {
                for ((on, off) in steps) {
                    led(true); delay(on)
                    led(false); delay(off)
                }
            }
        }
    }

    /**
     * SOS as the one signal it is (···−−−···), not three letters: every dot and dash a dot's
     * length apart, and a pause only before it repeats.
     */
    private fun sosPattern(): List<Pair<Long, Long>> {
        val dot = 200L
        val dash = 600L
        val elements = List(3) { dot } + List(3) { dash } + List(3) { dot }
        return elements.mapIndexed { i, on -> on to if (i == elements.lastIndex) 1400L else dot }
    }

    private fun led(on: Boolean) {
        val id = cameraId ?: return
        runCatching {
            if (on && maxLevel > 1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val level = ((_state.value.step + 1) * maxLevel / BRIGHTNESS_STEPS).coerceIn(1, maxLevel)
                camera.turnOnTorchWithStrengthLevel(id, level)
            } else {
                camera.setTorchMode(id, on)
            }
        }
    }

    private fun refreshTile() {
        TileService.requestListeningState(app, ComponentName(app, FlashlightTileService::class.java))
    }
}
