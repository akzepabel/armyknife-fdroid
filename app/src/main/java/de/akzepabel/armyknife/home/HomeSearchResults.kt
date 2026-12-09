package de.akzepabel.armyknife.home

import android.content.res.Configuration
import android.content.res.Resources
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.lookupRoute
import de.akzepabel.armyknife.tools.calculator.CalcPage
import de.akzepabel.armyknife.tools.calculator.CalculatorStore
import de.akzepabel.armyknife.tools.calculator.ExpressionEvaluator
import de.akzepabel.armyknife.tools.calculator.formatMoney
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.codes.CodesStore
import de.akzepabel.armyknife.tools.codes.isWebUrl
import de.akzepabel.armyknife.tools.colour.ColourName
import de.akzepabel.armyknife.tools.colour.ColourNames
import de.akzepabel.armyknife.tools.colour.ColourStore
import de.akzepabel.armyknife.tools.colour.Rgb
import de.akzepabel.armyknife.tools.converter.ConverterState
import de.akzepabel.armyknife.tools.converter.ConverterStore
import de.akzepabel.armyknife.tools.converter.MeasureUnit
import de.akzepabel.armyknife.tools.converter.NumberSystem
import de.akzepabel.armyknife.tools.converter.NumberSystems
import de.akzepabel.armyknife.tools.converter.Units
import de.akzepabel.armyknife.tools.converter.convert
import de.akzepabel.armyknife.tools.converter.formatValue
import de.akzepabel.armyknife.tools.decide.DecideMode
import de.akzepabel.armyknife.tools.decide.DecideStore
import de.akzepabel.armyknife.tools.kitchen.KitchenMode
import de.akzepabel.armyknife.tools.kitchen.KitchenStore
import de.akzepabel.armyknife.tools.kitchen.OvenPage
import de.akzepabel.armyknife.tools.lookup.BankIndex
import de.akzepabel.armyknife.tools.lookup.Cipher
import de.akzepabel.armyknife.tools.lookup.Ciphers
import de.akzepabel.armyknife.tools.lookup.ENumberIndex
import de.akzepabel.armyknife.tools.lookup.IbanFormats
import de.akzepabel.armyknife.tools.lookup.IsbnIndex
import de.akzepabel.armyknife.tools.lookup.LookupSection
import de.akzepabel.armyknife.tools.lookup.UnicodeIndex
import de.akzepabel.armyknife.tools.lookup.label
import de.akzepabel.armyknife.tools.lookup.numberAnswer
import de.akzepabel.armyknife.tools.lookup.rememberHits
import de.akzepabel.armyknife.tools.money.CurrencyRates
import de.akzepabel.armyknife.tools.money.CurrencyState
import de.akzepabel.armyknife.tools.money.MoneyMode
import de.akzepabel.armyknife.tools.money.MoneyStore
import de.akzepabel.armyknife.tools.worldclock.City
import de.akzepabel.armyknife.tools.worldclock.PlaceIndex
import de.akzepabel.armyknife.tools.worldclock.Places
import de.akzepabel.armyknife.tools.worldclock.fold
import de.akzepabel.armyknife.tools.worldclock.hoursText
import de.akzepabel.armyknife.tools.worldclock.relative
import de.akzepabel.armyknife.tools.worldclock.rememberClockFormat
import de.akzepabel.armyknife.tools.worldclock.rememberMinuteNow
import de.akzepabel.armyknife.tools.worldclock.zoneShort
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.ToolPicture
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.text.localizeDecimal
import de.akzepabel.armyknife.ui.text.rememberDecimalSeparator
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The answer worked out from the query: a sum, a conversion, a place's time. */
private class Answer(val tool: Tool, val where: String, val big: String, val small: String, val target: SearchTarget, val font: FontFamily? = null, val swatch: Rgb? = null)

/** One result row; [palette] null is Settings, in the neutral colours. */
private class Result(val icon: ImageVector, val palette: ToolPalette?, val key: String, val value: String, val target: SearchTarget, @param:DrawableRes val picture: Int? = null, val font: FontFamily? = null)

