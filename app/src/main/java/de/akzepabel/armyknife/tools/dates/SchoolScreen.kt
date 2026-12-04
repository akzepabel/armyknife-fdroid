package de.akzepabel.armyknife.tools.dates

import android.content.res.Resources
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.formatNumber
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private val firstPalette = ToolPalettes.Dates
private val secondPalette = ToolPalettes.Spot

@StringRes
internal fun schoolNameTitle(name: SchoolName): Int = when (name) {
    SchoolName.autumn -> R.string.dates_school_kind_autumn
    SchoolName.christmas -> R.string.dates_school_kind_christmas
    SchoolName.winter -> R.string.dates_school_kind_winter
    SchoolName.easter -> R.string.dates_school_name_easter
    SchoolName.spring -> R.string.dates_school_name_spring
    SchoolName.easterSpring -> R.string.dates_school_kind_easter
    SchoolName.ascension -> R.string.dates_school_name_ascension
    SchoolName.whitsun -> R.string.dates_school_name_whitsun
    SchoolName.ascensionWhitsun -> R.string.dates_school_kind_whitsun
    SchoolName.summer -> R.string.dates_school_kind_summer
    SchoolName.repentance -> R.string.holiday_repentance
}

@StringRes
internal fun schoolTitle(period: SchoolPeriod): Int = schoolNameTitle(period.name)

@Composable
internal fun schoolPeriodTitle(period: SchoolPeriod): String = schoolPeriodTitle(period, LocalResources.current)

internal fun schoolPeriodTitle(period: SchoolPeriod, res: Resources): String = period.sourceName ?: res.getString(schoolTitle(period))

@Composable
internal fun schoolStatus(period: SchoolPeriod, today: LocalDate): String = schoolStatus(period, today, LocalResources.current, rememberDateFormat("EEEdMMM"))

/** "now, until Fri 8 Jan" while they're on, else "from Thu 24 Dec · in 46 days"; [date] as EEEdMMM. */
internal fun schoolStatus(period: SchoolPeriod, today: LocalDate, res: Resources, date: (LocalDate) -> String): String =
    if (period.contains(today)) res.getString(R.string.dates_school_now_until, date(period.last))
    else {
        val n = ChronoUnit.DAYS.between(today, period.first).toInt()
        res.getString(R.string.dates_school_from, date(period.first), res.getQuantityString(R.plurals.dates_school_in, n, n))
    }

internal fun schoolShareText(state: DatesState, today: LocalDate, res: Resources, date: (LocalDate) -> String, school: SchoolHolidays): String {
    val year = state.schoolYear ?: school.yearOfRegion(state.state, today)
    if (year !in school.schoolYears) return res.getString(R.string.dates_school_no_data)
    if (listOfNotNull(state.state, state.compareState).any { !school.hasData(it, year) })
        return res.getString(R.string.dates_school_no_region_data)
    val lines = mutableListOf(res.getString(R.string.dates_school_year, year, (year + 1) % 100))
    for (land in listOfNotNull(state.state, state.compareState).distinct()) {
        val entries = school.periods(land, year).filter { it.kind != SchoolKind.repentance }.map { it.first to ("${land.short} · ${it.sourceName ?: res.getString(schoolTitle(it))}: ${date(it.first)}${if (it.first == it.last) "" else " – ${date(it.last)}"}${if (it.free) " · ${res.getString(R.string.dates_school_free)}" else ""}") } +
            school.cards(land, null, year).filterIsInstance<SchoolYearCard.PublicHoliday>().map { card ->
                val status = school.status(land, card.date)
                val kind = when {
                    status.publicHoliday -> res.getString(R.string.dates_school_public)
                    status.vacation?.kind == SchoolKind.repentance -> res.getString(R.string.dates_school_free)
                    card.holiday.noteIn(land) != null -> res.getString(R.string.dates_school_public_local, res.getString(card.holiday.noteIn(land)!!))
                    else -> res.getString(R.string.dates_school_school_day)
                }
                card.date to "${land.short} · ${card.holiday.name(res, res.configuration.locales[0])}: ${date(card.date)} · $kind"
            }
        entries.sortedBy { it.first }.forEach { (_, line) ->
            lines += line
        }
    }
    return lines.joinToString("\n")
}

