package de.akzepabel.armyknife.tools.worldclock

import android.content.res.Resources
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.sun.SpotPicker
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.HeaderTitle
import de.akzepabel.armyknife.ui.components.Overline
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.ShareGlyph
import de.akzepabel.armyknife.ui.components.ToolScaffold
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.components.holdToCopy
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.map.MapColors
import de.akzepabel.armyknife.ui.map.MapDot
import de.akzepabel.armyknife.ui.map.MapState
import de.akzepabel.armyknife.ui.map.WorldMap
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.TimeZone
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val CardHeight = 96.dp
private val CardGap = 12.dp

/**
 * Your own time large, the chosen cities below. The slider moves every clock up to 12 hours
 * either way, to plan a call. Cities are added from a built-in list, so nothing goes online.
 */
@Composable
fun WorldClockScreen(onBack: () -> Unit) {
    val cities by WorldClockStore.cities.collectAsStateWithLifecycle()
    val now by rememberMinuteNow()
    var halfHours by rememberSaveable { mutableIntStateOf(0) }
    // A planned moment (a picked date, or a time set in a city); the slider moves from it. Null: now.
    var anchor by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    var settingTime by remember { mutableStateOf<City?>(null) }
    var pickingDate by remember { mutableStateOf(false) }
    var onMap by rememberSaveable { mutableStateOf(false) }
    var fullMap by rememberSaveable { mutableStateOf(false) }
    // a city tapped on the map: its card is marked and scrolled into view
    var focus by remember { mutableStateOf<City?>(null) }
    val here = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(now).atZone(here).toLocalDate()
    val at = Instant.ofEpochMilli(anchor ?: now).plusSeconds(halfHours * 1800L)
    val palette = ToolPalettes.WorldClock
    if (onMap) {
        BackHandler { onMap = false }
        WorldClockMapPicker(here, onDone = { onMap = false })
        return
    }
    if (fullMap) {
        BackHandler { fullMap = false }
        // back at the list, the card of the city tapped here is in view
        CityMapScreen(cities, at, here, focus, onFocus = { focus = it }, onList = { fullMap = false })
        return
    }

    ToolScaffold(
        stringResource(R.string.tool_worldclock),
        onBack,
        header = { HeaderTitle(stringResource(R.string.tool_worldclock)) },
        actions = {
            CircleIconButton(AppIcons.Plus, stringResource(R.string.worldclock_add), { adding = true }, container = palette.accent, content = palette.onAccent)
        },
    ) {
        val res = LocalResources.current
        val clock = rememberClockFormat()
        val locale = LocalConfiguration.current.locales[0]
        HereCard(
            at, here, today, halfHours, planned = anchor != null,
            share = { worldClockShareText(cities, at, here, res, locale, clock) },
            onShift = { halfHours = it },
            onNow = { halfHours = 0; anchor = null },
            onPickDate = { pickingDate = true },
            modifier = Modifier.padding(top = 16.dp),
        )
        // the map scrolls with the cities, so it doesn't take their room
        val map: @Composable () -> Unit = { CityMap(cities, at, here, focus, onFocus = { focus = it }, onExpand = { fullMap = true }) }
        if (cities.isEmpty()) {
            Box(Modifier.padding(top = 12.dp)) { map() }
            Empty(onAdd = { adding = true }, modifier = Modifier.weight(1f))
        } else {
            CityList(cities, at, here, today, focus, header = map, onSetTime = { settingTime = it }, modifier = Modifier.weight(1f).padding(top = 12.dp))
        }
    }

    if (adding) AddCitySheet(cities, now, onDismiss = { adding = false }, onMap = { adding = false; onMap = true })
    settingTime?.let { city ->
        CityTimeDialog(city, at, onDismiss = { settingTime = null }) { time ->
            anchor = planFor(at, ZoneId.of(city.zone), time).toEpochMilli()
            halfHours = 0
            settingTime = null
        }
    }
    if (pickingDate) {
        PlanDateDialog(at.atZone(here).toLocalDate(), onDismiss = { pickingDate = false }) { date ->
            val base = Instant.ofEpochMilli(anchor ?: now).atZone(here)
            anchor = if (date == today && anchor == null) null else base.with(date).toInstant().toEpochMilli()
            pickingDate = false
        }
    }
}

