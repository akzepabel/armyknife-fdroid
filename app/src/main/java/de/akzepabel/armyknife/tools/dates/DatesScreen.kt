package de.akzepabel.armyknife.tools.dates

import android.content.res.Resources
import android.text.format.DateFormat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.tools.sun.SunCalc
import de.akzepabel.armyknife.tools.worldclock.rememberMinuteNow
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.AppSwitch
import de.akzepabel.armyknife.ui.components.ChoiceChip
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.RangeField
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.components.rememberSharedFit
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val palette = ToolPalettes.Dates

/** Today's date, moving on at midnight while the screen is open. */
@Composable
fun rememberToday(): LocalDate {
    val minute by rememberMinuteNow()
    return Instant.ofEpochMilli(minute).atZone(ZoneId.systemDefault()).toLocalDate()
}

/** Dates in the app's language, from a skeleton: "EEEdMMMyyyy" reads "Thu, 15 Oct 2026" or "Do., 15. Okt. 2026". */
@Composable
fun rememberDateFormat(skeleton: String): (LocalDate) -> String {
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale, skeleton) {
        val f = DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale)
        f::format
    }
}

private enum class Picking { From, To, Start }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatesScreen(onBack: () -> Unit) {
    val state by DatesStore.state.collectAsStateWithLifecycle()
    val today = rememberToday()
    var picking by remember { mutableStateOf<Picking?>(null) }

    ToolScaffold(
        stringResource(R.string.tool_dates),
        onBack,
        header = {
            Segmented(DatesMode.entries, state.mode, { m -> DatesStore.change { it.copy(mode = m) } }, { stringResource(it.label) }, modifier = Modifier.weight(1f), height = 48.dp, byLabel = true)
        },
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(remember(state.mode) { ScrollState(0) }).padding(top = 16.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (state.mode) {
                DatesMode.Today -> Today(state, today)
                DatesMode.Between -> Between(state, today, onPick = { picking = it })
                DatesMode.Add -> Add(state, today, onPick = { picking = Picking.Start })
                DatesMode.School -> SchoolTab(state, today)
            }
        }
    }