@Composable
internal fun SchoolTab(state: DatesState, today: LocalDate) {
    val context = LocalContext.current
    val res = LocalResources.current
    val school = remember { SchoolHolidays.load(context) }
    val firstState = state.state
    val secondState = state.compareState
    val currentYear = school.yearOfRegion(firstState, today)
    val year = state.schoolYear ?: currentYear
    val date = rememberDateFormat("dMMM")
    val shareDate = rememberDateFormat("EEEdMMMyyyy")
    val shareText = { schoolShareText(DatesStore.state.value, today, res, shareDate, school) }
    var picker by remember { mutableStateOf<Int?>(null) }
    picker?.let { which ->
        StatePickerSheet(if (which == 1) firstState else secondState,
            onDismiss = { picker = null },
            onPick = { b -> DatesStore.change { if (which == 1) it.copy(state = b) else it.copy(compareState = b) } },
            school = true)
    }
    val dark = appColors.isDark
    val firstColor = if (dark) firstPalette.ink(true) else firstPalette.accent
    val secondColor = if (dark) secondPalette.ink(true) else secondPalette.accent

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        SchoolStateChip(firstState, stringResource(R.string.dates_school_pick), firstColor, stringResource(R.string.dates_school_first), Modifier.weight(1f)) { picker = 1 }
        Text(stringResource(R.string.dates_school_vs), style = AppType.small, color = appColors.muted)
        SchoolStateChip(secondState, stringResource(R.string.dates_school_compare), secondColor, stringResource(R.string.dates_school_second), Modifier.weight(1f)) { picker = 2 }
    }
    if (year !in school.schoolYears || listOfNotNull(firstState, secondState).any { !school.hasData(it, year) }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.dates_school_year, year, (year + 1) % 100), style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
                YearArrows(year, school, currentYear)
            }
            Text(stringResource(if (year !in school.schoolYears) R.string.dates_school_no_data else R.string.dates_school_no_region_data), style = AppType.body, color = appColors.muted)
        }
        return
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
            FitText(stringResource(R.string.dates_school_year, year, (year + 1) % 100), style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
            ShareGlyph(tint = firstPalette.ink(dark), size = 40.dp, text = shareText)
            Spacer(Modifier.width(8.dp))
            YearArrows(year, school, currentYear)
        }
        val (from, to) = school.span(listOfNotNull(firstState, secondState), year)
        var ym = YearMonth.from(from)
        while (ym <= YearMonth.from(to)) {
            SchoolMonthRow(ym, from, to, year, firstState, secondState, school, today, firstColor, secondColor)
            ym = ym.plusMonths(1)
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            firstState?.let { SchoolLegend(it.short, firstColor) }
            secondState?.let { SchoolLegend(it.short, secondColor) }
            SchoolLegend(stringResource(R.string.dates_school_public), appColors.text, dot = true)
            SchoolLegend(stringResource(R.string.dates_school_today), appColors.text, outline = true)
        }
    }
    firstState?.let { home ->
        SchoolSummary(school.summary(home, year), home, secondState?.let { nextTogether(school, home, it, year, today) },
            secondState != null, today, date)
    }
    val holidayDate = rememberDateFormat("EEEdMMM")
    val cards = school.cards(firstState, secondState, year)
    val yearHeadings = calendarYearHeadings(cards)
    cards.forEachIndexed { index, card ->
        yearHeadings[index]?.let { calendarYear ->
            Text(calendarYear.toString(), style = AppType.overline.copy(fontSize = 12.sp), color = appColors.muted,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).semantics { heading() })
        }
        when (card) {
            // School holidays: filled cards with a larger heading.
            is SchoolYearCard.Vacation -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(appColors.surface).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Days from today count by the first (home) state's dates.
                CardHeading((card.a.firstOrNull() ?: card.b.first()).sourceName ?: stringResource(schoolNameTitle(card.name)),
                    relativeDays(card.first, card.last, today), vacation = true)
                card.a.forEach { SchoolPeriodRow(it, firstColor, date, named = it.sourceName != null || it.name != card.name) }
                card.b.forEach { SchoolPeriodRow(it, secondColor, date, named = it.sourceName != null || it.name != card.name) }
                if (firstState != null && secondState != null) {
                    val n = SchoolHolidays.overlapDays(card.a, card.b)
                    Text(if (n == 0) stringResource(R.string.dates_school_not_together) else stringResource(R.string.dates_school_together, pluralStringResource(R.plurals.dates_school_days, n, n)), style = AppType.small, color = firstPalette.ink(dark))
                }
            }
            // Public holidays: outlined cards, indented under the first state's school holidays they fall in.
            is SchoolYearCard.PublicHoliday -> Column(Modifier.fillMaxWidth()
                .padding(start = if (firstState != null && school.status(firstState, card.date).vacation?.takeIf { it.kind != SchoolKind.repentance } != null) 24.dp else 0.dp)
                .border(1.dp, appColors.outline, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardHeading(card.holiday.name(res, res.configuration.locales[0]), relativeDays(card.date, card.date, today), vacation = false)
                firstState?.let { SchoolPublicHolidayRow(it, card.date, card.byRegion[it] ?: card.holiday, school.status(it, card.date), firstColor, holidayDate,
                    ownName = card.byRegion[it]?.takeIf { own -> own != card.holiday }?.name(res, res.configuration.locales[0])) }
                secondState?.let { SchoolPublicHolidayRow(it, card.date, card.byRegion[it] ?: card.holiday, school.status(it, card.date), secondColor, holidayDate,
                    ownName = card.byRegion[it]?.takeIf { own -> own != card.holiday }?.name(res, res.configuration.locales[0])) }
                if (firstState != null && secondState != null) {
                    val bothOff = school.status(firstState, card.date).isOff(card.date) && school.status(secondState, card.date).isOff(card.date)
                    Text(stringResource(if (bothOff) R.string.dates_school_both_off else R.string.dates_school_not_both_off), style = AppType.small, color = firstPalette.ink(dark))
                }
            }
        }
    }
    listOfNotNull(firstState, secondState).map { it.country }.distinct().forEach { country ->
        val line = when (country) {
            "DE" -> stringResource(R.string.dates_school_source, school.stand.getValue(year)) + " " + stringResource(R.string.dates_school_bavaria_source)
            "FR" -> stringResource(R.string.dates_school_source_fr, school.foreignStand.getValue(country to year))
            "NL" -> stringResource(R.string.dates_school_source_nl, school.foreignStand.getValue(country to year))
            "AT" -> stringResource(R.string.dates_school_source_at, school.foreignStand.getValue(country to year))
            else -> stringResource(R.string.dates_school_source_pt, school.foreignStand.getValue(country to year))
        }
        Text(line, style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.padding(horizontal = 8.dp))
    }
}

