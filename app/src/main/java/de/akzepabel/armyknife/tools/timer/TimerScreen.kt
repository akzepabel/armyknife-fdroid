package de.akzepabel.armyknife.tools.timer

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.FitText
import de.akzepabel.armyknife.ui.components.Segmented
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.components.CircleIconButton
import de.akzepabel.armyknife.ui.components.PillButton
import de.akzepabel.armyknife.ui.components.WheelPicker
import de.akzepabel.armyknife.ui.components.pressable
import de.akzepabel.armyknife.ui.components.Vibration
import de.akzepabel.armyknife.ui.theme.AppType
import de.akzepabel.armyknife.ui.theme.ToolPalettes
import de.akzepabel.armyknife.ui.theme.appColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Coral get() = ToolPalettes.Timer.accent

/** Current wall-clock time, ticking while anything is running. */
@Composable
fun rememberTimerNow(state: TimersState): Long {
    var now by remember { mutableLongStateOf(TimerRepository.now()) }
    val ticking = state.all.any { it.running }
    LaunchedEffect(ticking) {
        now = TimerRepository.now()
        while (ticking) {
            delay(200)
            now = TimerRepository.now()
        }
    }
    return now
}

/**
 * Starts the timer at once and, the first time only (Android 13+), asks for notification
 * permission for the countdown and Stop notifications. The timer never waits on the answer: it
 * rings either way.
 */
