package de.akzepabel.armyknife.tools.dates

import android.content.Context
import android.content.SharedPreferences
import androidx.annotation.StringRes
import androidx.core.content.edit
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.widgets.TodayWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate

enum class DatesMode(@param:StringRes val label: Int) { Today(R.string.dates_today_tab), Between(R.string.dates_between), Add(R.string.dates_add), School(R.string.dates_school_tab) }

/**
 * The date calculator's inputs. A null date means "today", so it moves on with the calendar
 * rather than sticking to the day it was set.
 */
data class DatesState(
    val mode: DatesMode = DatesMode.Today,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val start: LocalDate? = null,
    val amount: Int = 30,
    val unit: DateUnit = DateUnit.Days,
    val earlier: Boolean = false,
    /** Whose public holidays working days leave out; null for none. */
    val state: Region? = null,
    /** The second state on the school holidays tab. */
    val compareState: Region? = null,
    /** The school year shown there (its first calendar year); null for the current one. Not saved: it opens on the current one. */
    val schoolYear: Int? = null,
    /** Whether the first day counts too, as for a holiday booked from Monday to Friday. */
    val bothDays: Boolean = false,
    /** Whether Saturday is a working day, as in shops and much of the trades. */
    val saturdays: Boolean = false,
    /** Whether the Today page lists every other calendar, not just the first three. */
    val calendarsOpen: Boolean = false,
) {
    fun result(today: LocalDate): LocalDate =
        DateMath.add(start ?: today, if (earlier) -amount.toLong() else amount.toLong(), unit, state, saturdays)

    companion object {
        const val MAX_AMOUNT = 99_999

        /** A picked date as stored: picking today makes it follow today again. */
        fun stored(picked: LocalDate, today: LocalDate): LocalDate? = picked.takeIf { it != today }
    }
}

object DatesStore {
    private lateinit var prefs: SharedPreferences
    private lateinit var app: Context
    private val _state = MutableStateFlow(DatesState())
    val state: StateFlow<DatesState> = _state.asStateFlow()

    fun init(context: Context) {
        Holidays.install(context)
        app = context.applicationContext
        prefs = context.getSharedPreferences("dates", Context.MODE_PRIVATE)
        fun date(key: String) = prefs.getLong(key, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
        _state.value = DatesState(
            mode = DatesMode.entries.firstOrNull { it.name == prefs.getString("mode", null) } ?: DatesMode.Today,
            from = date("from"),
            to = date("to"),
            start = date("start"),
            amount = prefs.getInt("amount", 30),
            unit = DateUnit.entries.firstOrNull { it.name == prefs.getString("unit", null) } ?: DateUnit.Days,
            earlier = prefs.getBoolean("earlier", false),
            state = Region.parse(prefs.getString("state", null)),
            compareState = Region.parse(prefs.getString("compare_state", null)),
            bothDays = prefs.getBoolean("both_days", false),
            saturdays = prefs.getBoolean("saturdays", false),
            calendarsOpen = prefs.getBoolean("calendars_open", false),
        )
    }

    fun change(f: (DatesState) -> DatesState) {
        val old = _state.value
        val s = f(old)
        _state.value = s
        if (s.state != old.state) TodayWidget.refresh(app)
        prefs.edit {
            putString("mode", s.mode.name)
            fun date(key: String, d: LocalDate?) = if (d == null) remove(key) else putLong(key, d.toEpochDay())
            date("from", s.from)
            date("to", s.to)
            date("start", s.start)
            putInt("amount", s.amount)
            putString("unit", s.unit.name)
            putBoolean("earlier", s.earlier)
            if (s.state == null) remove("state") else putString("state", s.state.code)
            if (s.compareState == null) remove("compare_state") else putString("compare_state", s.compareState.code)
            putBoolean("both_days", s.bothDays)
            putBoolean("saturdays", s.saturdays)
            putBoolean("calendars_open", s.calendarsOpen)
        }
    }
}