/** The first state's school year: public holidays, school-holiday days, and the next days both states are off. */
@Composable
private fun SchoolSummary(summary: SchoolHolidays.YearSummary, home: Region, next: Pair<LocalDate, LocalDate>?, compared: Boolean, today: LocalDate, date: (LocalDate) -> String) {
    val dark = appColors.isDark
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(firstPalette.tint(dark)).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(home.short, style = AppType.overline, color = firstPalette.ink(dark))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) {
                Text(formatNumber(summary.holidays.toDouble()) ?: "${summary.holidays}", style = AppType.title.copy(fontSize = 34.sp), color = appColors.text)
                Text(pluralStringResource(R.plurals.dates_school_sum_holidays, summary.holidays), style = AppType.label, color = firstPalette.ink(dark))
            }
            Column(Modifier.weight(1f)) {
                Text(formatNumber(summary.vacationDays.toDouble()) ?: "${summary.vacationDays}", style = AppType.title.copy(fontSize = 34.sp), color = appColors.text)
                Text(pluralStringResource(R.plurals.dates_school_sum_vacation, summary.vacationDays), style = AppType.label, color = firstPalette.ink(dark))
            }
        }
        // Full width, so it stays on one line at 360 dp.
        Text(stringResource(R.string.dates_school_sum_weekend,
            pluralStringResource(R.plurals.dates_school_sum_saturday, summary.onSaturday, summary.onSaturday),
            pluralStringResource(R.plurals.dates_school_sum_sunday, summary.onSunday, summary.onSunday)),
            style = AppType.small, color = appColors.muted)
        if (compared) {
            val value = next?.let { (from, to) ->
                val n = ChronoUnit.DAYS.between(from, to).toInt() + 1
                (if (from == to) date(from) else date(from) + " – " + date(to)) + " · " + pluralStringResource(R.plurals.dates_school_days, n, n) +
                    " · " + relativeDays(from, to, today)
            } ?: stringResource(R.string.dates_school_none)
            Text(stringResource(R.string.dates_school_both_next, value), style = AppType.small, color = firstPalette.ink(dark))
        }
    }
}