    picking?.let { which ->
        val current = when (which) {
            Picking.From -> state.from
            Picking.To -> state.to
            Picking.Start -> state.start
        } ?: today
        val pickerState = rememberDatePickerState(initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        val dark = appColors.isDark
        val colors = DatePickerDefaults.colors(
            containerColor = appColors.surface,
            selectedDayContainerColor = palette.accent,
            selectedYearContainerColor = palette.accent,
            todayDateBorderColor = palette.accent,
            todayContentColor = palette.ink(dark),
        )
        DatePickerDialog(
            onDismissRequest = { picking = null },
            confirmButton = {
                TextButton(onClick = {
                    pickerState.selectedDateMillis?.let { ms ->
                        val picked = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
                        val stored = DatesState.stored(picked, today)
                        DatesStore.change {
                            when (which) {
                                Picking.From -> it.copy(from = stored)
                                Picking.To -> it.copy(to = stored)
                                Picking.Start -> it.copy(start = stored)
                            }
                        }
                    }
                    picking = null
                }) { Text(stringResource(android.R.string.ok), style = AppType.button, color = palette.ink(dark)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = null }) { Text(stringResource(R.string.timer_cancel), style = AppType.button, color = appColors.muted) }
            },
            colors = colors,
        ) {
            DatePicker(pickerState, colors = colors)
        }
    }
}

/**
 * A date to pick: tap it for the calendar, or nudge it a day with − and +. [label] says
 * "· today" while the date follows today.
 */
@Composable
private fun DateRow(label: String, date: LocalDate, isToday: Boolean, onPick: () -> Unit, onDec: (() -> Unit)?, onInc: (() -> Unit)?) {
    val dark = appColors.isDark
    val format = rememberDateFormat("EEEdMMMyyyy")
    val shownLabel = if (isToday) "$label · ${stringResource(R.string.dates_today)}" else label
    val text = format(date)
    Row(
        // as tall as the Amount field under it in Add, its − and + placed the same
        Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(20.dp)).background(appColors.surface).padding(start = 12.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.weight(1f).height(64.dp).pressable(label = stringResource(R.string.dates_pick, shownLabel), onClick = onPick).padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(palette.tint(dark)), contentAlignment = Alignment.Center) {
                Icon(AppIcons.Dates, null, Modifier.size(20.dp), tint = palette.ink(dark))
            }
            Column(Modifier.padding(start = 12.dp)) {
                FitText(shownLabel, style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
                FitText(text, style = AppType.title.copy(fontSize = 18.sp), color = appColors.text)
            }
        }
        if (onDec != null && onInc != null) {
            CircleIconButton(AppIcons.Minus, stringResource(R.string.dates_day_earlier), onDec, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
            Box(Modifier.width(8.dp))
            CircleIconButton(AppIcons.Plus, stringResource(R.string.dates_day_later), onInc, size = 40.dp, iconSize = 18.dp, container = palette.tint(dark), content = palette.ink(dark))
        }
    }
}

@Composable
private fun ColumnScope.Today(state: DatesState, today: LocalDate) {
    val dark = appColors.isDark
    val res = LocalResources.current
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val date = rememberDateFormat("EEEdMMMyyyy")
    val long = rememberDateFormat("EEEEdMMMMyyyy")
    val f = remember(state, today, locale, res) { TodayFacts(state, today, res, date) }
    val a = f.a
    var choosingState by remember { mutableStateOf(false) }
    if (choosingState) StatePickerSheet(state.state, onDismiss = { choosingState = false }, onPick = { b -> DatesStore.change { it.copy(state = b) } })
    val shareText = rememberDatesText(today)

    Column(
        Modifier.fillMaxWidth().holdToCopy(text = shareText).clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 24.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            FitText(long(today), style = AppType.title.copy(fontSize = 18.sp), color = appColors.text, modifier = Modifier.weight(1f))
            ShareGlyph(tint = palette.ink(dark), size = 36.dp, text = shareText)
        }
        Row(Modifier.padding(top = 4.dp)) {
            Text(f.year, style = AppType.title.copy(fontSize = 24.sp), color = appColors.text, modifier = Modifier.weight(1f).alignByBaseline())
            Text(f.percent(a.dayOfYear, a.daysInYear), style = AppType.title.copy(fontSize = 24.sp), color = palette.ink(dark), modifier = Modifier.alignByBaseline())
        }
        Bar(a.dayOfYear.toFloat() / a.daysInYear, Modifier.padding(top = 8.dp))
        Text(
            f.daysLeft + if (a.leapYear) " · " + stringResource(R.string.dates_leap_year) else "",
            style = AppType.small,
            color = palette.ink(dark),
            modifier = Modifier.padding(top = 8.dp, bottom = 8.dp),
        )
        ProgressFact(stringResource(R.string.dates_quarter), f.quarter, a.dayOfQuarter.toFloat() / a.daysInQuarter)
        ProgressFact(stringResource(R.string.dates_month), f.month, a.dayOfMonth.toFloat() / a.daysInMonth)
        ProgressFact(f.weekName, f.week, a.dayOfWeek / 7f)
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface)) {
        InfoRow(f.holidayLabel, f.holiday, Modifier.pressable(label = stringResource(R.string.dates_holidays_title)) { choosingState = true }, chevron = true)
        state.state?.let { selected ->
            HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = appColors.muted.copy(alpha = 0.2f))
            val period = remember(selected, today) { SchoolHolidays.load(context).next(selected, today) }
            val name = period?.let { schoolPeriodTitle(it) } ?: stringResource(R.string.dates_school_no_region_data)
            val shortDate = rememberDateFormat("dMMM")
            val whenText = period?.let {
                if (it.contains(today)) schoolStatus(it, today) else {
                    val days = java.time.temporal.ChronoUnit.DAYS.between(today, it.first).toInt()
                    shortDate(it.first) + " – " + shortDate(it.last) + " · " + pluralStringResource(R.plurals.dates_school_in, days, days)
                }
            }.orEmpty()
            InfoRow(stringResource(R.string.dates_school_title) + " · " + selected.short, name to whenText,
                Modifier.pressable(label = stringResource(R.string.dates_school_title)) { DatesStore.change { it.copy(mode = DatesMode.School) } }, chevron = true, opens = true)
        }
        HorizontalDivider(Modifier.padding(horizontal = 24.dp), color = appColors.muted.copy(alpha = 0.2f))
        InfoRow(stringResource(R.string.dates_next_season), f.season)
    }

    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(top = 16.dp)) {
        Overline(stringResource(R.string.dates_other_calendars), Modifier.padding(horizontal = 20.dp))
        val all = remember(today, locale, res) { OtherCalendar.entries.map { it to otherDate(it, today, res) } }
        all.filter { it.first.primary }.forEach { (c, d) -> CalendarRow(stringResource(c.title), d) }
        val now by produceState(Instant.now()) {
            while (true) {
                kotlinx.coroutines.delay(1000 - System.currentTimeMillis() % 1000)
                value = Instant.now()
            }
        }
        TimeCount.entries.forEach { CalendarRow(stringResource(it.title), it.format(now, locale)) }
        AnimatedVisibility(state.calendarsOpen) {
            Column { all.filterNot { it.first.primary }.forEach { (c, d) -> CalendarRow(stringResource(c.title), d) } }
        }
        val label = stringResource(if (state.calendarsOpen) R.string.dates_fewer_calendars else R.string.dates_more_calendars)
        Row(
            Modifier.fillMaxWidth().height(48.dp).pressable(label = label) { DatesStore.change { it.copy(calendarsOpen = !it.calendarsOpen) } }.padding(horizontal = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = AppType.label, color = palette.ink(dark), modifier = Modifier.weight(1f))
            Icon(if (state.calendarsOpen) AppIcons.ChevronUp else AppIcons.ChevronDown, null, Modifier.size(16.dp), tint = palette.ink(dark))
        }
    }
    Text(stringResource(R.string.dates_calendars_source), style = AppType.small, color = appColors.muted, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp))
}