/** A tool's part found by name (Money › Tip, Kitchen › Oven), with more of its own words in [extra]. */
private class Part(
    val tool: Tool?,
    @param:StringRes val label: Int,
    val target: SearchTarget,
    @param:StringRes val extra: List<Int> = emptyList(),
    // a Look up section's own, in place of its tool's
    @param:DrawableRes val picture: Int? = null,
    val palette: ToolPalette? = null,
)

private fun toolRoute(tool: Tool) = "tool/${tool.id}"

private val parts: List<Part> by lazy {
    MoneyMode.entries.map { m -> Part(Tool.MONEY, m.label, SearchTarget(toolRoute(Tool.MONEY)) { MoneyStore.setMode(m) }) } +
        CalcPage.entries.map { p ->
            val label = when (p) {
                CalcPage.Everyday -> R.string.calc_page_everyday
                CalcPage.School -> R.string.calc_page_school
                CalcPage.Finance -> R.string.calc_page_finance
            }
            val extra = if (p == CalcPage.Finance) listOf(R.string.calc_vat, R.string.calc_discount, R.string.calc_skonto, R.string.calc_markup, R.string.money_mode_interest) else emptyList()
            Part(Tool.CALCULATOR, label, SearchTarget(toolRoute(Tool.CALCULATOR)) { CalculatorStore.setPage(p) }, extra)
        } +
        KitchenMode.entries.map { m -> Part(Tool.KITCHEN, m.label, SearchTarget(toolRoute(Tool.KITCHEN)) { KitchenStore.setMode(m) }) } +
        Part(Tool.KITCHEN, R.string.kitchen_core, SearchTarget(toolRoute(Tool.KITCHEN)) { KitchenStore.setMode(KitchenMode.Oven); KitchenStore.setOvenPage(OvenPage.Core) }) +
        DecideMode.entries.map { m -> Part(Tool.DECIDE, m.label, SearchTarget(toolRoute(Tool.DECIDE)) { DecideStore.change { it.withMode(m) } }) } +
        Part(Tool.TIMER, R.string.egg_title, SearchTarget("timer/egg")) +
        Part(Tool.CONVERTER, R.string.category_bases, SearchTarget(toolRoute(Tool.CONVERTER)) { ConverterStore.selectCategory(Units.Bases) }, NumberSystem.entries.map { it.label }) +
        LookupSection.entries.filter { it != LookupSection.ELEMENTS }.map { s -> Part(s.tool, s.title, SearchTarget(lookupRoute(s, "")), picture = s.picture, palette = s.palette) } +
        listOf(R.string.settings, R.string.theme, R.string.language, R.string.vibration, R.string.currency_setting, R.string.settings_internet, R.string.location_network_setting, R.string.location_address_setting, R.string.sun_map_setting).map {
            Part(null, it, SearchTarget(SettingsRoutes.MAIN))
        } +
        Part(null, R.string.settings_arrange, SearchTarget(SettingsRoutes.TOOLS)) +
        Part(null, R.string.timer_sound, SearchTarget(SettingsRoutes.TIMER_SOUND)) +
        // the switch is there from Android 10 on
        listOfNotNull(Part(null, R.string.sun_widget_location_setting, SearchTarget(SettingsRoutes.MAIN)).takeIf { android.os.Build.VERSION.SDK_INT >= 29 }) +
        Part(null, R.string.unicode_font, SearchTarget(SettingsRoutes.UNICODE_FONT)) +
        Part(null, R.string.licences, SearchTarget(SettingsRoutes.LICENCES))
}

/** The app's strings in English and German, so either language's words find a tool. */
@Composable
private fun rememberBothLanguages(): List<Resources> {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(context, configuration) {
        listOf(Locale.ENGLISH, Locale.GERMAN).map { l ->
            context.createConfigurationContext(Configuration(configuration).apply { setLocale(l) }).resources
        }
    }
}