/** The time in a city, picked on the system clock face; the plan moves so that the city shows it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityTimeDialog(city: City, at: Instant, onDismiss: () -> Unit, onSet: (LocalTime) -> Unit) {
    val context = LocalContext.current
    val there = at.atZone(ZoneId.of(city.zone))
    val state = rememberTimePickerState(there.hour, there.minute, android.text.format.DateFormat.is24HourFormat(context))
    val palette = ToolPalettes.WorldClock
    val dark = appColors.isDark
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = appColors.surface,
        title = { Text(stringResource(R.string.worldclock_time_in, city.name(LocalConfiguration.current.locales[0])), style = AppType.title, color = appColors.text) },
        text = {
            TimePicker(
                state,
                colors = TimePickerDefaults.colors(
                    clockDialColor = palette.tint(dark),
                    selectorColor = palette.accent,
                    timeSelectorSelectedContainerColor = palette.tint(dark),
                    timeSelectorSelectedContentColor = palette.ink(dark),
                    periodSelectorSelectedContainerColor = palette.tint(dark),
                ),
            )
        },
        confirmButton = { TextButton({ onSet(LocalTime.of(state.hour, state.minute)) }) { Text(stringResource(R.string.worldclock_plan_this), style = AppType.button, color = palette.ink(dark)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.timer_cancel), style = AppType.button, color = appColors.muted) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlanDateDialog(current: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    val palette = ToolPalettes.WorldClock
    val dark = appColors.isDark
    val pickerState = rememberDatePickerState(initialSelectedDateMillis = current.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton({ pickerState.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: onDismiss() }) {
                Text(stringResource(R.string.action_done), style = AppType.button, color = palette.ink(dark))
            }
        },
        colors = DatePickerDefaults.colors(containerColor = appColors.surface),
    ) {
        DatePicker(
            pickerState,
            colors = DatePickerDefaults.colors(
                containerColor = appColors.surface,
                selectedDayContainerColor = palette.accent,
                todayDateBorderColor = palette.accent,
                todayContentColor = palette.ink(dark),
            ),
        )
    }
}

/**
 * The coming period of the other time ("Standard time: 25/10/2026–28/03/2027" while on summer
 * time, and the other way round), or that the clocks never change there.
 */
@Composable
private fun clockChangesText(zone: ZoneId, at: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "ddMMyyyy"), locale) }
    val changes = remember(zone, at.epochSecond / 3600) { clockChanges(zone, at) }
    val first = changes.firstOrNull() ?: return stringResource(R.string.worldclock_no_changes)
    // word joiners keep each date on one line; the line may break at the spaces around the dash
    val from = first.at.atZone(zone).format(format).unbroken()
    val until = changes.getOrNull(1)?.at?.atZone(zone)?.format(format)?.unbroken()
    val period = if (first.forward) R.string.worldclock_summer_time else R.string.worldclock_standard_time
    return stringResource(period, if (until != null) "$from – $until" else stringResource(R.string.worldclock_from_date, from))
}

private fun String.unbroken() = toList().joinToString("\u2060")

/** The current time, updated on each new minute. */
@Composable
fun rememberMinuteNow() = produceState(System.currentTimeMillis()) {
    while (true) {
        value = System.currentTimeMillis()
        delay(60_000 - value % 60_000 + 50)
    }
}

/** Formats wall-clock times in the phone's 12/24-hour style, for any zone. */
@Composable
fun rememberClockFormat(): (Instant, ZoneId) -> String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    // The 12/24-hour switch is no configuration change, so read it on every composition.
    val is24 = android.text.format.DateFormat.is24HourFormat(context)
    val format = remember(locale, is24) { android.text.format.DateFormat.getTimeFormat(context) }
    return { at, zone -> format.apply { timeZone = TimeZone.getTimeZone(zone) }.format(Date.from(at)) }
}

