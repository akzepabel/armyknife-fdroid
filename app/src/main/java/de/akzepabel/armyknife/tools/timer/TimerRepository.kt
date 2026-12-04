package de.akzepabel.armyknife.tools.timer

import android.annotation.SuppressLint
import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import de.akzepabel.armyknife.widgets.TimerWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * Single source of truth for all timers. Every change is saved and handed to [TimerScheduler],
 * which keeps alarms and notifications in line, so timers fire even if the app is killed.
 */
@SuppressLint("StaticFieldLeak") // Holds only the application context.
object TimerRepository {
    private lateinit var app: Context
    private lateinit var prefs: SharedPreferences
    private val _state = MutableStateFlow(TimersState())
    val state: StateFlow<TimersState> = _state.asStateFlow()

    fun now() = System.currentTimeMillis()

    fun init(context: Context) {
        app = context.applicationContext
        prefs = app.getSharedPreferences("timers", Context.MODE_PRIVATE)
        _state.value = prefs.getString("state", null)?.let(::decode) ?: TimersState()
        TimerScheduler.createChannels(app)
    }

    /** Re-arms alarms (after a reboot, or an app update), moving Pomodoro timers past phases that ended meanwhile. */
    fun resync() = change { it.catchUp(now()) }

    /** Moves Pomodoro timers on to the phase they should be in now; true if one had a phase end. */
    fun catchUp(): Boolean {
        val now = now()
        if (_state.value.all.none { it.pomoDue(now) }) return false
        change { it.catchUp(now) }
        return true
    }

    fun addPomo(plan: PomoPlan) = change { it.addPomo(plan, now()) }
    fun addTalk(totalMs: Long, talk: Talk) = change { it.addTalk(totalMs, talk, now()) }

    /** The talk lengths last started: total, first and last warning before the end. */
    var talkPlan: Pair<Long, Talk>
        get() = app.getSharedPreferences("timer_ui", Context.MODE_PRIVATE).let { p ->
            val d = Talk()
            p.getLong("talk_total", 20 * 60_000L) to Talk(p.getLong("talk_first", d.firstMs), p.getLong("talk_last", d.lastMs))
        }
        set(v) = app.getSharedPreferences("timer_ui", Context.MODE_PRIVATE).edit {
            putLong("talk_total", v.first); putLong("talk_first", v.second.firstMs); putLong("talk_last", v.second.lastMs)
        }
    fun skip(id: Long) = change { it.update(id) { t -> t.skip(now()) } }

    /** The Pomodoro lengths last started, kept with the timer's other choices in "timer_ui". */
    var pomoPlan: PomoPlan
        get() = app.getSharedPreferences("timer_ui", Context.MODE_PRIVATE).let { p ->
            val d = PomoPlan()
            PomoPlan(
                workMs = p.getLong("pomo_work", d.workMs),
                breakMs = p.getLong("pomo_break", d.breakMs),
                longMs = p.getLong("pomo_long", d.longMs),
                rounds = p.getInt("pomo_rounds", d.rounds),
            )
        }
        set(v) = app.getSharedPreferences("timer_ui", Context.MODE_PRIVATE).edit {
            putLong("pomo_work", v.workMs); putLong("pomo_break", v.breakMs); putLong("pomo_long", v.longMs); putInt("pomo_rounds", v.rounds)
        }

    fun startMain(ms: Long) = change { it.startMain(ms, now()) }
    fun setMainDuration(ms: Long) = change { it.copy(mainSetMs = ms) }
    fun addExtra(ms: Long, name: String) = change { it.addExtra(ms, name.trim(), now()) }
    fun addPreset(ms: Long) = change { it.addPreset(ms) }
    fun removePreset(ms: Long) = change { it.copy(presets = it.presets - ms) }
    fun pause(id: Long) = change { it.update(id) { t -> t.pause(now()) } }
    fun resume(id: Long) = change { it.update(id) { t -> t.resume(now()) } }
    fun addMinute(id: Long) = change { it.update(id) { t -> t.addMinute(now()) } }
    fun restart(id: Long) = change { it.restart(id, now()) }

    /** Stops a ringing timer or discards a running one. The main timer goes back to its wheels. */
    fun remove(id: Long) = change { it.remove(id) }

    private fun change(f: (TimersState) -> TimersState) {
        val next = f(_state.value)
        _state.value = next
        prefs.edit { putString("state", encode(next)) }
        TimerScheduler.sync(app, next, now())
        TimerWidget.refresh(app)
    }

    private fun encode(s: TimersState) = JSONObject().apply {
        s.main?.let { put("main", it.toJson()) }
        put("mainSetMs", s.mainSetMs)
        put("extras", JSONArray(s.extras.map { it.toJson() }))
        put("presets", JSONArray(s.presets))
        put("nextId", s.nextId)
    }.toString()

    private fun decode(json: String): TimersState? = runCatching {
        val o = JSONObject(json)
        val extras = o.optJSONArray("extras") ?: JSONArray()
        val presets = o.optJSONArray("presets")
        TimersState(
            main = o.optJSONObject("main")?.toTimer(),
            mainSetMs = o.optLong("mainSetMs", 5 * 60_000),
            extras = (0 until extras.length()).map { extras.getJSONObject(it).toTimer() },
            presets = presets?.let { p -> (0 until p.length()).map { p.getLong(it) } } ?: TimersState.DefaultPresets,
            nextId = o.optLong("nextId", 1),
        )
    }.getOrNull()

    private fun TimerItem.toJson() = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("total", totalMs)
        endsAt?.let { put("endsAt", it) }
        put("paused", pausedRemainingMs)
        talk?.let { put("talk", JSONObject().apply { put("first", it.firstMs); put("last", it.lastMs) }) }
        pomo?.let { p ->
            put("pomo", JSONObject().apply {
                put("work", p.plan.workMs); put("break", p.plan.breakMs); put("long", p.plan.longMs); put("rounds", p.plan.rounds)
                put("phase", p.phase.key); put("round", p.round)
            })
        }
    }

    private fun JSONObject.toTimer() = TimerItem(
        id = getLong("id"),
        name = optString("name"),
        totalMs = getLong("total"),
        endsAt = if (has("endsAt")) getLong("endsAt") else null,
        pausedRemainingMs = optLong("paused", getLong("total")),
        talk = optJSONObject("talk")?.let { Talk(it.optLong("first", Talk().firstMs), it.optLong("last", Talk().lastMs)) },
        pomo = optJSONObject("pomo")?.let { p ->
            val d = PomoPlan()
            Pomo(
                PomoPlan(p.optLong("work", d.workMs), p.optLong("break", d.breakMs), p.optLong("long", d.longMs), p.optInt("rounds", d.rounds).coerceAtLeast(1)),
                PomoPhase.fromKey(p.optString("phase")),
                p.optInt("round", 1).coerceAtLeast(1),
            )
        },
    )
}
