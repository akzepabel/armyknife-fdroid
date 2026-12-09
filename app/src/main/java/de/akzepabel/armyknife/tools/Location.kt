package de.akzepabel.armyknife.tools

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

fun hasLocationPermission(context: Context) =
    context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Precise or approximate: enough for the phone's last known position, as "Here" in Sun takes it. */
fun hasAnyLocationPermission(context: Context) = hasLocationPermission(context) ||
    context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

/** Milliseconds since the fix was taken. */
fun Location.ageMillis() = SystemClock.elapsedRealtime() - elapsedRealtimeNanos / 1_000_000

/** Whether network location may be requested while a location tool is open. */
object LocationSettings {
    private lateinit var prefs: SharedPreferences
    private val _network = MutableStateFlow(false)
    val network: StateFlow<Boolean> = _network.asStateFlow()
    private val _address = MutableStateFlow(false)
    /** Whether Emergency looks up the street address online on its own (it always can on a tap). */
    val address: StateFlow<Boolean> = _address.asStateFlow()
    private val _sunMap = MutableStateFlow(false)
    /** Whether the Sun tool's sun path loads the street map on its own (it always can on a tap). */
    val sunMap: StateFlow<Boolean> = _sunMap.asStateFlow()

    fun init(context: Context) {
        prefs = context.getSharedPreferences("location", Context.MODE_PRIVATE)
        _network.value = prefs.getBoolean("network", false)
        _address.value = prefs.getBoolean("address", false)
        _sunMap.value = prefs.getBoolean("sun_map", false)
    }

    fun setNetwork(on: Boolean) {
        _network.value = on
        prefs.edit { putBoolean("network", on) }
    }

    fun setAddress(on: Boolean) {
        _address.value = on
        prefs.edit { putBoolean("address", on) }
    }

    fun setSunMap(on: Boolean) {
        _sunMap.value = on
        prefs.edit { putBoolean("sun_map", on) }
    }
}

/** The newest cached fix from any provider, without requesting a new one. */
@SuppressLint("MissingPermission")
fun freshestKnownLocation(context: Context): Location? = runCatching {
    if (!hasAnyLocationPermission(context)) return@runCatching null
    val manager = context.getSystemService(LocationManager::class.java) ?: return@runCatching null
    manager.getProviders(false).mapNotNull { provider ->
        runCatching { manager.getLastKnownLocation(provider) }.getOrNull()
    }.maxByOrNull { it.elapsedRealtimeNanos }
}.getOrNull()

/**
 * Keep a recent GPS fix ahead of newer fixes from other providers, and a recent fix ahead of a
 * newer one that is much coarser (a passive Wi-Fi or cell fix that would throw the position about).
 */
internal fun shouldUseFix(
    currentProvider: String?, currentAt: Long?, incomingProvider: String?, incomingAt: Long, now: Long,
    currentAccuracy: Float? = null, incomingAccuracy: Float? = null,
): Boolean {
    if (currentAt == null) return true
    val recent = now - currentAt < 30_000_000_000L
    if (currentProvider == LocationManager.GPS_PROVIDER && incomingProvider != LocationManager.GPS_PROVIDER && recent) return false
    if (recent && currentAccuracy != null && incomingAccuracy != null && incomingAccuracy > currentAccuracy * 2 + 10f) return false
    return incomingAt > currentAt
}

/**
 * Whether the app may use location and whether it is switched on, kept current when
 * the user comes back from the system settings. [request] asks for access (the first time) or
 * opens the app's settings (after a refusal); [openLocationSettings] is for location switched off.
 */
class LocationAccess(
    val allowed: Boolean,
    val denied: Boolean,
    val gpsOn: Boolean,
    val request: () -> Unit,
    val openLocationSettings: () -> Unit,
)

@Composable
fun rememberLocationAccess(): LocationAccess {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(LocationManager::class.java) }
    fun gps() = manager?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true
    var allowed by remember { mutableStateOf(hasLocationPermission(context)) }
    var denied by rememberSaveable { mutableStateOf(false) }
    var gpsOn by remember { mutableStateOf(gps()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        allowed = hasLocationPermission(context)
        denied = !allowed
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        allowed = hasLocationPermission(context)
        if (allowed) denied = false
        gpsOn = gps()
    }
    // Location switched in the quick settings doesn't pause the app.
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) { gpsOn = gps() }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION), ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }
    return LocationAccess(
        allowed = allowed,
        denied = denied,
        gpsOn = gpsOn,
        request = {
            if (denied) {
                context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            } else {
                launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            }
        },
        openLocationSettings = { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
    )
}

/**
 * A recent cached fix shows at once. While composed, GPS and passive updates arrive; network
 * updates are requested only when enabled in settings. A recent GPS fix takes priority.
 */
@Composable
fun rememberGpsFix(access: LocationAccess): Location? {
    val context = LocalContext.current
    val network by LocationSettings.network.collectAsState()
    var fix by remember { mutableStateOf<Location?>(null) }
    if (access.allowed && access.gpsOn) {
        DisposableEffect(network) {
            val manager = context.getSystemService(LocationManager::class.java)
            fun accept(location: Location) {
                val current = fix
                if (shouldUseFix(
                        current?.provider, current?.elapsedRealtimeNanos, location.provider, location.elapsedRealtimeNanos, SystemClock.elapsedRealtimeNanos(),
                        current?.takeIf { it.hasAccuracy() }?.accuracy, location.takeIf { it.hasAccuracy() }?.accuracy,
                    )
                ) fix = location
            }
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) { accept(location) }
                override fun onProviderEnabled(provider: String) {}
                override fun onProviderDisabled(provider: String) {}
                @Deprecated("Still called below Android 10") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            }
            @SuppressLint("MissingPermission")
            fun start() {
                freshestKnownLocation(context)?.takeIf { it.ageMillis() < 120_000 }?.let(::accept)
                runCatching { manager?.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, listener, Looper.getMainLooper()) }
                runCatching { manager?.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 0L, 0f, listener, Looper.getMainLooper()) }
                if (network && manager != null) {
                    fun requestIfEnabled(provider: String) {
                        runCatching {
                            if (provider in manager.allProviders && manager.isProviderEnabled(provider)) {
                                manager.requestLocationUpdates(provider, 1000L, 0f, listener, Looper.getMainLooper())
                            }
                        }
                    }
                    requestIfEnabled(LocationManager.NETWORK_PROVIDER)
                    if (Build.VERSION.SDK_INT >= 31) requestIfEnabled(LocationManager.FUSED_PROVIDER)
                }
            }
            runCatching { start() }
            onDispose { runCatching { manager?.removeUpdates(listener) } }
        }
    }
    return fix
}

/** Seconds since [fix], ticking along each second while there is one. */
@Composable
fun rememberFixAge(fix: Location?): Long {
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(fix != null) {
        while (fix != null) { now = SystemClock.elapsedRealtime(); delay(1000) }
    }
    return fix?.let { ((now - it.elapsedRealtimeNanos / 1_000_000) / 1000).coerceAtLeast(0) } ?: 0
}