/** A card's heading, with how far the card's days are from today at the right. */
@Composable
private fun CardHeading(title: String, relative: String, vacation: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = if (vacation) AppType.title.copy(fontSize = 18.sp) else AppType.label,
            color = if (vacation) appColors.text else appColors.muted, modifier = Modifier.weight(1f).alignByBaseline())
        Text(relative, style = AppType.small.copy(fontSize = 12.sp), color = firstPalette.ink(appColors.isDark), maxLines = 1, softWrap = false, modifier = Modifier.alignByBaseline())
    }
}

/** "in 5 days" before [first], "now" or "today" from [first] to [last], "5 days ago" counted from [last] after it. */
@Composable
internal fun relativeDays(first: LocalDate, last: LocalDate, today: LocalDate): String {
    val until = ChronoUnit.DAYS.between(today, first).toInt()
    val since = ChronoUnit.DAYS.between(last, today).toInt()
    return when {
        until > 0 -> pluralStringResource(R.plurals.dates_in_days, until, formatNumber(until.toDouble()) ?: "$until")
        since > 0 -> pluralStringResource(R.plurals.dates_days_ago, since, formatNumber(since.toDouble()) ?: "$since")
        first == last -> stringResource(R.string.dates_today)
        else -> stringResource(R.string.dates_school_ongoing)
    }
}

/** The next stretch of days, from today or the school year's start, on which both states are off. */
internal fun nextTogether(school: SchoolHolidays, a: Bundesland, b: Bundesland, year: Int, today: LocalDate): Pair<LocalDate, LocalDate>? {
    return nextTogether(school, a.region, b.region, year, today)
}
internal fun nextTogether(school: SchoolHolidays, a: Region, b: Region, year: Int, today: LocalDate): Pair<LocalDate, LocalDate>? {
    val (from, end) = school.span(listOf(a, b), year)
    val start = maxOf(today, from)
    var day = start
    while (day <= end && !(school.offTogether(a, b, year, day) && school.offTogether(b, a, year, day))) day = day.plusDays(1)
    if (day > end) return null
    val first = day
    while (day < end && school.offTogether(a, b, year, day.plusDays(1)) && school.offTogether(b, a, year, day.plusDays(1))) day = day.plusDays(1)
    return first to day
}

/** ‹ and › between the school years KMK has published (and the current one, even without data). */
@Composable
private fun YearArrows(year: Int, school: SchoolHolidays, currentYear: Int) {
    val dark = appColors.isDark
    val first = school.schoolYears.first
    val last = maxOf(school.schoolYears.last, currentYear)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CircleIconButton(
            AppIcons.Back, stringResource(R.string.dates_school_previous), { if (year > first) DatesStore.change { it.copy(schoolYear = year - 1) } },
            size = 40.dp, iconSize = 18.dp, container = firstPalette.tint(dark), content = firstPalette.ink(dark).copy(alpha = if (year > first) 1f else 0.3f),
        )
        CircleIconButton(
            AppIcons.Forward, stringResource(R.string.dates_school_next), { if (year < last) DatesStore.change { it.copy(schoolYear = year + 1) } },
            size = 40.dp, iconSize = 18.dp, container = firstPalette.tint(dark), content = firstPalette.ink(dark).copy(alpha = if (year < last) 1f else 0.3f),
        )
    }
}

@Composable
private fun SchoolStateChip(state: Region?, placeholder: String, color: Color, spoken: String, modifier: Modifier, onClick: () -> Unit) {
    Row(modifier.height(48.dp).clip(CircleShape).background(appColors.surface).pressable(label = "$spoken: ${state?.title(androidx.compose.ui.platform.LocalConfiguration.current.locales[0]) ?: placeholder}", onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(color))
        FitText(state?.short ?: placeholder, style = AppType.label, color = appColors.text, modifier = Modifier.weight(1f))
        Icon(AppIcons.ChevronDown, null, Modifier.size(16.dp), tint = appColors.muted)
    }
}