/** A thin bar filled to [fraction]. */
@Composable
private fun Bar(fraction: Float, modifier: Modifier = Modifier) {
    val dark = appColors.isDark
    Box(modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(palette.ink(dark).copy(alpha = 0.15f))) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(CircleShape).background(palette.accent))
    }
}

/** A [Fact] row with a bar under it. */
@Composable
private fun ProgressFact(label: String, value: String, fraction: Float) {
    Fact(label, value)
    Bar(fraction, Modifier.padding(bottom = 8.dp))
}

/** A label over a name, with its date and how far off it is beside it. */
@Composable
private fun InfoRow(label: String, value: Pair<String, String>, modifier: Modifier = Modifier, chevron: Boolean = false, opens: Boolean = false) {
    val dark = appColors.isDark
    Row(modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = AppType.small, color = appColors.muted)
            Text(value.first, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
            Text(value.second, style = AppType.small, color = palette.ink(dark))
        }
        if (chevron) Icon(if (opens) AppIcons.Forward else AppIcons.ChevronDown, null, Modifier.padding(start = 8.dp).size(if (opens) 20.dp else 16.dp), tint = palette.ink(dark))
    }
}

@Composable
private fun CalendarRow(name: String, date: String) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)) {
        Text(name, style = AppType.small, color = appColors.muted)
        Text(date, style = AppType.label.copy(fontSize = 15.sp), color = appColors.text)
    }
}

