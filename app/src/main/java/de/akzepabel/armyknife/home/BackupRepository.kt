package de.akzepabel.armyknife.home

import android.app.LocaleManager
import android.content.Context
import android.os.Build
import android.os.LocaleList
import de.akzepabel.armyknife.AppTheme
import de.akzepabel.armyknife.AppLanguage
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.calculator.CalculatorStore
import de.akzepabel.armyknife.tools.calculator.ModesStore
import de.akzepabel.armyknife.tools.colour.ColourStore
import de.akzepabel.armyknife.tools.converter.ConverterStore
import de.akzepabel.armyknife.tools.counter.CounterStore
import de.akzepabel.armyknife.tools.dates.DatesStore
import de.akzepabel.armyknife.tools.decide.DecideStore
import de.akzepabel.armyknife.tools.flashlight.TorchController
import de.akzepabel.armyknife.tools.kitchen.KitchenStore
import de.akzepabel.armyknife.tools.money.CurrencyRates
import de.akzepabel.armyknife.tools.money.MoneyStore
import de.akzepabel.armyknife.tools.spot.SpotStore
import de.akzepabel.armyknife.tools.sun.SunStore
import de.akzepabel.armyknife.tools.timer.TimerRepository
import de.akzepabel.armyknife.tools.worldclock.WorldClockStore
import de.akzepabel.armyknife.ui.components.Vibration
import kotlinx.coroutines.flow.first
import org.json.JSONArray

internal class BackupRepository(private val context: Context) {
    private val home = HomeSettings(context)

    suspend fun snapshot(): Map<String, Map<String, Map<String, Any>>> {
        val layout = home.layout.first()
        return BackupFormat.groups.associate { group ->
            group.id to group.files.mapValues { (file, keys) ->
                if (file == "home") mapOf(
                    "order" to layout.order.joinToString(",") { it.id },
                    "hidden" to JSONArray(layout.hidden.map { it.id }),
                    "mode" to layout.mode.name,
                    "sections" to layout.sections.joinToString(",") { it.id },
                ) else if (file == "language") AppLanguage.current(context).tag?.let { mapOf("tag" to it) } ?: emptyMap()
                else {
                    val all = context.getSharedPreferences(file, Context.MODE_PRIVATE).all
                    keys.mapNotNull { key -> all[key]?.let { key to it } }.toMap()
                }
            }
        }
    }

    suspend fun apply(parsed: Map<String, Map<String, Map<String, Any>>>, selected: Set<String>, replace: Boolean) {
        require(selected.all { it in parsed })
        val merged = BackupFormat.combine(snapshot(), parsed, selected, replace)
        merged.values.forEach { files -> files.forEach { (file, values) ->
            if (file == "home") {
                val old = home.layout.first()
                val next = HomeLayout.fromStored(values["order"] as? String ?: old.order.joinToString(",") { it.id },
                    (values["hidden"] as? JSONArray)?.let { array -> (0 until array.length()).map { array.getString(it) }.toSet() } ?: old.hidden.map { it.id }.toSet(),
                    values["mode"] as? String ?: old.mode.name,
                    sections = values["sections"] as? String ?: old.sections.joinToString(",") { it.id })
                home.save(next)
                home.setMode(next.mode)
            } else {
                val prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE)
                val editor = prefs.edit()
                if (replace) BackupFormat.groups.first { group -> file in group.files }.files.getValue(file).forEach(editor::remove)
                values.forEach { (key, value) -> when {
                    (file to key) in BackupFormat.floatFields -> editor.putFloat(key, (value as Number).toFloat())
                    (file to key) in BackupFormat.longFields -> editor.putLong(key, (value as Number).toLong())
                    value is Number -> editor.putInt(key, value.toInt())
                    value is String -> editor.putString(key, value)
                    value is Boolean -> editor.putBoolean(key, value)
                } }
                check(editor.commit())
            }
        } }
        // Stores retain StateFlows while the app stays open. Re-read them after writing preferences.
        if ("spots" in selected) SpotStore.init(context)
        if ("counters" in selected) CounterStore.init(context)
        if ("decide" in selected) DecideStore.init(context)
        if ("timers" in selected) { TimerRepository.init(context); TimerRepository.resync() }
        if ("worldclock" in selected) WorldClockStore.init(context)
        if ("appearance" in selected) {
            AppTheme.init(context)
            AppTheme.set(AppTheme.mode.value)
            if (Build.VERSION.SDK_INT >= 33) {
                val tag = merged["appearance"]?.get("language")?.get("tag") as? String ?: ""
                context.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(tag)
            }
        }
        if ("settings" in selected) {
            Vibration.init(context); LocationSettings.init(context); CurrencyRates.init(context)
            TorchController.reloadSettings(); DatesStore.init(context); de.akzepabel.armyknife.widgets.TodayWidget.refresh(context); SunStore.init(context)
            CalculatorStore.init(context); ModesStore.reloadSettings(context); ConverterStore.init(context)
            MoneyStore.init(context); KitchenStore.init(context); ColourStore.init(context)
            de.akzepabel.armyknife.tools.flashlight.SignStore.init(context)
        }
    }
}