@Composable
private fun SchoolLegend(label: String, color: Color, dot: Boolean = false, outline: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.size(if (dot) 4.dp else 10.dp).clip(RoundedCornerShape(if (dot) 2.dp else 3.dp)).then(if (outline) Modifier.border(1.5.dp, color, RoundedCornerShape(3.dp)) else Modifier.background(color)))
        Text(label, style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted)
    }
}

@Composable
private fun SchoolMonthRow(ym: YearMonth, from: LocalDate, to: LocalDate, year: Int, first: Region?, second: Region?, school: SchoolHolidays, today: LocalDate, colorA: Color, colorB: Color) {
    val locale = androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    val res = LocalResources.current
    val name = ym.month.getDisplayName(java.time.format.TextStyle.SHORT, locale)
    val public = remember(ym, first, second) { listOfNotNull(first, second).flatMap { Holidays.of(ym.year, it).keys }.toSet() }
    val a = remember(ym, year, first) { first?.let { school.periods(it, year).filter { p -> p.overlaps(ym.atDay(1), ym.atEndOfMonth()) } }.orEmpty() }
    val b = remember(ym, year, second) { second?.let { school.periods(it, year).filter { p -> p.overlaps(ym.atDay(1), ym.atEndOfMonth()) } }.orEmpty() }
    // Include the days before the span starts when they are visible in its first month row.
    val previousFrom = if (ym == YearMonth.from(from)) ym.atDay(1) else maxOf(from, ym.atDay(1))
    val previousTo = minOf(to, ym.atEndOfMonth())
    val previousA = remember(ym, year, first, previousFrom, previousTo) {
        first?.let { school.previousSummer(it, year).filter { p -> p.overlaps(previousFrom, previousTo) } }.orEmpty()
    }
    val previousB = remember(ym, year, second, previousFrom, previousTo) {
        second?.let { school.previousSummer(it, year).filter { p -> p.overlaps(previousFrom, previousTo) } }.orEmpty()
    }
    val previousColorA = colorA.copy(alpha = 0.38f)
    val previousColorB = colorB.copy(alpha = 0.38f)
    val summary = buildString {
        append(name).append(' ').append(ym.year)
        for ((land, periods, previous) in listOf(Triple(first, a, previousA), Triple(second, b, previousB))) {
            if (land != null && periods.isNotEmpty()) {
                append("; ").append(land.short).append(": ")
                append(periods.joinToString(", ") {
                    "${it.sourceName ?: res.getString(schoolTitle(it))} ${maxOf(it.first, ym.atDay(1)).dayOfMonth}–${minOf(it.last, ym.atEndOfMonth()).dayOfMonth}"
                })
            }
            if (land != null && previous.isNotEmpty()) {
                append("; ").append(land.short).append(": ")
                append(previous.joinToString(", ") {
                    "${res.getString(R.string.dates_school_previous_summer)} ${maxOf(it.first, previousFrom).dayOfMonth}–${minOf(it.last, previousTo).dayOfMonth}"
                })
            }
        }
    }
    Row(Modifier.fillMaxWidth().height(28.dp).clearAndSetSemantics { contentDescription = summary }, verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = AppType.small.copy(fontSize = 11.sp), color = appColors.muted, modifier = Modifier.width(36.dp))
        // Days touch, so a holiday reads as one bar and a weekend as one shaded block.
        Row(Modifier.weight(1f)) {
            for (day in 1..31) {
                val shownDay = if (day <= ym.lengthOfMonth()) ym.atDay(day) else null
                val d = shownDay?.takeIf { it in from..to }
                val previousDay = shownDay?.takeIf { it in previousFrom..previousTo }
                val weekend = d?.dayOfWeek == DayOfWeek.SATURDAY || d?.dayOfWeek == DayOfWeek.SUNDAY
                val bg = if (weekend) appColors.surface2 else Color.Transparent
                val firstBar = when {
                    d != null && a.any { it.contains(d) } -> colorA
                    previousDay != null && previousA.any { it.contains(previousDay) } -> previousColorA
                    else -> Color.Transparent
                }
                val secondBar = when {
                    d != null && b.any { it.contains(d) } -> colorB
                    previousDay != null && previousB.any { it.contains(previousDay) } -> previousColorB
                    else -> Color.Transparent
                }
                Column(Modifier.weight(1f).height(24.dp).background(bg).then(if (d == today) Modifier.border(1.5.dp, appColors.text, RoundedCornerShape(2.dp)) else Modifier).padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.fillMaxWidth().height(if (second == null) 12.dp else 6.dp).background(firstBar))
                    if (second != null) Spacer(Modifier.fillMaxWidth().height(6.dp).background(secondBar))
                    Box(Modifier.size(4.dp).clip(CircleShape).background(if (d in public) appColors.text else Color.Transparent))
                }
            }
        }
    }
}

