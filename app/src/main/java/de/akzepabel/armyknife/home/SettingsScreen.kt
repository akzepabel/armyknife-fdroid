package de.akzepabel.armyknife.home

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.AppLanguage
import de.akzepabel.armyknife.AppTheme
import de.akzepabel.armyknife.CrashLogStore
import de.akzepabel.armyknife.Feedback
import de.akzepabel.armyknife.R
import java.io.File
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.hasAnyLocationPermission
import de.akzepabel.armyknife.tools.lookup.UnicodeFonts
import de.akzepabel.armyknife.tools.money.CurrencyRates
import de.akzepabel.armyknife.tools.timer.TimerSound
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ToolPicture
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Where the settings' sub-pages are; each is a route of its own, so other screens can link to one. */
object SettingsRoutes {
    const val MAIN = "settings"
    const val TOOLS = "settings/tools"
    const val TIMER_SOUND = "settings/timer-sound"
    const val UNICODE_FONT = "settings/unicode-font"
    const val LICENCES = "settings/licences"
    const val WHATS_NEW = "settings/whats-new"
    const val BACKUP = "settings/backup"
}

/**
 * The app's settings in groups: Home, General, one row per tool that has settings, Internet (all
 * that can go online, in one place) and About. A setting with a switch or a few segments sits in its
 * group; anything bigger is a row showing its current value that opens its own page ([onOpen]).
 * Every setting is saved at once, so leaving by Done or the back gesture keeps it.
 */
@Composable
fun SettingsScreen(layout: HomeLayout, onDone: () -> Unit, onOpen: (String) -> Unit, onOrderMode: (HomeOrder) -> Unit) {
    val context = LocalContext.current
    val pm = context.packageManager
    Column(
        Modifier
            .fillMaxSize()
            .background(appColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
    ) {
        Row(Modifier.padding(start = 4.dp, bottom = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.settings), style = AppType.headline.copy(fontSize = AppType.headline.fontSize * 0.82f), color = appColors.text, modifier = Modifier.weight(1f))
            PillButton(stringResource(R.string.action_done), onDone, height = 44.dp)
        }

        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(24.dp)) {
            val supported = Tool.entries.count { it.isSupported(pm) }
            val shown = layout.visible { it.isSupported(pm) }.size
            SettingsGroup(stringResource(R.string.settings_home)) {
                SettingSegmentRow(stringResource(R.string.settings_order), HomeOrder.entries, layout.mode, onOrderMode) {
                    stringResource(if (it == HomeOrder.MANUAL) R.string.settings_order_manual else R.string.settings_order_recent)
                }
                SettingDivider()
                SettingNavRow(
                    stringResource(R.string.settings_arrange),
                    value = stringResource(R.string.settings_arrange_count, shown, supported),
                    onClick = { onOpen(SettingsRoutes.TOOLS) },
                )
            }

            SettingsGroup(stringResource(R.string.settings_general)) {
                ThemeRow()
                SettingDivider()
                LanguageRow()
                SettingDivider()
                val always by Vibration.always.collectAsStateWithLifecycle()
                SettingSwitchRow(stringResource(R.string.vibration_setting), stringResource(R.string.vibration_setting_hint), always, Vibration::setAlways)
                SettingDivider()
                AboutActionRow(stringResource(R.string.backup_title)) { onOpen(SettingsRoutes.BACKUP) }
            }

            SettingsGroup(stringResource(R.string.settings_tools)) {
                var sound by remember { mutableStateOf(TimerSound.get(context)) }
                // back from the sound's page: show what was picked there
                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { sound = TimerSound.get(context) }
                SettingNavRow(
                    stringResource(R.string.timer_sound),
                    value = stringResource(sound.label),
                    picture = Tool.TIMER.picture,
                    onClick = { onOpen(SettingsRoutes.TIMER_SOUND) },
                )
                SunWidgetLocationRow()
            }

            SettingsGroup(stringResource(R.string.settings_internet)) {
                CurrencyRow()
                SettingDivider()
                val network by LocationSettings.network.collectAsStateWithLifecycle()
                SettingSwitchRow(stringResource(R.string.location_network_setting), stringResource(R.string.location_network_setting_hint), network, LocationSettings::setNetwork)
                SettingDivider()
                val address by LocationSettings.address.collectAsStateWithLifecycle()
                SettingSwitchRow(stringResource(R.string.location_address_setting), stringResource(R.string.location_address_setting_hint), address, LocationSettings::setAddress)
                SettingDivider()
                val sunMap by LocationSettings.sunMap.collectAsStateWithLifecycle()
                SettingSwitchRow(stringResource(R.string.sun_map_setting), stringResource(R.string.sun_map_setting_hint), sunMap, LocationSettings::setSunMap)
                SettingDivider()
                val font by UnicodeFonts.state(context).collectAsStateWithLifecycle()
                SettingNavRow(
                    stringResource(R.string.unicode_font),
                    hint = stringResource(R.string.unicode_font_row_hint),
                    value = when (val s = font) {
                        is UnicodeFonts.State.Loading -> stringResource(R.string.unicode_font_loading, (100 * s.done / UnicodeFonts.totalBytes).toInt())
                        UnicodeFonts.State.Installed -> stringResource(R.string.unicode_font_installed, unicodeFontMegabytes())
                        else -> stringResource(R.string.unicode_font_absent)
                    },
                    onClick = { onOpen(SettingsRoutes.UNICODE_FONT) },
                )
            }

            AboutGroup(onOpen)
        }
    }
}