@Composable
private fun ColumnScope.Between(state: DatesState, today: LocalDate, onPick: (Picking) -> Unit) {
    val dark = appColors.isDark
    val from = state.from ?: today
    val to = state.to ?: today
    DateRow(
        stringResource(R.string.dates_from), from, state.from == null, { onPick(Picking.From) },
        onDec = { DatesStore.change { it.copy(from = DatesState.stored(from.minusDays(1), today)) } },
        onInc = { DatesStore.change { it.copy(from = DatesState.stored(from.plusDays(1), today)) } },
    )
    DateRow(
        stringResource(R.string.dates_to), to, state.to == null, { onPick(Picking.To) },
        onDec = { DatesStore.change { it.copy(to = DatesState.stored(to.minusDays(1), today)) } },
        onInc = { DatesStore.change { it.copy(to = DatesState.stored(to.plusDays(1), today)) } },
    )

    var choosingState by remember { mutableStateOf(false) }
    if (choosingState) StatePickerSheet(state.state, onDismiss = { choosingState = false }, onPick = { b -> DatesStore.change { it.copy(state = b) } })

    val span = DateMath.between(from, to, state.bothDays, state.state, state.saturdays)
    val firstIncluded = if (state.bothDays) minOf(from, to) else minOf(from, to).plusDays(1)
    val lastIncluded = maxOf(from, to)
    val skipped = if (firstIncluded <= lastIncluded) Holidays.between(firstIncluded, lastIncluded, state.state)
        .filter { (d, _) -> DateMath.isWorkday(d, state.saturdays) } else emptyList()
    val local = if (firstIncluded <= lastIncluded) Holidays.listedBetween(firstIncluded, lastIncluded, state.state)
        .filter { (_, holiday) -> state.state?.let { !holiday.appliesIn(it) } == true } else emptyList()
    val n = kotlin.math.abs(span.days)
    val calendar = buildList {
        if (span.years > 0) add(pluralStringResource(R.plurals.dates_n_years, span.years, span.years))
        if (span.months > 0) add(pluralStringResource(R.plurals.dates_n_months, span.months, span.months))
        if (span.monthRestDays > 0 || isEmpty()) add(pluralStringResource(R.plurals.dates_n_days, span.monthRestDays, span.monthRestDays))
    }.joinToString(", ")
    val weeks = buildList {
        if (span.weeks > 0) add(pluralStringResource(R.plurals.dates_n_weeks, span.weeks.toInt(), span.weeks.toInt()))
        if (span.weekRestDays > 0 || isEmpty()) add(pluralStringResource(R.plurals.dates_n_days, span.weekRestDays.toInt(), span.weekRestDays.toInt()))
    }.joinToString(", ")
    val shareText = rememberDatesText(today)
    Column(
        Modifier.fillMaxWidth().holdToCopy(text = shareText).clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 24.dp, vertical = 16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row {
            Text(
                (if (span.days < 0) "−" else "") + (formatNumber(n.toDouble()) ?: "$n"),
                style = AppType.numeric.copy(fontSize = 72.sp, lineHeight = 76.sp),
                color = appColors.text,
                modifier = Modifier.alignByBaseline(),
            )
            Text(
                pluralStringResource(R.plurals.dates_days_word, n.toInt(), n.toInt()),
                style = AppType.title.copy(fontSize = 24.sp),
                color = palette.ink(dark),
                modifier = Modifier.padding(start = 8.dp).alignByBaseline(),
            )
            Spacer(Modifier.weight(1f))
            ShareGlyph(tint = palette.ink(dark), modifier = Modifier.align(Alignment.Top), text = shareText)
        }
        // each switch sits by the number it changes: the start day under the days
        SwitchPill(
            stringResource(R.string.dates_both_days), state.bothDays, { b -> DatesStore.change { it.copy(bothDays = b) } },
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 12.dp),
        )
        Fact(stringResource(R.string.dates_weeks), weeks)
        Fact(stringResource(R.string.dates_months), calendar)
        Fact(stringResource(R.string.dates_calendar_weeks), "${DateMath.isoWeek(from)} → ${DateMath.isoWeek(to)}")
        HorizontalDivider(color = palette.ink(dark).copy(alpha = 0.15f))
        Row(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
            Text(stringResource(R.string.dates_working_days), style = AppType.label, color = palette.ink(dark), modifier = Modifier.weight(1f).alignByBaseline())
            Text(formatNumber(span.workingDays.toDouble()) ?: "", style = AppType.numeric.copy(fontSize = 28.sp), color = appColors.text, modifier = Modifier.alignByBaseline())
        }
        WorkingDayOptions(state) { choosingState = true }
    }
    val shortDate = rememberDateFormat("dMMM")
    val res = LocalResources.current
    if (state.state != null) Text(
        buildList {
            if (skipped.isEmpty() && local.isEmpty()) add(res.getString(R.string.dates_no_holidays, state.state.title(res.configuration.locales[0])))
            if (skipped.isNotEmpty()) add(res.getString(R.string.dates_holidays_not_counted, skipped.joinToString(", ") { (d, h) ->
                h.name(res, res.configuration.locales[0]) + " " + shortDate(d) + (h.noteIn(state.state)?.let { " · ${res.getString(it)}" } ?: "")
            }))
            if (local.isNotEmpty()) add(res.getString(R.string.dates_holidays_local, local.joinToString(", ") { (d, h) ->
                h.name(res, res.configuration.locales[0]) + " " + shortDate(d) + (h.noteIn(state.state)?.let { " · ${res.getString(it)}" } ?: "")
            }))
        }.joinToString("\n"),
        style = AppType.small,
        color = appColors.muted,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    )
}

