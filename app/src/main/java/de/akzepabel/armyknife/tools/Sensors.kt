package de.akzepabel.armyknife.tools

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.activity.compose.LocalActivity
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/** One sensor reading, copied out of the reused SensorEvent. */
class Reading(val values: FloatArray, val accuracy: Int, val timestamp: Long)

/**
 * Readings from one sensor type while collected; unregisters when collection stops, so sensors
 * run only while their screen is visible. Emits nothing if the device lacks the sensor.
 */
fun sensorReadings(context: Context, type: Int, rate: Int = SensorManager.SENSOR_DELAY_GAME): Flow<Reading> = callbackFlow {
    val sm = context.getSystemService(SensorManager::class.java)
    val sensor = sm.getDefaultSensor(type)
    if (sensor == null) {
        awaitClose()
        return@callbackFlow
    }
    var accuracy = SensorManager.SENSOR_STATUS_ACCURACY_HIGH
    val listener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            trySend(Reading(event.values.copyOf(), accuracy, event.timestamp))
        }

        override fun onAccuracyChanged(s: Sensor, a: Int) {
            accuracy = a
        }
    }
    sm.registerListener(listener, sensor, rate)
    awaitClose { sm.unregisterListener(listener) }
}

fun hasSensor(context: Context, type: Int) = context.getSystemService(SensorManager::class.java).getDefaultSensor(type) != null

/** Keeps the screen on while the calling composable is shown. */
@Composable
fun KeepScreenOn() {
    val activity = LocalActivity.current ?: return
    DisposableEffect(activity) {
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

/** Smallest signed difference a − b between two angles in degrees, in (−180, 180]. */
fun angleDelta(a: Float, b: Float): Float {
    var d = (a - b) % 360f
    if (d > 180f) d -= 360f
    if (d <= -180f) d += 360f
    return d
}