@Composable
private fun SchoolPeriodRow(period: SchoolPeriod, color: Color, date: (LocalDate) -> String, named: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(period.region.short, style = AppType.label, color = appColors.text, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp))
        Column(Modifier.weight(1f)) {
            Text(date(period.first) + if (period.first == period.last) "" else " – ${date(period.last)}", style = AppType.label.copy(fontSize = 14.sp), color = appColors.text)
            if (named) Text(schoolPeriodTitle(period), style = AppType.small, color = appColors.muted)
            if (period.free) Text(stringResource(R.string.dates_school_free), style = AppType.small, color = appColors.muted)
        }
        val n = period.days.toInt()
        Text(pluralStringResource(R.plurals.dates_school_days, n, n), style = AppType.small, color = appColors.muted)
    }
}

@Composable
private fun SchoolPublicHolidayRow(state: Region, day: LocalDate, holiday: HolidayEntry, status: SchoolDayStatus, color: Color, date: (LocalDate) -> String, ownName: String? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(color))
        Text(state.short, style = AppType.label, color = appColors.text, maxLines = 1, softWrap = false, modifier = Modifier.width(48.dp))
        Column(Modifier.weight(1f)) {
            Text(date(day), style = AppType.label.copy(fontSize = 14.sp), color = appColors.text)
            // The state's own name for the day, where it differs from the card's heading.
            if (ownName != null) Text(ownName, style = AppType.small, color = appColors.muted)
            val label = schoolHolidayStatusLabel(state, holiday, status, day)
            val description = when (label) {
                R.string.dates_school_public_local -> stringResource(R.string.dates_school_public_local, stringResource(holiday.noteIn(state)!!))
                R.string.dates_school_in_holidays -> stringResource(R.string.dates_school_in_holidays, schoolPeriodTitle(status.vacation!!))
                null -> null
                else -> stringResource(label)
            }
            // A local holiday doesn't count, so the day's statewide status follows it.
            val local = !status.publicHoliday && holiday.noteIn(state) != null
            val vacation = status.vacation
            val then = when {
                !local -> null
                vacation != null -> stringResource(R.string.dates_school_in_holidays, schoolPeriodTitle(vacation))
                day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY -> null
                else -> stringResource(R.string.dates_school_school_day)
            }
            if (description != null) Text(description, style = AppType.small, color = appColors.muted)
            if (then != null) Text(then, style = AppType.small, color = appColors.muted)
        }
    }
}

@StringRes
internal fun schoolHolidayStatusLabel(state: Bundesland, holiday: Holiday, status: SchoolDayStatus, day: LocalDate): Int? = when {
    status.publicHoliday -> if (holiday.noteIn(state) != null) R.string.dates_school_public_local else R.string.dates_school_public
    status.vacation?.kind == SchoolKind.repentance -> R.string.dates_school_free
    holiday.listedIn(state) -> R.string.dates_school_public_local
    status.vacation != null -> R.string.dates_school_in_holidays
    day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY -> null
    else -> R.string.dates_school_school_day
}

@StringRes
internal fun schoolHolidayStatusLabel(state: Region, holiday: HolidayEntry, status: SchoolDayStatus, day: LocalDate): Int? = when {
    status.publicHoliday -> if (holiday.noteIn(state) != null) R.string.dates_school_public_local else R.string.dates_school_public
    status.vacation?.kind == SchoolKind.repentance -> R.string.dates_school_free
    holiday.noteIn(state) != null -> R.string.dates_school_public_local
    status.vacation != null -> R.string.dates_school_in_holidays
    day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY -> null
    else -> R.string.dates_school_school_day
}