@Composable
private fun HereCard(
    at: Instant, here: ZoneId, today: LocalDate, halfHours: Int, planned: Boolean,
    onShift: (Int) -> Unit, onNow: () -> Unit, onPickDate: () -> Unit, modifier: Modifier = Modifier,
    share: () -> String = { "" },
) {
    val palette = ToolPalettes.WorldClock
    val dark = appColors.isDark
    val ink = palette.ink(dark)
    val locale = LocalConfiguration.current.locales[0]
    val clock = rememberClockFormat()
    val dateFormat = remember(locale) {
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
    }
    val shiftText = when {
        halfHours == 0 && planned -> stringResource(R.string.worldclock_planned)
        halfHours == 0 -> stringResource(R.string.worldclock_now)
        halfHours > 0 -> stringResource(R.string.worldclock_in, hoursText(halfHours * 30))
        else -> stringResource(R.string.worldclock_ago, hoursText(halfHours * 30))
    }
    val backToNow = stringResource(R.string.worldclock_back_to_now)
    // as compact as a city card: here and the time on one row, the plan (day, slider, now) on the next
    val hereLine = stringResource(R.string.worldclock_here, hereName(here, locale)) + ": " + ZonedDateTime.ofInstant(at, here).format(dateFormat) + ", " + clock(at, here)
    Column(
        modifier
            .fillMaxWidth()
            // holding the card copies here's time; the glyph by the day shares every city
            .holdToCopy { hereLine }
            .clip(RoundedCornerShape(28.dp))
            .background(palette.tint(dark))
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(end = 8.dp)) {
                Text(stringResource(R.string.worldclock_here, hereName(here, locale)).uppercase(locale), style = AppType.overline, color = ink)
                Text(ZonedDateTime.ofInstant(at, here).format(dateFormat), style = AppType.label.copy(fontSize = 15.sp), color = ink)
                Text(clockChangesText(here, at), style = AppType.small.copy(fontSize = 12.sp), color = ink.copy(alpha = 0.8f))
                // the day to plan on, for a call next week (when daylight saving may differ)
                val day = at.atZone(here).toLocalDate()
                val dayText = if (day == today) stringResource(R.string.worldclock_today) else ZonedDateTime.ofInstant(at, here).format(dateFormat)
                val pickLabel = stringResource(R.string.worldclock_pick_day, dayText)
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier.clip(CircleShape).background(appColors.surface).pressable(label = pickLabel, onClick = onPickDate).padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(AppIcons.Dates, null, Modifier.size(14.dp), tint = ink)
                        Text(dayText, style = AppType.small, color = ink, modifier = Modifier.padding(start = 8.dp))
                    }
                    ShareGlyph(tint = ink, size = 40.dp, modifier = Modifier.padding(start = 4.dp), text = share)
                }
            }
            // the time, and under it the zone, with the sun for summer time, as on the city cards
            Column(horizontalAlignment = Alignment.End) {
                Text(clock(at, here), style = AppType.numeric.copy(fontSize = 40.sp, lineHeight = 44.sp), color = ink, maxLines = 1, softWrap = false)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (here.rules.isDaylightSavings(at)) {
                        Icon(AppIcons.Sun, stringResource(R.string.worldclock_on_summer_time), Modifier.padding(end = 4.dp).size(14.dp), tint = ink)
                    }
                    Text(zoneShort(here, at, locale), style = AppType.small, color = ink, maxLines = 1)
                }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Slider(
                value = halfHours / 2f,
                onValueChange = { v ->
                    val next = (v * 2).roundToInt()
                    if (next != halfHours) {
                        if (next == 0 || next % 2 == 0) Vibration.tick()
                        onShift(next)
                    }
                },
                valueRange = -12f..12f,
                steps = 47,
                colors = SliderDefaults.colors(
                    thumbColor = palette.accent,
                    activeTrackColor = palette.accent,
                    inactiveTrackColor = ink.copy(alpha = 0.18f),
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent,
                ),
                modifier = Modifier.weight(1f).semantics { stateDescription = shiftText },
            )
            // a fixed slot, so the slider keeps its length while "now" turns into "in 2½ h" under the finger
            val idle = halfHours == 0 && !planned
            Box(Modifier.width(104.dp), contentAlignment = Alignment.CenterEnd) {
                FitText(
                    shiftText,
                    style = AppType.small,
                    color = ink,
                    minSize = 10.sp,
                    modifier = if (idle) Modifier.padding(horizontal = 4.dp, vertical = 8.dp)
                    else Modifier.clip(CircleShape).background(ink.copy(alpha = 0.1f)).pressable(label = backToNow, onClick = onNow).padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun Empty(onAdd: () -> Unit, modifier: Modifier = Modifier) {
    val palette = ToolPalettes.WorldClock
    Column(
        modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        Text(stringResource(R.string.worldclock_empty), style = AppType.title, color = appColors.text)
        PillButton(
            stringResource(R.string.worldclock_add),
            onClick = onAdd,
            container = palette.accent,
            content = palette.onAccent,
            height = 56.dp,
            icon = AppIcons.Plus,
            modifier = Modifier.padding(top = 20.dp),
        )
    }
}

/** Swipe a card left to remove it; long-press and drag to move it. */
@Composable
private fun CityList(cities: List<City>, at: Instant, here: ZoneId, today: LocalDate, focus: City?, header: @Composable () -> Unit, onSetTime: (City) -> Unit, modifier: Modifier = Modifier) {
    var dragging by remember { mutableStateOf<City?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    // Cards grow with larger text; a move steps by the measured height.
    var cardPx by remember { mutableIntStateOf(0) }
    val stepPx = with(LocalDensity.current) { (if (cardPx > 0) cardPx.toDp() else CardHeight) + CardGap }.let { with(LocalDensity.current) { it.toPx() } }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(CardGap)) {
        header()
        cities.forEach { city ->
            // Keyed, so a card being dragged keeps its gesture when it changes place.
            key(city) {
                val isDragging = city == dragging
                val bring = remember { BringIntoViewRequester() }
                LaunchedEffect(focus) { if (focus == city) bring.bringIntoView() }
                val lift by animateFloatAsState(if (isDragging) 1f else 0f, label = "lift")
                val elevation by animateDpAsState(if (isDragging) 12.dp else 0.dp, label = "elev")
                CityCard(
                    city, at, here, today, onSetTime = { onSetTime(city) },
                    modifier = Modifier
                        .bringIntoViewRequester(bring)
                        .then(if (city == focus) Modifier.border(2.dp, ToolPalettes.WorldClock.accent, RoundedCornerShape(28.dp)) else Modifier)
                        .onSizeChanged { if (!isDragging) cardPx = it.height }
                        .zIndex(if (isDragging) 1f else 0f)
                        .graphicsLayer {
                            translationY = if (isDragging) dragOffset else 0f
                            scaleX = 1f + 0.03f * lift
                            scaleY = scaleX
                        }
                        .shadow(elevation, RoundedCornerShape(28.dp)),
                    dragHandle = Modifier.pointerInput(city) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                dragging = city
                                dragOffset = 0f
                                Vibration.click()
                            },
                            onDragEnd = { dragging = null; dragOffset = 0f },
                            onDragCancel = { dragging = null; dragOffset = 0f },
                        ) { change, drag ->
                            change.consume()
                            dragOffset += drag.y
                            val shift = (dragOffset / stepPx).roundToInt()
                            if (shift != 0) {
                                val before = WorldClockStore.cities.value.indexOf(city)
                                WorldClockStore.move(city, shift)
                                val moved = WorldClockStore.cities.value.indexOf(city) - before
                                if (moved != 0) Vibration.tick()
                                dragOffset -= moved * stepPx
                            }
                        }
                    },
                )
            }
        }
        Text(
            stringResource(R.string.worldclock_hint),
            style = AppType.small,
            color = appColors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CityCard(city: City, at: Instant, here: ZoneId, today: LocalDate, onSetTime: () -> Unit, modifier: Modifier, dragHandle: Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val palette = ToolPalettes.WorldClock
    val dark = appColors.isDark
    val zone = remember(city) { ZoneId.of(city.zone) }
    val rel = relative(at, zone, here, today)
    val clock = rememberClockFormat()
    val name = city.name(locale)
    val shape = RoundedCornerShape(28.dp)
    val dismiss = rememberSwipeToDismissBoxState()
    val removeLabel = stringResource(R.string.worldclock_remove, name)
    val moveUp = stringResource(R.string.arrange_move_up)
    val moveDown = stringResource(R.string.arrange_move_down)

    // BST, JST, MESZ: an abbreviation for every zone, not its offset
    val abbreviation = zoneShort(zone, at, locale)
    val working = isWorkingHours(at, zone)
    // Planned far enough ahead or back, a city can be two days from today. More cannot happen
    // (±12 h on the slider, at most ±26 h between zones), but its weekday would say it.
    val day = when (rel.dayDiff) {
        0 -> stringResource(R.string.worldclock_today)
        1 -> stringResource(R.string.worldclock_tomorrow)
        -1 -> stringResource(R.string.worldclock_yesterday)
        2 -> stringResource(R.string.worldclock_day_after_tomorrow)
        -2 -> stringResource(R.string.worldclock_day_before_yesterday)
        else -> at.atZone(zone).format(DateTimeFormatter.ofPattern("EEEE", locale))
    }
    val offset = when {
        rel.offsetMinutes == 0 -> stringResource(R.string.worldclock_same)
        rel.offsetMinutes > 0 -> stringResource(R.string.worldclock_ahead, hoursText(rel.offsetMinutes))
        else -> stringResource(R.string.worldclock_behind, hoursText(rel.offsetMinutes))
    }

    SwipeToDismissBox(
        dismiss,
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(removeLabel) { WorldClockStore.remove(city); true },
                CustomAccessibilityAction(moveUp) { WorldClockStore.move(city, -1); true },
                CustomAccessibilityAction(moveDown) { WorldClockStore.move(city, 1); true },
            )
        },
        enableDismissFromStartToEnd = false,
        onDismiss = { WorldClockStore.remove(city) },
        backgroundContent = {
            Row(
                Modifier.fillMaxSize().clip(shape).background(appColors.surface2).padding(horizontal = 28.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(AppIcons.Close, removeLabel, Modifier.size(24.dp), tint = appColors.muted)
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = CardHeight)
                .clip(shape)
                .background(appColors.surface)
                .then(dragHandle)
                .padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val (badgeBg, badgeFg) = if (rel.daytime) palette.tint(dark) to palette.ink(dark)
            else (if (dark) Color(0xFF0B0C0E) else Color(0xFF26282C)) to palette.ink(true)
            // Working hours (always in the day) put the sun over a desk.
            val (badgeIcon, badgeLabel) = when {
                working -> AppIcons.SunDesk to R.string.worldclock_day_working
                rel.daytime -> AppIcons.Sun to R.string.worldclock_day
                else -> AppIcons.Moon to R.string.worldclock_night
            }
            Box(Modifier.align(Alignment.Top).padding(top = 4.dp).size(40.dp).clip(RoundedCornerShape(12.dp)).background(badgeBg), contentAlignment = Alignment.Center) {
                Icon(badgeIcon, stringResource(badgeLabel), Modifier.size(22.dp), tint = badgeFg)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                // Name and time share the top line, so the details below get the card's full width.
                // the name on the time's baseline
                Row {
                    Text(name, style = AppType.tileTitle, color = appColors.text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp).alignByBaseline())
                    // Tap the time to set one there; the plan follows. Its zone sits right under it.
                    val setLabel = stringResource(R.string.worldclock_set_time_in, name)
                    Column(Modifier.alignBy(FirstBaseline), horizontalAlignment = Alignment.End) {
                        Text(
                            clock(at, zone),
                            style = AppType.numeric.copy(fontSize = 34.sp),
                            color = appColors.text,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (working) palette.tint(dark) else Color.Transparent)
                                .pressable(label = setLabel, onClick = onSetTime)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        // A small sun marks a zone on summer time right now.
                        Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (zone.rules.isDaylightSavings(at)) {
                                Icon(AppIcons.Sun, stringResource(R.string.worldclock_on_summer_time), Modifier.padding(end = 4.dp).size(14.dp), tint = appColors.muted)
                            }
                            Text(abbreviation, style = AppType.small, color = appColors.muted, maxLines = 1)
                        }
                    }
                }
                Text(listOf(day, offset).joinToString(" · "), style = AppType.small, color = appColors.muted)
                Text(clockChangesText(zone, at), style = AppType.small.copy(fontSize = 12.sp), color = appColors.muted)
            }
        }
    }
}

