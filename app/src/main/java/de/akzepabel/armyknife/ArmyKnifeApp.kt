package de.akzepabel.armyknife

import de.akzepabel.armyknife.ui.components.CopiedBar
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Box
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalResources
import de.akzepabel.armyknife.tools.decide.historyText
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import androidx.navigation.navDeepLink
import de.akzepabel.armyknife.home.HomeGlance
import de.akzepabel.armyknife.home.HomeLayout
import de.akzepabel.armyknife.home.HomeScreen
import de.akzepabel.armyknife.home.HomeSettings
import de.akzepabel.armyknife.home.LicensesScreen
import de.akzepabel.armyknife.home.SettingsScreen
import de.akzepabel.armyknife.home.SettingsRoutes
import de.akzepabel.armyknife.home.BackupScreen
import de.akzepabel.armyknife.home.ArrangeToolsScreen
import de.akzepabel.armyknife.home.TimerSoundScreen
import de.akzepabel.armyknife.home.UnicodeFontScreen
import de.akzepabel.armyknife.home.WhatsNewScreen
import de.akzepabel.armyknife.home.Tool
import de.akzepabel.armyknife.shortcuts.Shortcuts
import de.akzepabel.armyknife.tools.calculator.CalculatorScreen
import de.akzepabel.armyknife.tools.camera.MagnifierScreen
import de.akzepabel.armyknife.tools.camera.MirrorScreen
import de.akzepabel.armyknife.tools.flashlight.BRIGHTNESS_STEPS
import de.akzepabel.armyknife.tools.flashlight.FlashlightScreen
import de.akzepabel.armyknife.tools.flashlight.ScreenLightScreen
import de.akzepabel.armyknife.tools.flashlight.SignEditScreen
import de.akzepabel.armyknife.tools.timer.TalkFullScreen
import de.akzepabel.armyknife.tools.flashlight.SignShowScreen
import de.akzepabel.armyknife.tools.flashlight.TorchController
import de.akzepabel.armyknife.tools.flashlight.TorchMode
import de.akzepabel.armyknife.tools.compass.CompassScreen
import de.akzepabel.armyknife.tools.level.LevelScreen
import de.akzepabel.armyknife.tools.lookup.AirportsScreen
import de.akzepabel.armyknife.tools.lookup.AlphabetsScreen
import de.akzepabel.armyknife.tools.lookup.BanksScreen
import de.akzepabel.armyknife.tools.lookup.PostcodesScreen
import de.akzepabel.armyknife.tools.lookup.BatteriesScreen
import de.akzepabel.armyknife.tools.lookup.ENumbersScreen
import de.akzepabel.armyknife.tools.lookup.EmergencyScreen
import de.akzepabel.armyknife.tools.lookup.IsbnScreen
import de.akzepabel.armyknife.tools.lookup.FormelsammlungScreen
import de.akzepabel.armyknife.tools.lookup.HazardScreen
import de.akzepabel.armyknife.tools.lookup.IpaScreen
import de.akzepabel.armyknife.tools.lookup.CareScreen
import de.akzepabel.armyknife.tools.lookup.CountryCodesScreen
import de.akzepabel.armyknife.tools.lookup.EmergencyScreen
import de.akzepabel.armyknife.tools.lookup.LookupScreen
import de.akzepabel.armyknife.tools.lookup.LookupSection
import de.akzepabel.armyknife.tools.lookup.LocalReportSection
import de.akzepabel.armyknife.tools.lookup.CiphersScreen
import de.akzepabel.armyknife.tools.lookup.MorseScreen
import de.akzepabel.armyknife.tools.lookup.FlagsScreen
import de.akzepabel.armyknife.tools.lookup.OutdoorsScreen
import de.akzepabel.armyknife.tools.lookup.PaperScreen
import de.akzepabel.armyknife.tools.lookup.PlateCountryScreen
import de.akzepabel.armyknife.tools.lookup.PlatesScreen
import de.akzepabel.armyknife.tools.lookup.SizesScreen
import de.akzepabel.armyknife.tools.lookup.SpellingScreen
import de.akzepabel.armyknife.tools.lookup.UnicodeScreen
import de.akzepabel.armyknife.tools.sound.SoundMeterScreen
import de.akzepabel.armyknife.tools.colour.ColourScreen
import de.akzepabel.armyknife.tools.kitchen.KitchenScreen
import de.akzepabel.armyknife.tools.kitchen.KitchenStore
import de.akzepabel.armyknife.tools.kitchen.plain
import de.akzepabel.armyknife.tools.calculator.ExprInput
import android.net.Uri
import de.akzepabel.armyknife.tools.ruler.RulerCalibrationScreen
import de.akzepabel.armyknife.tools.ruler.RulerScreen
import de.akzepabel.armyknife.tools.calculator.CalculatorStore
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.calculator.math.MathLayout
import de.akzepabel.armyknife.tools.converter.ConverterScreen
import de.akzepabel.armyknife.tools.converter.ConverterState
import de.akzepabel.armyknife.tools.converter.ConverterStore
import de.akzepabel.armyknife.tools.counter.CounterScreen
import de.akzepabel.armyknife.tools.counter.CounterStore
import de.akzepabel.armyknife.tools.dates.DateMath
import de.akzepabel.armyknife.tools.dates.DatesScreen
import de.akzepabel.armyknife.tools.money.CurrencyRates
import de.akzepabel.armyknife.tools.money.MoneyScreen
import de.akzepabel.armyknife.tools.money.MoneyStore
import de.akzepabel.armyknife.tools.dates.rememberDateFormat
import de.akzepabel.armyknife.tools.dates.rememberToday
import de.akzepabel.armyknife.tools.decide.DecideScreen
import de.akzepabel.armyknife.tools.decide.DecideStore
import de.akzepabel.armyknife.tools.stopwatch.StopwatchScreen
import de.akzepabel.armyknife.tools.stopwatch.StopwatchStore
import de.akzepabel.armyknife.tools.stopwatch.formatStopwatch
import de.akzepabel.armyknife.tools.timer.AddTimerScreen
import de.akzepabel.armyknife.tools.timer.EggTimerScreen
import de.akzepabel.armyknife.tools.timer.TimerRepository
import de.akzepabel.armyknife.tools.timer.TimerScreen
import de.akzepabel.armyknife.tools.timer.formatCountdown
import de.akzepabel.armyknife.tools.timer.rememberTimerNow
import de.akzepabel.armyknife.tools.worldclock.WorldClockScreen
import de.akzepabel.armyknife.tools.spot.SpotScreen
import de.akzepabel.armyknife.tools.spot.SpotStore
import de.akzepabel.armyknife.tools.sun.SunPlaces
import de.akzepabel.armyknife.tools.sun.SunCalc
import de.akzepabel.armyknife.tools.sun.SunScreen
import de.akzepabel.armyknife.tools.sun.SunStore
import de.akzepabel.armyknife.tools.worldclock.cityById
import de.akzepabel.armyknife.tools.worldclock.WorldClockStore
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.tools.worldclock.rememberMinuteNow
import androidx.compose.ui.platform.LocalConfiguration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