/** What home shows while something is typed: the answer, then tools, places and Look up hits. */
@Composable
fun HomeSearchResults(
    query: String,
    tools: List<Tool>,
    glance: HomeGlance,
    onGo: (SearchTarget) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val res = LocalResources.current
    val locale = LocalConfiguration.current.locales[0]
    val separator = rememberDecimalSeparator()
    val both = rememberBothLanguages()
    val clock = rememberClockFormat()
    val minute by rememberMinuteNow()
    val q = query.trim()
    val f = fold(q)
    // only the rates already stored: nothing goes online while typing
    val rates by CurrencyRates.rates.collectAsStateWithLifecycle()

    // Places and characters take a moment to read: off the main thread, once something is typed.
    var colours by remember { mutableStateOf<ColourNames?>(null) }
    LaunchedEffect(Unit) { if (Tool.COLOURS in tools) colours = withContext(Dispatchers.IO) { ColourNames.get(context.applicationContext) } }
    var places by remember { mutableStateOf<PlaceIndex?>(null) }
    LaunchedEffect(locale) {
        places = withContext(Dispatchers.Default) { PlaceIndex(Places.all, locale) }
        withContext(Dispatchers.IO) { UnicodeIndex.get(context).warm(); BankIndex.get(context); ENumberIndex.get(context) }
    }

    val unitNames = remember(both) {
        val cache = HashMap<MeasureUnit, List<String>>()
        val names: (MeasureUnit) -> List<String> = { u -> cache.getOrPut(u) { both.map { fold(it.getString(u.name).substringBefore(" (")) }.distinct() } }
        names
    }

    // Names: whole tools first, then their parts
    val named = remember(q, tools, both) {
        if (f.length < 2) return@remember emptyList<Pair<Part?, Tool?>>()
        val rank = { id: Int -> both.minOf { SearchMatch.rank(it.getString(id), q) } }
        (tools.map { (null to it) to rank(it.title) } +
            parts.filter { it.tool == null || it.tool in tools }.map { p -> (p to null) to (listOf(p.label) + p.extra).minOf(rank) })
            .filter { it.second < SearchMatch.MISS }.sortedBy { it.second }.map { it.first }
    }
    val exactName = named.any { (part, tool) -> fold(res.getString(part?.label ?: tool!!.title)) == f }

    var answer: Answer? = null
    val rows = mutableListOf<Result>()
    if (Tool.CODES in tools && q.length >= 2) CodesStore.history(context)
        .filter { it.payload.contains(q, ignoreCase = true) }.take(5).forEach { scan ->
            rows += Result(Tool.CODES.icon, Tool.CODES.palette, res.getString(R.string.codes_history), scan.payload,
                SearchTarget(toolRoute(Tool.CODES)) { CodesStore.pendingScan = scan }, Tool.CODES.picture)
        }
    if (Tool.CODES in tools && isWebUrl(q)) rows += Result(
        Tool.CODES.icon, Tool.CODES.palette, res.getString(R.string.codes_create_qr), q,
        SearchTarget(toolRoute(Tool.CODES)) { CodesStore.pendingCreate = q }, Tool.CODES.picture,
    )

    fun colourAnswer(picked: Rgb, named: ColourName?, index: ColourNames) {
        val near = named ?: index.nearest(picked, "ral")?.name
        val name = near?.name(locale.language == "de").orEmpty().let { if (near?.rgb == picked) it else "≈ $it" }
        val label = named?.let { if (it.system == "ral") "RAL ${it.code}" else it.code } ?: picked.hex
        answer = Answer(Tool.COLOURS, res.getString(R.string.tool_colours), label, "$name · ${picked.hex}",
            SearchTarget(toolRoute(Tool.COLOURS)) { ColourStore.set(picked) }, swatch = picked)
    }
    // read ahead, for numberAnswer's first ISBN or IBAN not to hold up the main thread
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { ENumberIndex.get(context); IbanFormats.get(context); BankIndex.get(context); IsbnIndex.get(context) } }
    // before the sums: an ISBN's hyphens would read as minus signs
    if (LookupSection.BANKS.tool in tools) {
        remember(q, locale) { numberAnswer(q, context, res, locale) }?.let { a ->
            answer = Answer(a.section.tool, res.getString(a.section.title) + if (a.kind != res.getString(a.section.title)) " · " + a.kind else "", a.big, a.small, SearchTarget(lookupRoute(a.section, q)))
        }
    }
    if (answer == null && Tool.COLOURS in tools) colours?.let { index ->
        HomeSearch.colour(q, index)?.let { colourAnswer(it, index.ral(q), index) }
    }
    if (answer == null) HomeSearch.sum(q, separator == ',')?.let { expr ->
        ExpressionEvaluator.tryExact(expr)?.value?.toDouble()?.let(::formatNumber)?.let { shown ->
            answer = Answer(
                Tool.CALCULATOR, res.getString(Tool.CALCULATOR.title), "= " + localizeDecimal(shown, separator), localizeDecimal(expr, separator),
                SearchTarget(toolRoute(Tool.CALCULATOR)) { CalculatorStore.load(expr) },
            )
        }
    }
    if (answer == null && LookupSection.CIPHERS.tool in tools) HomeSearch.cipher(q)?.let { c ->
        val name = res.getString(c.cipher.label) + if (c.cipher == Cipher.CAESAR) " " + c.shift else ""
        val read = Ciphers.decode(c.cipher, c.text, c.shift) ?: return@let
        answer = Answer(LookupSection.CIPHERS.tool, res.getString(R.string.lookup_ciphers) + " · " + name, read, c.text, SearchTarget(lookupRoute(LookupSection.CIPHERS, c.cipher.id + "|" + c.shift + "|" + c.text)))
    }
    if (answer == null) HomeSearch.numberSystem(q)?.let { c ->
        val where = res.getString(Tool.CONVERTER.title) + " · " + res.getString(R.string.category_bases)
        fun shown(s: NumberSystem) = NumberSystems.shown(c.value, s) + if (s.digits) " " + res.getString(s.short) else ""
        fun target(s: NumberSystem) = SearchTarget(toolRoute(Tool.CONVERTER)) {
            ConverterStore.open(Units.Bases, Units.Bases.unit(c.from.id)!!, Units.Bases.unit(s.id)!!, NumberSystems.typed(c.value, c.from))
        }
        val typed = shown(c.from)
        answer = Answer(Tool.CONVERTER, where, shown(c.targets.first()), typed, target(c.targets.first()), c.targets.first().font)
        c.targets.drop(1).forEach { s -> rows += Result(Tool.CONVERTER.icon, Tool.CONVERTER.palette, shown(s), "$typed · $where", target(s), Tool.CONVERTER.picture, s.font) }
    }
    if (answer == null) HomeSearch.conversion(q, separator == ',', unitNames)?.let { c ->
        val where = res.getString(Tool.CONVERTER.title) + " · " + res.getString(c.category.name)
        val input = ConverterState.inputFor(c.value, c.from)
        fun shown(u: MeasureUnit) = localizeDecimal(formatValue(convert(c.value, c.from, u), u), separator) + unitGap(u) + u.symbol
        fun target(u: MeasureUnit) = SearchTarget(toolRoute(Tool.CONVERTER)) { ConverterStore.open(c.category, c.from, u, input) }
        val typed = localizeDecimal(formatValue(c.value, c.from), separator) + unitGap(c.from) + c.from.symbol
        answer = Answer(Tool.CONVERTER, where, shown(c.targets.first()), typed, target(c.targets.first()))
        c.targets.drop(1).forEach { u -> rows += Result(Tool.CONVERTER.icon, Tool.CONVERTER.palette, shown(u), "$typed · $where", target(u), Tool.CONVERTER.picture) }
    }

    if (answer == null) {
        val r = rates
        HomeSearch.currency(q, separator == ',', r?.let { it.perEuro.keys + "EUR" } ?: OFFLINE_CODES, homeCurrency(locale))?.let { c ->
            val money = res.getString(Tool.MONEY.title) + " · " + res.getString(R.string.money_mode_currency)
            fun shown(v: Double, code: String) = localizeDecimal(formatMoney(v, CurrencyState.decimals(code)).orEmpty(), separator) + " " + code
            val typed = shown(c.amount, c.from)
            fun target(to: String) = SearchTarget(toolRoute(Tool.MONEY)) {
                MoneyStore.setMode(MoneyMode.Currency)
                MoneyStore.currency { CurrencyState(CurrencyState.toInput(c.amount, c.from), c.from, to) }
            }
            if (r == null) {
                // no rates stored: Money explains them and switches them on
                rows += Result(Tool.MONEY.icon, Tool.MONEY.palette, typed, res.getString(R.string.money_rates_title) + " · " + money, target(c.targets.first()), Tool.MONEY.picture)
            } else {
                val day = r.date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
                c.targets.forEachIndexed { i, to ->
                    val v = CurrencyState(CurrencyState.toInput(c.amount, c.from), c.from, to).converted(r) ?: return@forEachIndexed
                    if (i == 0) answer = Answer(Tool.MONEY, money, shown(v, to), typed + " · " + res.getString(R.string.currency_rates_of, day), target(to))
                    else rows += Result(Tool.MONEY.icon, Tool.MONEY.palette, shown(v, to), "$typed · $money", target(to), Tool.MONEY.picture)
                }
            }
        }
    }

    // A sum or a conversion is all that was meant: no places or Look up hits for "12×3" or "5 ft".
    val worked = answer != null

    named.forEach { (part, tool) ->
        rows += if (tool != null) {
            Result(tool.icon, tool.palette, res.getString(tool.title), glance.status(tool), SearchTarget(toolRoute(tool)), tool.picture)
        } else {
            val p = part!!
            Result(p.tool?.icon ?: AppIcons.Tune, p.palette ?: p.tool?.palette, res.getString(p.label), res.getString(p.tool?.title ?: R.string.settings), p.target, p.picture ?: p.tool?.picture ?: R.drawable.tool_settings)
        }
    }

    // A place: its time now. Three letters at least, or an offset ("UTC+5:30").
    if (!worked && Tool.WORLD_CLOCK in tools && (f.length >= 3 || f.startsWith("utc") || f.startsWith("+"))) {
        val now = Instant.ofEpochMilli(minute)
        val found = places?.search(q, now).orEmpty().take(4)
        found.forEachIndexed { i, city ->
            val (time, about) = placeTime(city, now, locale, clock, res)
            val target = SearchTarget(toolRoute(Tool.WORLD_CLOCK))
            val where = res.getString(Tool.WORLD_CLOCK.title) + " · " + city.name(locale)
            if (i == 0 && answer == null && !exactName) answer = Answer(Tool.WORLD_CLOCK, where, time, about, target)
            else rows += Result(Tool.WORLD_CLOCK.icon, Tool.WORLD_CLOCK.palette, "$time  ${city.name(locale)}", about, target, Tool.WORLD_CLOCK.picture)
        }
    }

    // A colour's plain name ("Verkehrsrot") only when nothing else answered: "tan" and "Orange" mean other things too.
    if (answer == null && !exactName && Tool.COLOURS in tools && f.length >= 3) colours?.let { index ->
        index.named(q)?.let { colourAnswer(it.rgb, it, index) }
    }

    var searching = false
    if (!worked) {
        // any short word has a Morse spelling: too much noise here (typing "Morse" still finds the section)
        val hits = rememberHits(query)
        searching = hits == null
        hits.orEmpty().filter { it.section != LookupSection.MORSE && it.section.tool in tools }.forEach { hit ->
            rows += Result(hit.section.icon, hit.section.palette, hit.key, hit.value + " · " + res.getString(hit.section.title), SearchTarget(lookupRoute(hit.section, hit.query)), hit.section.picture)
        }
    }

    val shown = answer
    LazyColumn(modifier, contentPadding = contentPadding, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (shown != null) item { AnswerCard(shown) { onGo(shown.target) } }
        items(rows) { r -> ResultRow(r) { onGo(r.target) } }
        if (shown == null && rows.isEmpty() && !searching) item {
            Text(
                stringResource(R.string.lookup_nothing, q),
                style = AppType.label,
                color = appColors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
            )
        }
    }
}