/** A heading over one card holding the group's rows; put [SettingDivider]s between them. */
@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Overline(title)
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(appColors.surface), content = content)
    }
}

@Composable
private fun SettingDivider() {
    Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(appColors.outline))
}

private val RowTitle @Composable get() = AppType.tileTitle.copy(fontSize = AppType.tileTitle.fontSize * 0.95f)
private val RowHint @Composable get() = AppType.body.copy(fontSize = 14.sp, lineHeight = 19.sp)

/** A row that opens a page of its own, showing the setting's current [value] at its end. */
@Composable
private fun SettingNavRow(title: String, value: String, onClick: () -> Unit, hint: String? = null, @DrawableRes picture: Int? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp)
            .pressable(label = title, onClick = onClick)
            .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null) {
            ToolPicture(picture, 32.dp)
            Box(Modifier.size(12.dp))
        }
        // the value under the title, not beside it: at large font sizes both stay on one line each
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = RowTitle, color = appColors.text)
            if (hint != null) Text(hint, style = RowHint, color = appColors.muted)
            Text(value, style = RowHint, color = appColors.text)
        }
        Icon(AppIcons.Chevron, null, Modifier.padding(start = 4.dp).size(20.dp), tint = appColors.muted)
    }
}

/** A switch with its title and what it does; [extra] adds a line of state under the hint. */
@Composable
private fun SettingSwitchRow(title: String, hint: String, checked: Boolean, onChange: (Boolean) -> Unit, extra: String? = null, @DrawableRes picture: Int? = null) {
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (picture != null) {
            ToolPicture(picture, 32.dp)
            Box(Modifier.size(12.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = RowTitle, color = appColors.text)
            Text(hint, style = RowHint, color = appColors.muted)
            if (extra != null) Text(extra, style = AppType.small, color = appColors.text)
        }
        AppSwitch(checked = checked, onCheckedChange = onChange, label = title, width = 56.dp, height = 34.dp)
    }
}

/** A title over full-width segments, for choices of two or three. */
@Composable
private fun <T> SettingSegmentRow(title: String, options: List<T>, selected: T, onSelect: (T) -> Unit, label: @Composable (T) -> String) {
    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = RowTitle, color = appColors.text)
        Segmented(options = options, selected = selected, onSelect = onSelect, label = label, modifier = Modifier.fillMaxWidth())
    }
}

/** Light, dark, or whatever the phone uses. Applies at once. */
@Composable
private fun ThemeRow() {
    val current by AppTheme.mode.collectAsStateWithLifecycle()
    SettingSegmentRow(stringResource(R.string.theme), AppTheme.entries, current, { if (it != current) AppTheme.set(it) }) { stringResource(it.label) }
}