/** Time zones, then places; search narrows both. Tapping one adds it and closes the sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddCitySheet(chosen: List<City>, now: Long, onDismiss: () -> Unit, onMap: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    var query by rememberSaveable { mutableStateOf("") }
    val collator = remember(locale) { Collator.getInstance(locale) }
    // Time zones west to east, then places by name. The index of zone names takes a moment, so
    // names alone are searched until it is ready.
    val places = remember(locale) { Places.timeZones + Places.places.sortedWith(compareBy(collator) { it.name(locale) }) }
    val index by produceState<PlaceIndex?>(null, places) { value = withContext(Dispatchers.Default) { PlaceIndex(places, locale) } }
    val at = Instant.ofEpochMilli(now)
    val results = remember(query, index, places) {
        index?.search(query, at) ?: fold(query.trim()).let { q -> places.filter { q.isEmpty() || fold(it.name(locale)).startsWith(q) } }
    }
    val focus = remember { FocusRequester() }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = appColors.surface) {
        Text(
            stringResource(R.string.worldclock_add),
            style = AppType.screenTitle,
            color = appColors.text,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        TextField(
            value = query,
            onValueChange = { query = it.take(40) },
            placeholder = { Text(stringResource(R.string.worldclock_search), style = AppType.body) },
            leadingIcon = { Icon(AppIcons.Magnifier, null, Modifier.size(20.dp), tint = appColors.muted) },
            singleLine = true,
            textStyle = AppType.body.copy(color = appColors.text),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Search),
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = appColors.background,
                unfocusedContainerColor = appColors.background,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                cursorColor = ToolPalettes.WorldClock.accent,
                focusedPlaceholderColor = appColors.muted,
                unfocusedPlaceholderColor = appColors.muted,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp).focusRequester(focus),
        )
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

        if (results.isEmpty()) {
            Text(
                stringResource(R.string.worldclock_no_match),
                style = AppType.label,
                color = appColors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
            Spacer(Modifier.height(240.dp))
        }
        val (zones, cityResults) = results.partition { it.isZone }
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            if (query.isBlank()) item(key = "map") {
                Row(
                    Modifier.fillMaxWidth().pressable(label = stringResource(R.string.worldclock_choose_on_map), onClick = onMap).padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(AppIcons.WorldClock, null, Modifier.size(20.dp), tint = ToolPalettes.WorldClock.ink(appColors.isDark))
                    Text(stringResource(R.string.worldclock_choose_on_map), style = AppType.body.copy(fontWeight = AppType.label.fontWeight), color = appColors.text)
                }
            }
            if (zones.isNotEmpty() && cityResults.isNotEmpty()) {
                item(key = "h-zones") { Overline(stringResource(R.string.worldclock_time_zones), Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 8.dp)) }
            }
            items(zones, key = { it.id }) { PlaceRow(it, it in chosen, at, onDismiss) }
            if (zones.isNotEmpty() && cityResults.isNotEmpty()) {
                item(key = "h-places") { Overline(stringResource(R.string.worldclock_places), Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp)) }
            }
            items(cityResults, key = { it.id }) { PlaceRow(it, it in chosen, at, onDismiss) }
        }
    }
}

@Composable
private fun PlaceRow(city: City, added: Boolean, at: Instant, onDismiss: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val palette = ToolPalettes.WorldClock
    val dark = appColors.isDark
    val clock = rememberClockFormat()
    val name = city.name(locale)
    Row(
        Modifier
            .fillMaxWidth()
            .pressable(enabled = !added, label = name) {
                WorldClockStore.add(city)
                onDismiss()
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(name, style = AppType.body.copy(fontWeight = AppType.label.fontWeight), color = appColors.text)
            Text(
                if (city.isZone) timeZoneSubtitle(city, at, locale) else city.country(locale),
                style = AppType.small.copy(fontWeight = AppType.body.fontWeight),
                color = appColors.muted,
            )
        }
        Text(
            if (added) stringResource(R.string.worldclock_added) else clock(at, ZoneId.of(city.zone)),
            style = AppType.label,
            color = if (added) palette.ink(dark) else appColors.muted,
        )
    }
}

/** Map colours in the world clock's olive. */
@Composable
private fun worldClockMapColors(): MapColors = if (appColors.isDark) {
    MapColors(Color(0xFF16202A), Color(0xFF2E3524), Color(0xFF2E3524), Color(0xFF55603E), Color(0xFFE0A030), ToolPalettes.WorldClock.ink(true))
} else {
    MapColors(Color(0xFFD3E3EA), Color(0xFFEEF0DC), Color(0xFFEEF0DC), Color(0xFFA9B489), Color(0xFFE0A030), ToolPalettes.WorldClock.accent)
}