const val TOOL_URI = "armyknife://tool/"

/** A Look up section searched for [q]; a plate hit ("I:MI") opens its country at that code. */
fun lookupRoute(section: LookupSection, q: String): String {
    val id = if (section == LookupSection.PLATES && ':' in q) "platecountry" else section.id
    return "lookup/$id?q=" + Uri.encode(q)
}

@Composable
fun ArmyKnifeApp(nav: NavHostController) {
    val context = LocalContext.current
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { SunStore.refreshFromCache(context) }
    val settings = remember { HomeSettings(context.applicationContext) }
    val layout by settings.layout.collectAsStateWithLifecycle(HomeLayout.Default)
    val pm = context.packageManager
    // Only from a screen fully shown: a second tap while it is already leaving would pop Home too
    // and leave a blank screen.
    val back: () -> Unit = {
        if (nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED && !nav.popBackStack()) nav.navigate("home")
    }
    val scope = rememberCoroutineScope()
    val visible = layout.visible { it.isSupported(pm) }
    LaunchedEffect(visible) { Shortcuts.update(context, visible) }
    LaunchedEffect(nav) {
        nav.currentBackStackEntryFlow.collect { entry ->
            val tool = when (entry.destination.route) {
                "tool/{id}" -> Tool.fromId(entry.arguments?.getString("id"))
                "lookup/{section}?q={q}" -> if (entry.arguments?.getString("section") == "platecountry") Tool.TRAVEL
                    else LookupSection.fromId(entry.arguments?.getString("section"))?.tool
                "timer/new", "timer/egg", "timer/talk/{id}" -> Tool.TIMER
                "flashlight/screen", "flashlight/sign", "flashlight/sign/show" -> Tool.FLASHLIGHT
                "ruler/calibrate" -> Tool.RULER
                else -> null
            }
            if (tool != null) settings.record(tool)
        }
    }

    // the bar after holding a result to copy it floats over every screen
    Box(Modifier.fillMaxSize()) {
        NavHost(
            nav,
            startDestination = "home",
            enterTransition = { fadeIn() + scaleIn(initialScale = 0.96f) },
            exitTransition = { fadeOut() },
            popEnterTransition = { fadeIn() },
            popExitTransition = { fadeOut() + scaleOut(targetScale = 0.96f) },
        ) {
            composable("home") {
                HomeScreen(
                    tools = visible,
                    glance = rememberHomeGlance(),
                    onOpen = { nav.navigate("tool/${it.id}") },
                    onFlashlightToggle = TorchController::setOn,
                    onSettings = { nav.navigate("settings") },
                    onPin = { if (Shortcuts.canPin(context)) Shortcuts.pin(context, it) },
                    onSearch = { it.prepare(); nav.navigate(it.route) },
                )
            }
            composable(
                "tool/{id}",
                arguments = listOf(
                    navArgument("id") { type = NavType.StringType },
                    // From the Spots widget: open one spot, or save here; from the Today widget, "today".
                    navArgument("open") { type = NavType.StringType; nullable = true; defaultValue = null },
                    navArgument("save") { type = NavType.BoolType; defaultValue = false },
                ),
                deepLinks = listOf(navDeepLink { uriPattern = "$TOOL_URI{id}?open={open}&save={save}" }),
            ) { entry ->
                // A launcher pin made before Look up split still opens all of its sections.
                if (entry.arguments?.getString("id") == Tool.OLD_LOOKUP_ID) {
                    LookupScreen(back, R.string.tool_lookup, LookupSection.entries, R.string.lookup_search_hint, onOpen = { section, q -> nav.navigate(lookupRoute(section, q)) })
                    return@composable
                }
                val tool = Tool.fromId(entry.arguments?.getString("id")) ?: Tool.FLASHLIGHT
                when (tool) {
                    Tool.CALCULATOR -> CalculatorScreen(back)
                    Tool.MONEY -> MoneyScreen(back)
                    Tool.CONVERTER -> ConverterScreen(back)
                    Tool.STOPWATCH -> StopwatchScreen(back)
                    Tool.FLASHLIGHT -> FlashlightScreen(back, onScreenLight = { nav.navigate("flashlight/screen") }, onSign = { nav.navigate("flashlight/sign") })
                    Tool.MAGNIFIER -> MagnifierScreen(back)
                    Tool.MIRROR -> MirrorScreen(back)
                    Tool.COMPASS -> CompassScreen(back)
                    Tool.COUNTER -> CounterScreen(back)
                    Tool.DECIDE -> DecideScreen(back)
                    Tool.WORLD_CLOCK -> WorldClockScreen(back)
                    Tool.DATES -> {
                        // From the Today widget: its tab, whichever was open last.
                        val open = entry.arguments?.getString("open")
                        LaunchedEffect(entry) { if (open == "today") de.akzepabel.armyknife.tools.dates.DatesStore.change { it.copy(mode = de.akzepabel.armyknife.tools.dates.DatesMode.Today) } }
                        DatesScreen(back)
                    }
                    Tool.SPOT -> SpotScreen(
                        back,
                        openId = entry.arguments?.getString("open")?.toLongOrNull(),
                        saveNow = entry.arguments?.getBoolean("save") == true,
                    )
                    Tool.SUN -> SunScreen(back)
                    Tool.SOUND -> SoundMeterScreen(back)
                    Tool.KITCHEN -> KitchenScreen(back)
                    Tool.COLOURS -> ColourScreen(back)
                    Tool.CODES -> de.akzepabel.armyknife.tools.codes.CodesScreen(back)
                    Tool.EMERGENCY -> de.akzepabel.armyknife.edition.Edition.EmergencyTool(back)
                    Tool.TRAVEL, Tool.LANGUAGE, Tool.HOUSEHOLD -> {
                        val hint = when (tool) {
                            Tool.TRAVEL -> R.string.travel_search_hint
                            Tool.LANGUAGE -> R.string.language_search_hint
                            else -> R.string.household_search_hint
                        }
                        LookupScreen(back, tool.title, layout.sectionsOf(tool), hint, onOpen = { section, q -> nav.navigate(lookupRoute(section, q)) })
                    }
                    Tool.FORMULAS -> FormelsammlungScreen(back, "")
                    Tool.LEVEL -> LevelScreen(back)
                    Tool.RULER -> RulerScreen(back, onCalibrate = { nav.navigate("ruler/calibrate") })
                    Tool.TIMER -> {
                        // The Add timer screen sends people to page 2, where their new timer is.
                        val page by entry.savedStateHandle.getStateFlow("timerPage", -1).collectAsStateWithLifecycle()
                        TimerScreen(
                            back,
                            onAdd = { nav.navigate("timer/new") },
                            onEgg = { nav.navigate("timer/egg") },
                            onTalkFull = { nav.navigate("timer/talk/$it") },
                            requestedPage = page.takeIf { it >= 0 },
                            onPageShown = { entry.savedStateHandle["timerPage"] = -1 },
                        )
                    }
                }
            }
            composable(SettingsRoutes.MAIN, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.MAIN })) {
                SettingsScreen(layout, onDone = back, onOpen = { nav.navigate(it) }, onOrderMode = { scope.launch { settings.setMode(it) } })
            }
            composable(SettingsRoutes.TOOLS, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.TOOLS })) { ArrangeToolsScreen(layout, onChange = { scope.launch { settings.save(it) } }, onBack = back) }
            composable(SettingsRoutes.TIMER_SOUND, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.TIMER_SOUND })) { TimerSoundScreen(back) }
            composable(SettingsRoutes.UNICODE_FONT, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.UNICODE_FONT })) { UnicodeFontScreen(back) }
            composable(SettingsRoutes.LICENCES, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.LICENCES })) { LicensesScreen(back) }
            composable(SettingsRoutes.WHATS_NEW, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.WHATS_NEW })) { WhatsNewScreen(back) }
            composable(SettingsRoutes.BACKUP, deepLinks = listOf(navDeepLink { uriPattern = TOOL_URI + SettingsRoutes.BACKUP })) { BackupScreen(back) }
            composable("flashlight/screen") { ScreenLightScreen(back) }
            composable("flashlight/sign") { SignEditScreen(back, onShow = { nav.navigate("flashlight/sign/show") }) }
            composable("flashlight/sign/show") { SignShowScreen(back) }
            composable("ruler/calibrate") { RulerCalibrationScreen(onDone = back) }
            composable("timer/talk/{id}") { e -> TalkFullScreen(e.arguments?.getString("id")?.toLongOrNull() ?: -1, back) }
            composable("timer/new") {
                AddTimerScreen(
                    onClose = back,
                    onStarted = {
                        nav.previousBackStackEntry?.savedStateHandle?.set("timerPage", 1)
                        nav.popBackStack()
                    },
                )
            }
            composable(
                "lookup/{section}?q={q}",
                arguments = listOf(navArgument("section") { type = NavType.StringType }, navArgument("q") { type = NavType.StringType; defaultValue = "" }),
                deepLinks = listOf(navDeepLink { uriPattern = "${TOOL_URI}lookup/{section}?q={q}" }),
            ) { entry ->
                val q = entry.arguments?.getString("q").orEmpty()
                val sectionId = entry.arguments?.getString("section")
                if (sectionId == "platecountry") {
                    PlateCountryScreen(back, q)
                    return@composable
                }
                CompositionLocalProvider(LocalReportSection provides sectionId) {
                when (LookupSection.fromId(sectionId)) {
                    LookupSection.SPELL -> SpellingScreen(back, q)
                    LookupSection.ALPHABETS -> AlphabetsScreen(back, q)
                    LookupSection.CARE -> CareScreen(back)
                    LookupSection.EMERGENCY -> EmergencyScreen(back)
                    LookupSection.PLATES -> PlatesScreen(back, q, onCountry = { nav.navigate("lookup/platecountry?q=" + Uri.encode(it)) })
                    LookupSection.MORSE -> MorseScreen(back, q)
                    LookupSection.SHIPPING -> FlagsScreen(back, q, maritime = true)
                    LookupSection.FINGERS -> FlagsScreen(back, q, maritime = false)
                    LookupSection.CIPHERS -> CiphersScreen(back, q)
                    LookupSection.IPA -> IpaScreen(back, q)
                    LookupSection.HAZARD -> HazardScreen(back, q)
                    LookupSection.UNICODE -> UnicodeScreen(back, q, onSettings = { nav.navigate(SettingsRoutes.UNICODE_FONT) })
                    LookupSection.OUTDOORS -> OutdoorsScreen(back, if (sectionId == "beaufort") "beaufort" + q.takeIf { it.isNotEmpty() }?.let { ":$it" }.orEmpty() else q)
                    LookupSection.SIZES -> SizesScreen(back, q)
                    LookupSection.PAPER -> PaperScreen(back, q)
                    LookupSection.BATTERIES -> BatteriesScreen(back, q)
                    LookupSection.BANKS -> BanksScreen(back, q)
                    LookupSection.POSTCODES -> PostcodesScreen(back, q)
                    LookupSection.ISBN -> IsbnScreen(back, q)
                    LookupSection.ENUMBERS -> ENumbersScreen(back, q)
                    LookupSection.ELEMENTS -> FormelsammlungScreen(back, q)
                    LookupSection.AIRPORTS -> AirportsScreen(back, q)
                    LookupSection.COUNTRIES, null -> CountryCodesScreen(back, q)
                }
                }
            }
            composable("timer/egg", deepLinks = listOf(navDeepLink { uriPattern = "${TOOL_URI}timer/egg" })) {
                EggTimerScreen(
                    onClose = back,
                    onStarted = {
                        nav.previousBackStackEntry?.savedStateHandle?.set("timerPage", 1)
                        nav.popBackStack()
                    },
                )
            }
        }
        CopiedBar()
    }
}