/** Currencies recognised while no rates are stored, so the search can point to where they are switched on. */
private val OFFLINE_CODES = setOf("EUR", "USD", "GBP", "CHF", "JPY")

/** The currency of the phone's country, EUR when it has none. */
private fun homeCurrency(locale: Locale): String =
    runCatching { java.util.Currency.getInstance(locale).currencyCode }.getOrNull() ?: "EUR"

/** "°C" and "″" sit on the number, other symbols after a space. */
private fun unitGap(u: MeasureUnit) = if (u.symbol.startsWith("°") && u.symbol.length > 1 || u.symbol in setOf("°", "′", "″")) "" else " "

/** A place's time now, and a line on it: country, zone, hours from here, and the day if it isn't today. */
private fun placeTime(city: City, now: Instant, locale: Locale, clock: (Instant, ZoneId) -> String, res: Resources): Pair<String, String> {
    val zone = ZoneId.of(city.zone)
    val here = ZoneId.systemDefault()
    val rel = relative(now, zone, here, LocalDate.now(here))
    val offset = when {
        rel.offsetMinutes == 0 -> res.getString(R.string.worldclock_same)
        rel.offsetMinutes > 0 -> res.getString(R.string.worldclock_ahead, hoursText(rel.offsetMinutes))
        else -> res.getString(R.string.worldclock_behind, hoursText(rel.offsetMinutes))
    }
    val day = when (rel.dayDiff) {
        1 -> res.getString(R.string.worldclock_tomorrow)
        -1 -> res.getString(R.string.worldclock_yesterday)
        else -> null
    }
    val country = if (city.isZone) null else city.country(locale).takeIf { it.isNotEmpty() }
    return clock(now, zone) to listOfNotNull(country, zoneShort(zone, now, locale), offset, day).joinToString(" · ")
}