/**
 * The world at [at]: night shaded through the twilights, the sun where it stands overhead, and
 * here and the cities as dots with their times; a tap on a city marks its card. Time zones
 * without a place have no dot.
 */
@Composable
private fun CityMap(
    cities: List<City>,
    at: Instant,
    here: ZoneId,
    focus: City?,
    onFocus: (City) -> Unit,
    modifier: Modifier = Modifier,
    /** Null on the full-screen map, which can be pinched and dragged; else the button that opens it. */
    onExpand: (() -> Unit)? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val clock = rememberClockFormat()
    val night = remember(at.epochSecond / 60, dark) { nightImage(at, if (dark) 0x00000C else 0x141830, if (dark) 0.6f else 0.5f) }
    val hereCity = remember(here) { Cities.firstOrNull { it.zone == here.id && Places.position(it) != null } }
    val dots = buildList {
        hereCity?.let { c -> Places.position(c)?.let { (la, lo) -> add(MapDot("here", la, lo, c.name(locale) + " " + clock(at, here), strong = true)) } }
        cities.forEach { c ->
            Places.position(c)?.let { (la, lo) -> add(MapDot(c.id, la, lo, c.name(locale) + " " + clock(at, ZoneId.of(c.zone)), strong = c == focus)) }
        }
    }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(modifier.fillMaxWidth().then(if (onExpand != null) Modifier.aspectRatio(2.1f) else Modifier).clip(RoundedCornerShape(28.dp)).onSizeChanged { size = it }) {
        if (size != IntSize.Zero) {
            // small: the whole world across, from about 80° N to 60° S; full screen: that height, around here
            // full screen: as close as keeps every city in view
            val state = remember(size) {
                val w = size.width.toFloat()
                if (onExpand != null || dots.isEmpty()) return@remember MapState(10.0, 10.0, w / 360f)
                val lon0 = dots.minOf { it.lon }
                val lon1 = dots.maxOf { it.lon }
                val lat0 = dots.minOf { it.lat }
                val lat1 = dots.maxOf { it.lat }
                val scale = minOf(w / ((lon1 - lon0) * 1.2 + 40).toFloat(), size.height / ((lat1 - lat0) * 1.2 + 40).toFloat()).coerceIn(w / 360f, size.height / 150f)
                MapState((lon0 + lon1) / 2, ((lat0 + lat1) / 2).coerceIn(-40.0, 50.0), scale)
            }
            WorldMap(
                state, worldClockMapColors(), Modifier.fillMaxSize(),
                dots = dots,
                zoomable = onExpand == null,
                onDot = { key -> cities.firstOrNull { it.id == key }?.let(onFocus) },
                overlay = { s ->
                    drawNight(night, s)
                    drawSun(at, s, Color(0xFFFFD54A))
                },
            )
        }
        Text(
            stringResource(R.string.sun_map_credit),
            style = AppType.small.copy(fontSize = 10.sp),
            color = Color(0xBFFFFFFF),
            modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 12.dp, vertical = 8.dp),
        )
        if (onExpand != null) {
            Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(32.dp).clip(CircleShape).background(Color(0x8C111214))
                    .pressable(label = stringResource(R.string.worldclock_map_open), onClick = onExpand),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Expand, null, Modifier.size(16.dp), tint = Color.White)
            }
        } else {
            Text(
                stringResource(R.string.worldclock_map_hint),
                style = AppType.small,
                color = Color.White,
                modifier = Modifier.padding(12.dp).clip(RoundedCornerShape(12.dp)).background(Color(0x8C111214)).padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}

/** The cities' map over the whole screen, at the planned moment; pinch or double-tap to look closer. */
@Composable
private fun CityMapScreen(cities: List<City>, at: Instant, here: ZoneId, focus: City?, onFocus: (City) -> Unit, onList: () -> Unit) {
    val palette = ToolPalettes.WorldClock
    val title = stringResource(R.string.tool_worldclock)
    ToolScaffold(title, onList, header = { HeaderTitle(title) }) {
        CityMap(cities, at, here, focus, onFocus, Modifier.weight(1f).padding(top = 12.dp))
        PillButton(stringResource(R.string.worldclock_map_back), onClick = onList, container = palette.accent, content = palette.onAccent, modifier = Modifier.padding(top = 12.dp).fillMaxWidth())
    }
}

/** Any spot on Earth for the world clock: named after its nearest town, with the time there now. */
@Composable
private fun WorldClockMapPicker(here: ZoneId, onDone: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val dark = appColors.isDark
    val clock = rememberClockFormat()
    val start = remember(here) { Cities.firstOrNull { it.zone == here.id }?.let(Places::position) ?: (50.0 to 10.0) }
    val palette = ToolPalettes.WorldClock
    SpotPicker(
        stringResource(R.string.worldclock_choose_on_map), worldClockMapColors(), palette.tint(dark), palette.ink(dark), palette.accent,
        stringResource(R.string.worldclock_add_spot), start.first, start.second,
        onUse = { spot ->
            val near = spot.km <= 50
            WorldClockStore.add(
                Places.point(
                    spot.lat, spot.lon, spot.zone.id,
                    if (near) spot.town.en else de.akzepabel.armyknife.tools.sun.SunPlaces.shortCoordinates(spot.lat, spot.lon),
                    if (near) spot.town.de else "",
                    if (near) spot.town.country else "",
                ),
            )
            onDone()
        },
        onBack = onDone,
    ) { spot ->
        val now = Instant.now()
        Text(
            clock(now, spot.zone) + "   " + zoneShort(spot.zone, now, locale),
            style = AppType.numeric.copy(fontSize = 18.sp), color = appColors.text,
        )
    }
}

/** Here and every city at [at] (now, or the planned time): time, abbreviation, and the day where it differs. */
private fun worldClockShareText(cities: List<City>, at: Instant, here: ZoneId, res: Resources, locale: java.util.Locale, clock: (Instant, ZoneId) -> String): String {
    val day = java.time.format.DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "EEEdMMM"), locale)
    fun time(zone: ZoneId) = clock(at, zone) + (zoneAbbreviation(zone, at, locale)?.let { " $it" } ?: "")
    val hereDate = at.atZone(here).toLocalDate()
    val lines = mutableListOf(res.getString(R.string.worldclock_here, hereName(here, locale)) + ": " + day.format(at.atZone(here)) + ", " + time(here))
    cities.forEach { c ->
        val zone = ZoneId.of(c.zone)
        val d = at.atZone(zone).toLocalDate()
        lines += c.name(locale) + ": " + time(zone) + if (d != hereDate) " (" + day.format(at.atZone(zone)) + ")" else ""
    }
    return lines.joinToString("\n")
}