@Composable
private fun Fact(label: String, value: String) {
    val dark = appColors.isDark
    HorizontalDivider(color = palette.ink(dark).copy(alpha = 0.15f))
    Row(Modifier.fillMaxWidth().heightIn(min = 42.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = AppType.label, color = palette.ink(dark), modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(value, style = AppType.label, color = appColors.text, textAlign = TextAlign.End)
    }
}

@Composable
private fun ColumnScope.Add(state: DatesState, today: LocalDate, onPick: () -> Unit) {
    val dark = appColors.isDark
    val start = state.start ?: today
    DateRow(stringResource(R.string.dates_start), start, state.start == null, onPick, onDec = null, onInc = null)
    Segmented(
        listOf(false, true),
        state.earlier,
        { e -> DatesStore.change { it.copy(earlier = e) } },
        { stringResource(if (it) R.string.dates_earlier else R.string.dates_later) },
        modifier = Modifier.fillMaxWidth(),
        height = 48.dp,
    )
    RangeField(
        stringResource(R.string.dates_amount),
        state.amount,
        palette,
        onSet = { n -> DatesStore.change { it.copy(amount = n.coerceIn(0, DatesState.MAX_AMOUNT)) } },
        onDec = { DatesStore.change { it.copy(amount = (it.amount - 1).coerceAtLeast(0)) } },
        onInc = { DatesStore.change { it.copy(amount = (it.amount + 1).coerceAtMost(DatesState.MAX_AMOUNT)) } },
        modifier = Modifier.fillMaxWidth(),
        maxDigits = 5,
    )
    // Five units on a grid of three columns: the calendar units, then working days across two
    // columns, so every chip keeps the same text size.
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cell = (maxWidth - 16.dp) / 3
        val units = listOf(R.string.dates_unit_days, R.string.dates_unit_weeks, R.string.dates_unit_months, R.string.dates_unit_years).map { stringResource(it) }
        val style = rememberSharedFit(units, cell - 24.dp, AppType.label)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(listOf(DateUnit.Days, DateUnit.Weeks, DateUnit.Months), listOf(DateUnit.Years, DateUnit.WorkingDays)).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { u ->
                        val label = stringResource(
                            when (u) {
                                DateUnit.Days -> R.string.dates_unit_days
                                DateUnit.WorkingDays -> R.string.dates_unit_working_days
                                DateUnit.Weeks -> R.string.dates_unit_weeks
                                DateUnit.Months -> R.string.dates_unit_months
                                DateUnit.Years -> R.string.dates_unit_years
                            },
                        )
                        ChoiceChip(label, state.unit == u, { DatesStore.change { it.copy(unit = u) } }, Modifier.width(if (u == DateUnit.WorkingDays) cell * 2 + 8.dp else cell), style = style)
                    }
                }
            }
        }
    }
    var choosingState by remember { mutableStateOf(false) }
    if (choosingState) StatePickerSheet(state.state, onDismiss = { choosingState = false }, onPick = { b -> DatesStore.change { it.copy(state = b) } })

    val result = state.result(today)
    val days = java.time.temporal.ChronoUnit.DAYS.between(today, result).toInt()
    val relative = when {
        days == 0 -> stringResource(R.string.dates_today_result)
        days > 0 -> pluralStringResource(R.plurals.dates_in_days, days, formatNumber(days.toDouble()) ?: "$days")
        else -> pluralStringResource(R.plurals.dates_days_ago, -days, formatNumber(-days.toDouble()) ?: "${-days}")
    }
    val shareText = rememberDatesText(today)
    Column(
        Modifier.fillMaxWidth().holdToCopy(text = shareText).clip(RoundedCornerShape(28.dp)).background(palette.tint(dark)).padding(horizontal = 24.dp, vertical = 16.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Overline(stringResource(R.string.dates_result), Modifier.weight(1f))
            ShareGlyph(tint = palette.ink(dark), size = 36.dp, text = shareText)
        }
        Text(rememberDateFormat("EEEEdMMMMyyyy")(result), style = AppType.headline, color = appColors.text)
        Text(stringResource(R.string.dates_week, DateMath.isoWeek(result)) + " · " + relative, style = AppType.label, color = palette.ink(dark))
        if (state.unit == DateUnit.WorkingDays) WorkingDayOptions(state, Modifier.padding(top = 4.dp)) { choosingState = true }
    }
}

