package de.akzepabel.armyknife

import android.app.Application
import android.content.Context
import de.akzepabel.armyknife.tools.calculator.CalculatorStore
import de.akzepabel.armyknife.tools.calculator.ModesStore
import de.akzepabel.armyknife.tools.converter.ConverterStore
import de.akzepabel.armyknife.tools.money.CurrencyRates
import de.akzepabel.armyknife.tools.money.MoneyStore
import de.akzepabel.armyknife.tools.counter.CounterStore
import de.akzepabel.armyknife.tools.decide.DecideStore
import de.akzepabel.armyknife.tools.flashlight.TorchController
import de.akzepabel.armyknife.tools.stopwatch.StopwatchStore
import de.akzepabel.armyknife.tools.timer.TimerRepository
import de.akzepabel.armyknife.tools.worldclock.WorldClockStore
import de.akzepabel.armyknife.tools.dates.DatesStore
import de.akzepabel.armyknife.tools.spot.SpotStore
import de.akzepabel.armyknife.tools.sun.SunStore
import de.akzepabel.armyknife.tools.LocationSettings
import de.akzepabel.armyknife.tools.kitchen.KitchenStore
import de.akzepabel.armyknife.tools.colour.ColourStore
import de.akzepabel.armyknife.ui.components.Vibration

class ArmyKnifeApplication : Application() {
    override fun attachBaseContext(base: Context) = super.attachBaseContext(AppLanguage.wrap(base))

    override fun onCreate() {
        super.onCreate()
        installCrashLogger(this)
        AppTheme.init(this)
        LocationSettings.init(this)
        Vibration.init(this)
        CalculatorStore.init(this)
        CurrencyRates.init(this)
        MoneyStore.init(this)
        ModesStore.init(this)
        ConverterStore.init(this)
        StopwatchStore.init(this)
        TimerRepository.init(this)
        TorchController.init(this)
        de.akzepabel.armyknife.tools.flashlight.SignStore.init(this)
        CounterStore.init(this)
        DecideStore.init(this)
        WorldClockStore.init(this)
        DatesStore.init(this)
        SpotStore.init(this)
        SunStore.init(this)
        KitchenStore.init(this)
        ColourStore.init(this)
    }
}