@Composable
fun rememberStartWithPermission(): (() -> Unit) -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val context = androidx.compose.ui.platform.LocalContext.current
    return { action ->
        action()
        val prefs = context.getSharedPreferences("timer_ui", android.content.Context.MODE_PRIVATE)
        val needs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        if (needs && !prefs.getBoolean("asked_notifications", false)) {
            prefs.edit().putBoolean("asked_notifications", true).apply()
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
fun TimerScreen(onBack: () -> Unit, onAdd: () -> Unit, onEgg: () -> Unit, onTalkFull: (Long) -> Unit = {}, requestedPage: Int? = null, onPageShown: () -> Unit = {}) {
    val state by TimerRepository.state.collectAsStateWithLifecycle()
    val now = rememberTimerNow(state)
    val pager = rememberPagerState { 2 }
    val scope = rememberCoroutineScope()
    var menu by remember { mutableStateOf(false) }
    var pomoSheet by rememberSaveable { mutableStateOf(false) }
    var talkSheet by rememberSaveable { mutableStateOf(false) }
    val startWithPermission = rememberStartWithPermission()
    // A Pomodoro phase whose alarm hasn't come (Doze, a killed app) moves on when the screen sees it.
    LaunchedEffect(now / 1000) {
        if (state.all.any { it.pomoDue(now - 3_000) }) TimerRepository.catchUp()
    }
    LaunchedEffect(requestedPage) {
        if (requestedPage != null) {
            pager.animateScrollToPage(requestedPage)
            onPageShown()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(appColors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(top = 8.dp, bottom = 16.dp),
    ) {
        val paneName = stringResource(if (pager.currentPage == 0) R.string.tool_timer else R.string.timer_more_timers)
        val dialLabel = stringResource(R.string.timer_tab_dial).let { tab ->
            when {
                state.main == null -> tab
                else -> stringResource(R.string.timer_tab_with, tab, formatCountdown(state.main!!.remaining(now)))
            }
        }
        val listLabel = stringResource(R.string.timer_tab_list).let { tab ->
            if (state.extras.isEmpty()) tab else stringResource(R.string.timer_tab_with, tab, state.extras.size.toString())
        }
        Row(
            Modifier.padding(horizontal = 16.dp).semantics { paneTitle = paneName },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CircleIconButton(AppIcons.Back, stringResource(R.string.back), onBack)
            // The two pages as tabs; swiping the pager works too.
            Segmented(
                options = listOf(0, 1),
                selected = pager.targetPage,
                onSelect = { scope.launch { pager.animateScrollToPage(it) } },
                label = { if (it == 0) dialLabel else listLabel },
                modifier = Modifier.weight(1f),
                height = 48.dp,
            )
            // + opens a small menu: another timer, the egg timer, or a Pomodoro.
            Box {
                CircleIconButton(AppIcons.Plus, stringResource(R.string.timer_add_another), { menu = true }, container = Coral, content = Color.White)
                AddMenu(menu, onDismiss = { menu = false }, onTimer = { menu = false; onAdd() }, onEgg = { menu = false; onEgg() }, onPomo = { menu = false; pomoSheet = true }, onTalk = { menu = false; talkSheet = true })
            }
        }
        if (talkSheet) TalkSheet(onDismiss = { talkSheet = false }, onStart = { total, talk ->
            talkSheet = false
            startWithPermission {
                TimerRepository.talkPlan = total to talk
                TimerRepository.addTalk(total, talk)
            }
            scope.launch { pager.animateScrollToPage(1) }
        })
        if (pomoSheet) PomoSheet(onDismiss = { pomoSheet = false }, onStart = { plan ->
            pomoSheet = false
            startWithPermission {
                TimerRepository.pomoPlan = plan
                TimerRepository.addPomo(plan)
            }
            scope.launch { pager.animateScrollToPage(1) }
        })
        HorizontalPager(pager, Modifier.weight(1f), beyondViewportPageCount = 1) { page ->
            Box(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
                if (page == 0) MainTimerPage(state, now) else MoreTimersPage(state, now, onAdd, onTalkFull)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MainTimerPage(state: TimersState, now: Long) {
    val main = state.main
    val ringing = main?.ringing(now) == true
    val startWithPermission = rememberStartWithPermission()
    val dark = appColors.isDark
    val palette = ToolPalettes.Timer

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val stopLabel = stringResource(R.string.timer_stop_alarm)
                Box(
                    Modifier
                        .widthIn(max = 300.dp)
                        .fillMaxWidth(0.82f)
                        .aspectRatio(1f)
                        // Ringing, the whole ring is the Stop button.
                        .then(if (ringing) Modifier.clip(CircleShape).pressable(label = stopLabel) { TimerRepository.remove(TimersState.MAIN_ID) } else Modifier),
                    contentAlignment = Alignment.Center,
                ) {
                    if (ringing) {
                        BigRing(1f, Coral, Coral, Color.White)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
                                Icon(AppIcons.Stop, null, Modifier.size(28.dp), tint = Coral)
                            }
                            FitText(stringResource(R.string.timer_times_up), style = AppType.numeric.copy(fontSize = 40.sp), color = Color.White, modifier = Modifier.padding(horizontal = 28.dp))
                            Text(stringResource(R.string.timer_of, formatCountdown(main.totalMs)), style = AppType.label, color = Color.White)
                        }
                    } else {
                        // Wind and let go to start; grab a running timer to change it, wind to zero to cancel.
                        TimerDial(
                            valueMs = main?.remaining(now) ?: state.mainSetMs,
                            state = when {
                                main == null -> DialState.Idle
                                main.running -> DialState.Running
                                else -> DialState.Paused
                            },
                            endsAt = main?.endsAt,
                            onWind = { if (main == null) TimerRepository.setMainDuration(it) },
                            onRelease = { ms ->
                                if (ms > 0) {
                                    Vibration.heavy()
                                    startWithPermission { TimerRepository.startMain(ms) }
                                } else if (main != null) {
                                    TimerRepository.remove(TimersState.MAIN_ID)
                                }
                            },
                        )
                    }
                }
                Box(Modifier.height(40.dp)) {
                    if (main != null && !ringing) {
                        Text(
                            stringResource(R.string.timer_plus_minute),
                            style = AppType.button.copy(fontSize = 14.sp),
                            color = palette.ink(dark),
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.tint(dark))
                                .pressable(label = stringResource(R.string.timer_add_minute)) { TimerRepository.addMinute(TimersState.MAIN_ID) }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }

        // One-tap presets: start the main timer immediately. Hold one to arm it for removal; a tap then removes it.
        var armed by remember { mutableStateOf<Long?>(null) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            state.presets.take(TimersState.MAX_PRESETS).chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { ms ->
                        val active = main != null && !ringing && main.totalMs == ms
                        val isArmed = armed == ms
                        val label = formatDuration(ms)
                        Row(
                            Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(CircleShape)
                                .background(if (isArmed) Coral else if (active) appColors.text else appColors.surface)
                                .then(if (active || isArmed) Modifier else Modifier.border(1.dp, appColors.outline, CircleShape))
                                .combinedClickable(
                                    onClickLabel = stringResource(if (isArmed) R.string.timer_remove_preset else R.string.timer_start_preset, label),
                                    onLongClickLabel = stringResource(R.string.timer_remove_preset, label),
                                    onLongClick = {
                                        Vibration.heavy()
                                        armed = ms
                                    },
                                ) {
                                    when {
                                        isArmed -> { TimerRepository.removePreset(ms); armed = null }
                                        armed != null -> armed = null
                                        else -> {
                                            Vibration.heavy()
                                            startWithPermission { TimerRepository.startMain(ms) }
                                        }
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val fg = if (isArmed || active) (if (isArmed) Color.White else appColors.background) else appColors.text
                            if (isArmed) Icon(AppIcons.Close, null, Modifier.size(14.dp), tint = fg)
                            FitText(label, style = AppType.button, color = fg)
                        }
                    }
                    repeat(3 - row.size) { Box(Modifier.weight(1f)) }
                }
            }
            Text(
                armed?.let { stringResource(R.string.timer_tap_to_remove, formatDuration(it)) } ?: stringResource(R.string.timer_hold_to_remove),
                style = AppType.small,
                color = appColors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // No Start button: releasing the dial starts the timer. Controls appear once it runs.
        Box(Modifier.fillMaxWidth().padding(top = 16.dp).height(72.dp)) {
            when {
                main == null -> Text(
                    stringResource(R.string.timer_hint),
                    style = AppType.label,
                    color = appColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.align(Alignment.Center),
                )
                ringing -> {}
                else -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircleIconButton(AppIcons.Reset, stringResource(R.string.action_reset), { TimerRepository.remove(TimersState.MAIN_ID) }, size = 72.dp, iconSize = 26.dp)
                    PillButton(
                        stringResource(if (main.running) R.string.action_pause else R.string.action_resume),
                        onClick = {
                            Vibration.heavy()
                            if (main.running) TimerRepository.pause(TimersState.MAIN_ID) else TimerRepository.resume(TimersState.MAIN_ID)
                        },
                        container = Coral,
                        content = Color.White,
                        height = 72.dp,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun BigRing(progress: Float, fill: Color, track: Color, arc: Color) {
    Canvas(Modifier.fillMaxSize()) {
        val stroke = size.minDimension * 0.067f
        val inset = stroke / 2
        val arcSize = Size(size.width - stroke, size.height - stroke)
        drawCircle(fill, radius = size.minDimension / 2 - inset)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
        drawArc(arc, -90f, 360f * progress, false, Offset(inset, inset), arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
    }
}

private enum class DialState { Idle, Running, Paused }

/**
 * The main timer's dial. Drag around the ring to wind time on (clockwise) or off; letting go
 * starts the timer. While it runs, the knob creeps back toward 12 o'clock as time passes, and
 * grabbing it again re-winds and restarts on release (winding to zero cancels). The scale is
 * non-linear ([DialMath]): seconds, then half minutes, minutes and five minutes, so one lap spans
 * 0 s to 2 h; the track turns coral once a full lap is wound on.
 */
@Composable
private fun TimerDial(
    valueMs: Long,
    state: DialState,
    endsAt: Long?,
    onWind: (Long) -> Unit,
    onRelease: (Long) -> Unit,
) {
    val dark = appColors.isDark
    val palette = ToolPalettes.Timer
    var dragging by remember { mutableStateOf(false) }
    var deg by remember { mutableFloatStateOf(DialMath.fromMs(valueMs)) }
    // Follow the timer (and presets/Reset) unless the user is holding the knob.
    LaunchedEffect(valueMs) { if (!dragging) deg = DialMath.fromMs(valueMs) }
    val ms = if (dragging) DialMath.toMs(deg) else valueMs
    // Snap the knob while winding; let it glide smoothly while counting down.
    val knobDeg = if (dragging || state == DialState.Idle) DialMath.fromMs(DialMath.toMs(deg)) else DialMath.fromMs(valueMs)
    val surface = appColors.surface
    val track = palette.tint(dark)
    val arcColor = if (state == DialState.Paused && !dragging) Coral.copy(alpha = 0.55f) else Coral
    val currentOnRelease by rememberUpdatedState(onRelease)
    val currentOnWind by rememberUpdatedState(onWind)
    val timeFormat = rememberTimeFormat()
    val lengthLabel = stringResource(R.string.timer_length)
    val startLabel = stringResource(R.string.action_start)
    val moreLabel = stringResource(R.string.timer_more_time)
    val lessLabel = stringResource(R.string.timer_less_time)

    Box(
        Modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                var last = 0f
                detectDragGestures(
                    onDragStart = { p ->
                        dragging = true
                        last = DialMath.angleAt(p.x - size.width / 2f, p.y - size.height / 2f)
                    },
                    onDragEnd = {
                        dragging = false
                        currentOnRelease(DialMath.toMs(deg))
                    },
                    onDragCancel = { dragging = false },
                ) { change, _ ->
                    change.consume()
                    val a = DialMath.angleAt(change.position.x - size.width / 2f, change.position.y - size.height / 2f)
                    val before = DialMath.toMs(deg)
                    deg = DialMath.wind(deg, last, a)
                    last = a
                    val after = DialMath.toMs(deg)
                    if (after != before) {
                        // A firmer tick on each scale mark (1 min, 5 min, 30 min, 1 h…).
                        if (after in MarkTimes) Vibration.heavy() else Vibration.tick()
                        currentOnWind(after)
                    }
                }
            }
            .semantics {
                contentDescription = lengthLabel
                stateDescription = formatDuration(ms)
                customActions = listOf(
                    CustomAccessibilityAction(startLabel) { if (ms > 0) currentOnRelease(ms); ms > 0 },
                    CustomAccessibilityAction(moreLabel) { currentOnWind(DialMath.toMs(DialMath.fromMs(ms) + 3f)); true },
                    CustomAccessibilityAction(lessLabel) { currentOnWind(DialMath.toMs((DialMath.fromMs(ms) - 3f).coerceAtLeast(0f))); true },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = size.minDimension * 0.067f
            val inset = stroke / 2
            val r = size.minDimension / 2 - inset
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val tl = Offset(inset, inset)
            drawCircle(surface, radius = r)
            drawArc(if (knobDeg >= 360f) Coral.copy(alpha = 0.45f) else track, 0f, 360f, false, tl, arcSize, style = Stroke(stroke))
            val lap = knobDeg % 360f
            val sweep = if (knobDeg > 0f && lap == 0f) 360f else lap
            if (sweep > 0f) drawArc(arcColor, -90f, sweep, false, tl, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            // The knob sits on the ring at the current time; it grows a little while held.
            val rad = Math.toRadians(knobDeg.toDouble())
            val knob = Offset(center.x + r * kotlin.math.sin(rad).toFloat(), center.y - r * kotlin.math.cos(rad).toFloat())
            val knobR = stroke * (if (dragging) 1.15f else 0.95f)
            drawCircle(Color.Black.copy(alpha = 0.12f), knobR + 2.dp.toPx(), knob + Offset(0f, 2.dp.toPx()))
            drawCircle(Color.White, knobR, knob)
            drawCircle(arcColor, knobR, knob, style = Stroke(stroke * 0.25f))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                formatCountdown(ms),
                style = AppType.numeric.copy(fontSize = if (ms >= 3_600_000) 54.sp else 66.sp),
                color = appColors.text,
            )
            Text(
                when {
                    dragging -> stringResource(
                        if (ms > 0) R.string.timer_let_go_start else if (state == DialState.Idle) R.string.timer_wind_clockwise else R.string.timer_let_go_cancel,
                    )
                    state == DialState.Running && endsAt != null -> stringResource(R.string.timer_ends_at, timeFormat.format(java.util.Date(endsAt)))
                    state == DialState.Paused -> stringResource(R.string.timer_paused)
                    else -> stringResource(R.string.timer_wind_dial)
                },
                style = AppType.label,
                color = appColors.muted,
            )
        }
    }
}

private val MarkTimes = setOf(60_000L, 300_000L, 1_800_000L, 3_600_000L, 7_200_000L)

/** Three wheels editing a duration; shared by the main ring and the Add timer screen. */
@Composable
fun TimeWheels(
    totalMs: Long,
    onChange: (Long) -> Unit,
    visibleRows: Int,
    rowHeight: Dp,
    centerSize: androidx.compose.ui.unit.TextUnit,
    sideSize: androidx.compose.ui.unit.TextUnit,
    columnWidth: Dp,
    modifier: Modifier = Modifier,
) {
    val dark = appColors.isDark
    val palette = ToolPalettes.Timer
    val total = totalMs / 1000
    val h = (total / 3600).toInt()
    val m = ((total / 60) % 60).toInt()
    val s = (total % 60).toInt()
    fun emit(nh: Int, nm: Int, ns: Int) = onChange((nh * 3600L + nm * 60L + ns) * 1000)

    Box(modifier, contentAlignment = Alignment.Center) {
        // Selection band behind the centre row.
        Box(
            Modifier
                .width(columnWidth * 3 + 8.dp)
                .height(rowHeight)
                .clip(RoundedCornerShape(12.dp))
                .background(palette.tint(dark)),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(
                Triple(stringResource(R.string.timer_hours_short), 24, h),
                Triple(stringResource(R.string.timer_minutes_short), 60, m),
                Triple(stringResource(R.string.timer_seconds_short), 60, s),
            ).forEachIndexed { i, (unit, count, v) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    WheelPicker(
                        value = v,
                        count = count,
                        onValueChange = { nv ->
                            when (i) {
                                0 -> emit(nv, m, s)
                                1 -> emit(h, nv, s)
                                else -> emit(h, m, nv)
                            }
                        },
                        label = stringResource(when (i) { 0 -> R.string.timer_hours; 1 -> R.string.timer_minutes; else -> R.string.timer_seconds }),
                        modifier = Modifier.width(columnWidth),
                        visibleRows = visibleRows,
                        rowHeight = rowHeight,
                        textStyle = AppType.numeric.copy(letterSpacing = 0.sp),
                        centerColor = palette.ink(dark),
                        sideColor = appColors.muted.copy(alpha = 0.7f),
                        centerSize = centerSize,
                        sideSize = sideSize,
                    )
                    Text(unit.uppercase(), style = AppType.overline.copy(fontSize = 11.sp), color = appColors.muted)
                }
            }
        }
    }
}

/** The time of day a timer ends, in the user's 12/24-hour format. */
@Composable
private fun rememberTimeFormat(): java.text.DateFormat {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    return remember(locale) { android.text.format.DateFormat.getTimeFormat(context) }
}

/** Page 2: extra timers as named cards, the most urgent on top. */
@Composable
private fun MoreTimersPage(state: TimersState, now: Long, onAdd: () -> Unit, onTalkFull: (Long) -> Unit) {
    val timers = state.sortedExtras(now)
    if (timers.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        ) {
            Box(
                Modifier.size(88.dp).clip(CircleShape).background(ToolPalettes.Timer.tint(appColors.isDark)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(AppIcons.Timer, null, Modifier.size(40.dp), tint = ToolPalettes.Timer.ink(appColors.isDark))
            }
            Text(
                stringResource(R.string.timer_none_title),
                style = AppType.title,
                color = appColors.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
            PillButton(
                stringResource(R.string.timer_add),
                onClick = onAdd,
                container = Coral,
                content = Color.White,
                height = 56.dp,
                icon = AppIcons.Plus,
                modifier = Modifier.padding(top = 20.dp),
            )
        }
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(top = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(timers, key = { it.id }) {
                when {
                    it.talk != null -> TalkCard(it, it.talk, now, { onTalkFull(it.id) }, Modifier.animateItem())
                    it.pomo != null -> PomoCard(it, it.pomo, now, Modifier.animateItem())
                    else -> TimerCard(it, now, Modifier.animateItem())
                }
            }
            item(key = "hint") {
                Text(
                    stringResource(R.string.timer_swipe_hint),
                    style = AppType.small,
                    color = appColors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).animateItem(),
                )
            }
        }
    }
}

/**
 * One extra timer. Its name heads the card (the length, when it has none), the countdown is big,
 * and the progress ring wraps the play/pause button. Swipe it away to remove it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimerCard(t: TimerItem, now: Long, modifier: Modifier = Modifier) {
    val dark = appColors.isDark
    val palette = ToolPalettes.Timer
    val ringing = t.ringing(now)
    val paused = !t.running
    val bg = when {
        ringing -> Coral
        t.running -> palette.tint(dark)
        else -> appColors.surface
    }
    val fg = when {
        ringing -> Color.White
        t.running -> palette.ink(dark)
        else -> appColors.text
    }
    val timeFormat = rememberTimeFormat()
    val removeLabel = stringResource(R.string.timer_remove)
    val shape = RoundedCornerShape(28.dp)
    val dismiss = rememberSwipeToDismissBoxState()

    SwipeToDismissBox(
        dismiss,
        modifier = modifier.semantics {
            customActions = listOf(CustomAccessibilityAction(removeLabel) { TimerRepository.remove(t.id); true })
        },
        // Only leftwards: a swipe to the right turns the page back to the dial.
        enableDismissFromStartToEnd = false,
        onDismiss = { TimerRepository.remove(t.id) },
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
                .clip(shape)
                .background(bg)
                .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        t.name.ifBlank { formatDuration(t.totalMs) },
                        style = AppType.tileTitle,
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (paused) {
                        Text(
                            stringResource(R.string.timer_paused).uppercase(LocalConfiguration.current.locales[0]),
                            style = AppType.overline.copy(fontSize = 11.sp),
                            color = appColors.muted,
                            maxLines = 1,
                            modifier = Modifier.clip(CircleShape).background(appColors.surface2).padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                FitText(
                    if (ringing) stringResource(R.string.timer_times_up) else formatCountdown(t.remaining(now)),
                    style = AppType.numeric.copy(fontSize = 40.sp),
                    color = fg,
                    minSize = 24.sp,
                )
                // The end time on a line of its own, so it is never cut off on a narrow card.
                Text(stringResource(R.string.timer_of, formatDuration(t.totalMs)), style = AppType.label, color = fg.copy(alpha = 0.75f))
                if (t.running && !ringing) {
                    Text(stringResource(R.string.timer_ends_at, timeFormat.format(java.util.Date(t.endsAt!!))), style = AppType.label, color = fg)
                }
                // +1 min while it counts; once it rings, Restart runs it again at its full length.
                Text(
                    stringResource(if (ringing) R.string.timer_restart else R.string.timer_plus_minute),
                    style = AppType.button.copy(fontSize = 14.sp),
                    color = if (ringing) palette.ink(false) else fg,
                    maxLines = 1,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .clip(CircleShape)
                        .background(if (ringing) Color.White else fg.copy(alpha = 0.08f))
                        .pressable(label = stringResource(if (ringing) R.string.timer_restart else R.string.timer_add_minute)) {
                            if (ringing) TimerRepository.restart(t.id) else TimerRepository.addMinute(t.id)
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            ProgressButton(t, now, ringing, fg)
        }
    }
}

/** Play/pause (or Stop, when ringing) inside a ring showing the time left. */
@Composable
private fun ProgressButton(t: TimerItem, now: Long, ringing: Boolean, fg: Color) {
    val palette = ToolPalettes.Timer
    val (icon, desc, action) = when {
        ringing -> Triple(AppIcons.Stop, stringResource(R.string.timer_stop_alarm), { TimerRepository.remove(t.id) })
        t.running -> Triple(AppIcons.Pause, stringResource(R.string.action_pause), { TimerRepository.pause(t.id) })
        else -> Triple(AppIcons.Play, stringResource(R.string.action_resume), { TimerRepository.resume(t.id) })
    }
    Box(Modifier.size(80.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 6.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(if (ringing) Color.White.copy(alpha = 0.3f) else fg.copy(alpha = 0.14f), 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                if (ringing) Color.White else if (t.running) Coral else fg.copy(alpha = 0.35f),
                -90f, 360f * (if (ringing) 1f else t.progress(now)), false, Offset(inset, inset), arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        CircleIconButton(
            icon, desc, action, size = 56.dp, iconSize = 22.dp,
            container = if (ringing) Color.White else if (t.running) Coral else appColors.surface2,
            content = if (ringing) palette.ink(false) else if (t.running) Color.White else appColors.text,
        )
    }
}