/**
 * What counts as a working day, in the result card under the working days: Saturdays as a
 * switch and the state's holidays as a field that opens the list. One above the other, full
 * width: side by side, "Feiertage: Keine" wouldn't fit at 360 dp.
 */
@Composable
private fun WorkingDayOptions(state: DatesState, modifier: Modifier = Modifier, onChooseState: () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SwitchPill(stringResource(R.string.dates_saturdays), state.saturdays, { b -> DatesStore.change { it.copy(saturdays = b) } }, Modifier.fillMaxWidth())
        HolidayChip(state.state, onChooseState, Modifier.fillMaxWidth())
    }
}

/** A switch with its label on a 48 dp pill, the whole pill switching it. */
@Composable
private fun SwitchPill(
    text: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(appColors.surface)
            .toggleable(checked, role = Role.Switch) {
                Vibration.click()
                onChange(it)
            }
            .semantics { contentDescription = text }
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FitText(text, style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
        AppSwitch(
            checked, onChange, text, onColor = palette.accent, width = 44.dp, height = 28.dp,
            modifier = Modifier.padding(start = 8.dp).clearAndSetSemantics {},
        )
    }
}

/** Which state's public holidays count, by its abbreviation, as a field that opens the list of names. */
@Composable
private fun HolidayChip(state: Region?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = appColors.isDark
    val label = stringResource(R.string.dates_holidays_label, state?.short ?: stringResource(R.string.dates_holidays_none))
    val spoken = stringResource(R.string.dates_holidays_label, state?.title(LocalConfiguration.current.locales[0]) ?: stringResource(R.string.dates_holidays_none))
    Row(
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .background(appColors.surface)
            .pressable(label = spoken, onClick = onClick)
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FitText(label, style = AppType.label, color = palette.ink(dark), modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronDown, null, Modifier.padding(start = 8.dp).size(16.dp), tint = palette.ink(dark))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatePickerSheet(current: Region?, onDismiss: () -> Unit, onPick: (Region?) -> Unit, school: Boolean = false) {
    val dark = appColors.isDark
    val locale = LocalConfiguration.current.locales[0]
    var country by remember { mutableStateOf<String?>(null) }
    val countries = remember(locale, school) {
        (if (school) listOf("DE", "FR", "NL", "AT", "PT") else Holidays.countries).sortedWith(
            compareBy<String> { if (it == "DE") 0 else 1 }.thenBy { Locale("", it).getDisplayCountry(locale) },
        )
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = appColors.surface) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (country != null) TextButton(onClick = { country = null }) { Text(stringResource(R.string.dates_picker_back)) }
            Text(stringResource(if (country == null) R.string.dates_picker_country else R.string.dates_picker_subdivision),
                style = AppType.screenTitle, color = appColors.text)
        }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (country == null) {
                item {
                    PickerRow(stringResource(R.string.dates_holidays_none), null, current == null, dark) {
                        onPick(null); onDismiss()
                    }
                }
                items(countries) { code ->
                    val name = Locale("", code).getDisplayCountry(locale)
                    PickerRow(name, code, current?.country == code, dark) {
                        if (school && code == "PT") { onPick(Region("PT")); onDismiss() }
                        else if (school || Holidays.subdivisions(code).isNotEmpty()) country = code
                        else { onPick(Region(code)); onDismiss() }
                    }
                }
            } else {
                val chosen = country!!
                if (!school) item {
                    val region = Region(chosen)
                    PickerRow(stringResource(R.string.dates_picker_whole_country), chosen, current == region, dark) {
                        onPick(region); onDismiss()
                    }
                }
                items(if (school) when (chosen) {
                    "FR" -> listOf("ZA", "ZB", "ZC").map { Region("FR", it) }
                    "NL" -> listOf("N", "M", "Z").map { Region("NL", it) }
                    else -> Holidays.subdivisions(chosen)
                } else Holidays.subdivisions(chosen)) { region ->
                    PickerRow(region.title(locale), region.short, current == region, dark) {
                        onPick(region); onDismiss()
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerRow(name: String, short: String?, selected: Boolean, dark: Boolean, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().pressable(label = name, onClick = onClick)
        .background(if (selected) palette.tint(dark) else Color.Transparent).padding(horizontal = 24.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = AppType.body, color = if (selected) palette.ink(dark) else appColors.text,
            modifier = Modifier.weight(1f))
        if (short != null) Text(short, style = AppType.label, color = appColors.muted, modifier = Modifier.padding(start = 12.dp))
    }
}

/** The result as text: the span between two dates with its facts, or the date reached. */
private fun datesShareText(state: DatesState, today: LocalDate, res: Resources, date: (LocalDate) -> String, school: SchoolHolidays): String = when (state.mode) {
    DatesMode.Today -> TodayFacts(state, today, res, date).text()
    DatesMode.Between -> {
        val from = state.from ?: today
        val to = state.to ?: today
        val span = DateMath.between(from, to, state.bothDays, state.state, state.saturdays)
        val n = kotlin.math.abs(span.days).toInt()
        fun days(d: Int) = res.getQuantityString(R.plurals.dates_n_days, d, d)
        val weeks = listOfNotNull(
            span.weeks.toInt().takeIf { it > 0 }?.let { res.getQuantityString(R.plurals.dates_n_weeks, it, it) },
            span.weekRestDays.toInt().takeIf { it > 0 || span.weeks == 0L }?.let(::days),
        ).joinToString(", ")
        val calendar = listOfNotNull(
            span.years.takeIf { it > 0 }?.let { res.getQuantityString(R.plurals.dates_n_years, it, it) },
            span.months.takeIf { it > 0 }?.let { res.getQuantityString(R.plurals.dates_n_months, it, it) },
            span.monthRestDays.takeIf { it > 0 || (span.years == 0 && span.months == 0) }?.let(::days),
        ).joinToString(", ")
        listOfNotNull(
            date(from) + " → " + date(to) + ": " + (if (span.days < 0) "−" else "") + n + " " + res.getQuantityString(R.plurals.dates_days_word, n, n),
            res.getString(R.string.dates_weeks) + ": " + weeks,
            res.getString(R.string.dates_months) + ": " + calendar,
            res.getString(R.string.dates_working_days) + ": " + span.workingDays + (state.state?.let { " (" + it.title(res.configuration.locales[0]) + ")" } ?: ""),
        ).joinToString("\n")
    }
    DatesMode.School -> schoolShareText(state, today, res, date, school)
    DatesMode.Add -> {
        val start = state.start ?: today
        val unit = res.getString(
            when (state.unit) {
                DateUnit.Days -> R.string.dates_unit_days
                DateUnit.WorkingDays -> R.string.dates_unit_working_days
                DateUnit.Weeks -> R.string.dates_unit_weeks
                DateUnit.Months -> R.string.dates_unit_months
                DateUnit.Years -> R.string.dates_unit_years
            },
        )
        date(start) + (if (state.earlier) " − " else " + ") + state.amount + " " + unit + " = " + date(state.result(today))
    }
}

/** The share glyph in the result card, and the text it and holding the card share. */
@Composable
private fun rememberDatesText(today: LocalDate): () -> String {
    val res = LocalResources.current
    val context = LocalContext.current
    val date = rememberDateFormat("EEEdMMMyyyy")
    val school = remember { SchoolHolidays.load(context) }
    return { datesShareText(DatesStore.state.value, today, res, date, school) }
}