/** English, German, or whatever the phone uses. Choosing one restarts the screen in that language. */
@Composable
private fun LanguageRow() {
    val activity = LocalActivity.current ?: return
    val current = remember { AppLanguage.current(activity) }
    SettingSegmentRow(stringResource(R.string.language), AppLanguage.entries, current, { if (it != current) AppLanguage.set(activity, it) }) { stringResource(it.label) }
}

/** Currencies in Money: off until switched on here; once on, says how fresh the rates are. */
@Composable
private fun CurrencyRow() {
    val enabled by CurrencyRates.enabled.collectAsStateWithLifecycle()
    val rates by CurrencyRates.rates.collectAsStateWithLifecycle()
    val status by CurrencyRates.status.collectAsStateWithLifecycle()
    val line = if (!enabled) null else {
        val day = rates?.date?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))
        when {
            status == CurrencyRates.Status.Loading -> stringResource(R.string.currency_loading)
            status == CurrencyRates.Status.Failed && day == null -> stringResource(R.string.currency_failed)
            status == CurrencyRates.Status.Failed -> stringResource(R.string.currency_rates_offline, day!!)
            day != null -> stringResource(R.string.currency_rates_of, day)
            else -> null
        }
    }
    SettingSwitchRow(stringResource(R.string.currency_setting), stringResource(R.string.currency_setting_hint), enabled, CurrencyRates::setEnabled, extra = line)
}

/**
 * "Here" in the Sun widget while the app is closed. The switch is the background location
 * permission itself, from Android 10 on (before, the foreground one already covers the widget).
 * On asks for location first if the app hasn't got it, then for "Allow all the time" (from
 * Android 11 on the system's own page). After a refusal, and to switch it off, it opens the app's
 * system settings, as the app can't ask again or give a permission back itself.
 */
@Composable
private fun SunWidgetLocationRow() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
    val context = LocalContext.current
    fun granted() = context.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED
    var on by remember { mutableStateOf(granted()) }
    var refused by rememberSaveable { mutableStateOf(false) }
    val background = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        on = granted()
        refused = !on
    }
    val foreground = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (hasAnyLocationPermission(context)) background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION) else refused = true
    }
    // back from the system settings: show what was chosen there
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        on = granted()
        if (on) refused = false
    }
    SettingDivider()
    SettingSwitchRow(
        stringResource(R.string.sun_widget_location_setting),
        stringResource(R.string.sun_widget_location_setting_hint),
        on,
        onChange = { want ->
            when {
                !want || refused -> context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                !hasAnyLocationPermission(context) -> foreground.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                else -> background.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
            }
        },
        picture = Tool.SUN.picture,
    )
}

/** The app's version, and the open-source licences of what it ships. */
@Composable
private fun AboutGroup(onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val version = remember { runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty() }
    val logs = remember { CrashLogStore(File(context.filesDir, "crashes")) }
    var hasCrash by remember { mutableStateOf(logs.newest() != null) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { hasCrash = logs.newest() != null }
    SettingsGroup(stringResource(R.string.about)) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.about_version, stringResource(R.string.app_name), version), style = RowTitle, color = appColors.text)
        }
        SettingDivider()
        AboutActionRow(stringResource(R.string.whats_new)) { onOpen(SettingsRoutes.WHATS_NEW) }
        SettingDivider()
        val feedback = stringResource(R.string.feedback)
        AboutActionRow(feedback) { Feedback.mail(context, feedback, Feedback.feedbackBody(context)) }
        if (hasCrash) {
            SettingDivider()
            val crash = stringResource(R.string.send_crash_log)
            AboutActionRow(crash) {
                val body = logs.newest()?.readText().orEmpty()
                if (body.isNotEmpty() && Feedback.mail(context, crash, body)) {
                    logs.clear()
                    hasCrash = false
                }
            }
        }
        SettingDivider()
        AboutActionRow(stringResource(R.string.licences)) { onOpen(SettingsRoutes.LICENCES) }
    }
}

@Composable
private fun AboutActionRow(title: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp)
        .pressable(label = title, onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = AppType.body, color = appColors.text, modifier = Modifier.weight(1f))
        Icon(AppIcons.Chevron, null, Modifier.padding(start = 4.dp).size(20.dp), tint = appColors.muted)
    }
}