@Composable
private fun AnswerCard(a: Answer, onClick: () -> Unit) {
    val dark = appColors.isDark
    val p = a.tool.palette
    if (a.swatch != null) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.tint(dark))
                .pressable(label = a.where + ", " + a.big, onClick = onClick).padding(16.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(androidx.compose.ui.graphics.Color(a.swatch.r, a.swatch.g, a.swatch.b)))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(a.where.uppercase(locale = Locale.ROOT), style = AppType.small, color = p.ink(dark))
                FitText(a.big, style = AppType.title.copy(fontSize = 21.sp), color = appColors.text)
                FitText(a.small, style = AppType.label, color = p.ink(dark))
            }
        }
        return
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(p.tint(dark))
            .pressable(label = a.where + ", " + a.big, onClick = onClick)
            .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ToolPicture(a.tool.picture, 32.dp)
            Text(a.where, style = AppType.label, color = p.ink(dark), modifier = Modifier.weight(1f))
            Icon(AppIcons.Chevron, null, Modifier.size(20.dp), tint = p.ink(dark))
        }
        FitText(a.big, style = AppType.numeric.copy(fontSize = 40.sp, fontFamily = a.font ?: AppType.numeric.fontFamily), color = p.ink(dark))
        Text(a.small, style = AppType.button, color = p.ink(dark))
    }
}

@Composable
private fun ResultRow(r: Result, onClick: () -> Unit) {
    val dark = appColors.isDark
    val tint = r.palette?.tint(dark) ?: appColors.surface2
    val ink = r.palette?.ink(dark) ?: appColors.text
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(appColors.surface)
            .pressable(label = r.key + ", " + r.value, onClick = onClick)
            .padding(start = 12.dp, top = 8.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (r.picture != null) ToolPicture(r.picture, 40.dp)
        else Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(tint), contentAlignment = Alignment.Center) {
            Icon(r.icon, null, Modifier.size(20.dp), tint = ink)
        }
        Column(Modifier.weight(1f)) {
            Text(r.key, style = AppType.title.copy(fontSize = 18.sp, fontFamily = r.font ?: AppType.title.fontFamily), color = appColors.text)
            Text(r.value, style = AppType.small, color = appColors.muted)
        }
    }
}