/** What the home tiles show at a glance; ticks while a timer or the stopwatch runs. */
@Composable
fun rememberHomeGlance(): HomeGlance {
    val timers by TimerRepository.state.collectAsStateWithLifecycle()
    val stopwatch by StopwatchStore.state.collectAsStateWithLifecycle()
    val calc by CalculatorStore.state.collectAsStateWithLifecycle()
    val converter by ConverterStore.state.collectAsStateWithLifecycle()
    val currency by MoneyStore.currency.collectAsStateWithLifecycle()
    val ratesOn by CurrencyRates.enabled.collectAsStateWithLifecycle()
    val rates by CurrencyRates.rates.collectAsStateWithLifecycle()
    val torch by TorchController.state.collectAsStateWithLifecycle()
    val counter by CounterStore.state.collectAsStateWithLifecycle()
    val decide by DecideStore.state.collectAsStateWithLifecycle()
    val cities by WorldClockStore.cities.collectAsStateWithLifecycle()
    val spots by SpotStore.spots.collectAsStateWithLifecycle()
    val sunPlace by SunStore.place.collectAsStateWithLifecycle()
    val sunHere by SunStore.lastHere.collectAsStateWithLifecycle()
    val servings by KitchenStore.servings.collectAsStateWithLifecycle()
    val appContext = LocalContext.current.applicationContext
    // where the Sun tool looks (a town from the big list is read off the main thread)
    val sunPosition by produceState(if (sunPlace == SunStore.HERE) null else SunPlaces.quickPosition(sunPlace), sunPlace, sunHere) {
        value = when {
            sunPlace == SunStore.HERE -> sunHere?.let { Triple(it.first, it.second, ZoneId.systemDefault()) }
            else -> withContext(Dispatchers.Default) { SunPlaces.position(appContext, sunPlace) }
        }
    }
    val minute by rememberMinuteNow()
    val clock = rememberClockFormat()
    val today = rememberToday()
    val shortDate = rememberDateFormat("EEEdMMM")
    val locale = LocalConfiguration.current.locales[0]
    val now = rememberTimerNow(timers)
    var swNow by remember { mutableLongStateOf(StopwatchStore.now()) }
    LaunchedEffect(stopwatch.running) {
        swNow = StopwatchStore.now()
        while (stopwatch.running) {
            delay(100)
            swNow = StopwatchStore.now()
        }
    }

    val main = timers.main
    val ringing = timers.all.count { it.ringing(now) }
    val res = LocalResources.current
    val separator = rememberDecimalSeparator()
    val timerStatus = when {
        ringing > 0 -> res.getString(R.string.timer_times_up)
        main != null -> formatCountdown(main.remaining(now)).let { left ->
            val text = if (main.running) res.getString(R.string.home_timer_left, left) else res.getString(R.string.home_paused, left)
            if (timers.extras.isEmpty()) text else res.getQuantityString(R.plurals.home_timer_more, timers.extras.size, text, timers.extras.size)
        }
        timers.extras.isNotEmpty() -> timers.extras.count { it.running }.let { res.getQuantityString(R.plurals.home_timers_running, it, it) }
        else -> res.getString(R.string.home_ready)
    }
    // Today's sunrise and sunset where the Sun tool last looked.
    val sunStatus = run {
        val zone = sunPosition?.third ?: ZoneId.systemDefault()
        val day = remember(today, sunPosition) {
            sunPosition?.let { (lat, lon, z) -> SunCalc.day(LocalDate.now(z), z, lat, lon) }
        }
        val rise = day?.sun?.up?.let { clock(it.toInstant(), zone) }
        val set = day?.sun?.down?.let { clock(it.toInstant(), zone) }
        if (rise != null && set != null) res.getString(R.string.home_sun_times, rise, set) else res.getString(R.string.home_sun)
    }
    return HomeGlance(
        status = { tool ->
            when (tool) {
                Tool.TIMER -> timerStatus
                Tool.STOPWATCH -> localizeDecimal(formatStopwatch(stopwatch.elapsed(swNow)), separator).let {
                    if (!stopwatch.running && stopwatch.accumulatedMs > 0) res.getString(R.string.home_paused, it) else it
                }
                Tool.CALCULATOR -> localizeDecimal(MathLayout.inline(MathLayout.of(calc.history.firstOrNull()?.result ?: "0", group = true)), separator)
                    .let { if (it.startsWith('≈')) it else "= $it" }
                Tool.CONVERTER -> if (converter.isBases) {
                    res.getString(ConverterState.system(converter.from).short) + " ⇄ " + res.getString(ConverterState.system(converter.to).short)
                } else "${converter.from.symbol} ⇄ ${converter.to.symbol}"
                Tool.MONEY -> rates?.takeIf { ratesOn }?.let { currency.rate(it) }
                    ?.let { "1 ${currency.from} = ${localizeDecimal(formatNumber(it, 5).orEmpty(), separator)} ${currency.to}" }
                    ?: res.getString(R.string.home_money)
                Tool.COUNTER -> "${counter.current.name} · ${counter.current.count}"
                Tool.WORLD_CLOCK -> cities.take(2).joinToString(" · ") { "${it.name(locale)} ${clock(Instant.ofEpochMilli(minute), ZoneId.of(it.zone))}" }
                    .ifEmpty { res.getString(R.string.home_worldclock) }
                Tool.SPOT -> spots.firstOrNull()?.let { spot ->
                    val at = Instant.ofEpochMilli(spot.savedAt)
                    val day = at.atZone(ZoneId.systemDefault()).toLocalDate()
                    spot.note.ifBlank { res.getString(R.string.spot_name, spot.number) } + " · " +
                        (if (day == today) clock(at, ZoneId.systemDefault()) else shortDate(day))
                } ?: res.getString(R.string.home_spot)
                Tool.SUN -> sunStatus
                Tool.CODES -> when (de.akzepabel.armyknife.tools.codes.CodesStore.last(appContext)) {
                    "scan" -> res.getString(R.string.codes_last_scan)
                    "create" -> res.getString(R.string.codes_last_create)
                    else -> res.getString(R.string.home_codes)
                }
                // "4 → 6 servings" once the scaler has been used, else what the tool holds.
                Tool.KITCHEN -> {
                    val from = ExprInput.value(servings.from)
                    val to = ExprInput.value(servings.to)
                    if (servings.factor != null && from != null && to != null && from != to) {
                        res.getString(R.string.home_kitchen_servings, localizeDecimal(plain(from, 2), separator), localizeDecimal(plain(to, 2), separator))
                    } else res.getString(R.string.home_kitchen)
                }
                Tool.DATES -> shortDate(today) + " · " + res.getString(R.string.dates_week, DateMath.isoWeek(today))
                Tool.DECIDE -> decide.history.firstOrNull()?.let { historyText(res, it) } ?: res.getString(R.string.home_decide)
                Tool.FLASHLIGHT -> when {
                    !torch.available -> res.getString(R.string.torch_screen_light)
                    !torch.on -> res.getString(R.string.status_off)
                    torch.mode == TorchMode.Strobe -> res.getString(R.string.torch_strobe)
                    torch.mode == TorchMode.Sos -> res.getString(R.string.torch_sos)
                    torch.dimmable -> res.getString(R.string.home_on_percent, (torch.step + 1) * 100 / BRIGHTNESS_STEPS)
                    else -> res.getString(R.string.status_on)
                }
                else -> defaultStatus(tool)?.let(res::getString).orEmpty()
            }
        },
        flashlightOn = torch.on,
        flashlightAvailable = torch.available,
        timerProgress = main?.takeIf { !it.ringing(now) }?.progress(now),
    )
}

private fun defaultStatus(tool: Tool): Int? = when (tool) {
    Tool.COMPASS -> R.string.home_compass
    Tool.LEVEL -> R.string.home_level
    Tool.MAGNIFIER -> R.string.home_magnifier
    Tool.MIRROR -> R.string.home_mirror
    Tool.RULER -> R.string.home_ruler
    Tool.TRAVEL -> R.string.home_travel
    Tool.LANGUAGE -> R.string.home_language
    Tool.HOUSEHOLD -> R.string.home_household
    Tool.FORMULAS -> R.string.lookup_elements_teaser
    Tool.SOUND -> R.string.home_sound
    Tool.COLOURS -> R.string.home_colours
    Tool.CODES -> R.string.home_codes
    Tool.EMERGENCY -> R.string.lookup_emergency_teaser
    else -> null
}
