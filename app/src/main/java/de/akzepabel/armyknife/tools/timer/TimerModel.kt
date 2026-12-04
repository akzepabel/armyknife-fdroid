package de.akzepabel.armyknife.tools.timer

import de.akzepabel.armyknife.R

/** Pomodoro lengths: [rounds] work phases with short breaks between, then a long break. */
data class PomoPlan(val workMs: Long = 25 * 60_000L, val breakMs: Long = 5 * 60_000L, val longMs: Long = 15 * 60_000L, val rounds: Int = 4) {
    fun ms(phase: PomoPhase) = when (phase) {
        PomoPhase.Work -> workMs
        PomoPhase.Break -> breakMs
        PomoPhase.LongBreak -> longMs
    }

    /** One work-and-break cycle: every round's work, the short breaks between them, the long break. */
    val cycleMs get() = rounds * workMs + (rounds - 1) * breakMs + longMs
}

enum class PomoPhase(val key: String, val label: Int) {
    Work("work", R.string.pomo_work), Break("break", R.string.pomo_break), LongBreak("long", R.string.pomo_long);

    companion object {
        fun fromKey(k: String?) = entries.firstOrNull { it.key == k } ?: Work
    }
}

/** A talk timer's warnings, as time before the end. After the end it counts on instead of ringing. */
data class Talk(val firstMs: Long = 5 * 60_000L, val lastMs: Long = 2 * 60_000L)

enum class TalkPhase { Main, First, Last, Over }

/** Where a Pomodoro timer is in its cycle. [round] counts from 1. */
data class Pomo(val plan: PomoPlan, val phase: PomoPhase = PomoPhase.Work, val round: Int = 1) {
    fun next(): Pomo = when (phase) {
        PomoPhase.Work -> if (round >= plan.rounds) copy(phase = PomoPhase.LongBreak) else copy(phase = PomoPhase.Break)
        PomoPhase.Break -> copy(phase = PomoPhase.Work, round = round + 1)
        PomoPhase.LongBreak -> copy(phase = PomoPhase.Work, round = 1)
    }

    val phaseMs get() = plan.ms(phase)
}

/**
 * One countdown. While running it stores the wall-clock instant it ends ([endsAt], the same clock
 * AlarmManager.setAlarmClock uses); while paused it stores what was left. It rings once
 * now ≥ endsAt, and keeps ringing until stopped (removed).
 */
data class TimerItem(
    val id: Long,
    val name: String = "",
    val totalMs: Long,
    val endsAt: Long? = null,
    val pausedRemainingMs: Long = totalMs,
    /** Set for a Pomodoro timer, which moves on to its next phase instead of ringing. */
    val pomo: Pomo? = null,
    /** Set for a talk timer, which warns before its end and counts on after it. */
    val talk: Talk? = null,
) {
    val running get() = endsAt != null

    fun remaining(now: Long) = endsAt?.let { (it - now).coerceAtLeast(0) } ?: pausedRemainingMs

    fun ringing(now: Long) = pomo == null && talk == null && endsAt != null && now >= endsAt

    /** A talk timer's phase: before the first warning, after it, after the last one, or over time. */
    fun talkPhase(now: Long): TalkPhase {
        val t = talk ?: return TalkPhase.Main
        val left = remaining(now)
        return when {
            left > t.firstMs -> TalkPhase.Main
            left > t.lastMs -> TalkPhase.First
            left > 0 -> TalkPhase.Last
            else -> TalkPhase.Over
        }
    }

    /** How far a running talk timer is past its end. */
    fun overMs(now: Long) = endsAt?.let { (now - it).coerceAtLeast(0) } ?: 0L

    /** The next warning (or the end) still to come for a running talk timer; null when none is left. */
    fun nextTalkSignal(now: Long): Long? {
        val t = talk ?: return null
        val end = endsAt ?: return null
        return listOf(end - t.firstMs, end - t.lastMs, end).firstOrNull { it > now }
    }

    /** A running Pomodoro timer whose phase is over and not yet moved on. */
    fun pomoDue(now: Long) = pomo != null && endsAt != null && now >= endsAt

    /**
     * Moves a Pomodoro timer through every phase that has ended by [now]; each next phase starts
     * when the last one ended, so a late alarm doesn't stretch the cycle.
     */
    fun catchUp(now: Long): TimerItem {
        var t = this
        while (t.pomoDue(now)) {
            val p = t.pomo!!.next()
            t = t.copy(pomo = p, totalMs = p.phaseMs, endsAt = t.endsAt!! + p.phaseMs, pausedRemainingMs = p.phaseMs)
        }
        return t
    }

    /** Skips to the next Pomodoro phase, which starts now (or waits, if paused). */
    fun skip(now: Long): TimerItem {
        val p = pomo?.next() ?: return this
        return copy(pomo = p, totalMs = p.phaseMs, endsAt = if (running) now + p.phaseMs else null, pausedRemainingMs = p.phaseMs)
    }

    /** Fraction left, 1 → 0. */
    fun progress(now: Long) = if (totalMs <= 0) 0f else (remaining(now).toFloat() / totalMs).coerceIn(0f, 1f)

    // A talk over its time keeps counting: pausing it would lose how far over it is.
    fun pause(now: Long) = if (!running || ringing(now) || (talk != null && remaining(now) == 0L)) this else copy(endsAt = null, pausedRemainingMs = remaining(now))

    fun resume(now: Long) = if (running) this else copy(endsAt = now + pausedRemainingMs)

    /** +1 min; grows the total too when the extra time exceeds it, so the ring never overflows. */
    fun addMinute(now: Long): TimerItem {
        val left = remaining(now) + 60_000
        return copy(
            totalMs = maxOf(totalMs, left),
            endsAt = endsAt?.let { now + left },
            pausedRemainingMs = if (running) pausedRemainingMs else left,
        )
    }

    companion object {
        fun started(id: Long, totalMs: Long, now: Long, name: String = "") =
            TimerItem(id = id, name = name, totalMs = totalMs, endsAt = now + totalMs)
    }
}

/** Everything the Timer tool persists. The main timer is page 1; [extras] are page 2. */
data class TimersState(
    val main: TimerItem? = null,
    /** What the dial on page 1 is set to while the main timer is idle. */
    val mainSetMs: Long = 5 * 60_000,
    val extras: List<TimerItem> = emptyList(),
    val presets: List<Long> = DefaultPresets,
    val nextId: Long = 1,
) {
    val all get() = listOfNotNull(main) + extras

    fun startMain(totalMs: Long, now: Long) =
        copy(main = TimerItem.started(MAIN_ID, totalMs, now), mainSetMs = totalMs)

    fun stopMain() = copy(main = null)

    fun addExtra(totalMs: Long, name: String, now: Long) =
        copy(extras = listOf(TimerItem.started(nextId + EXTRA_ID_BASE, totalMs, now, name)) + extras, nextId = nextId + 1)

    /** Adds a one-tap preset, unless it is there already or all [MAX_PRESETS] places are taken. */
    fun addPomo(plan: PomoPlan, now: Long) =
        copy(extras = listOf(TimerItem.started(nextId + EXTRA_ID_BASE, plan.workMs, now).copy(pomo = Pomo(plan))) + extras, nextId = nextId + 1)

    fun addTalk(totalMs: Long, talk: Talk, now: Long) =
        copy(extras = listOf(TimerItem.started(nextId + EXTRA_ID_BASE, totalMs, now).copy(talk = talk)) + extras, nextId = nextId + 1)

    /** Moves every Pomodoro timer past the phases that have ended. */
    fun catchUp(now: Long) = copy(main = main?.catchUp(now), extras = extras.map { it.catchUp(now) })

    fun addPreset(ms: Long) = if (ms <= 0 || ms in presets || presetsFull) this else copy(presets = (presets + ms).sorted())

    val presetsFull: Boolean get() = presets.size >= MAX_PRESETS

    fun update(id: Long, f: (TimerItem) -> TimerItem) =
        if (id == MAIN_ID) copy(main = main?.let(f)) else copy(extras = extras.map { if (it.id == id) f(it) else it })

    /** Starts a timer over at its full length, keeping its name (for a finished one). */
    fun restart(id: Long, now: Long) = update(id) { TimerItem.started(it.id, it.totalMs, now, it.name) }

    /** Page 2's order: ringing timers first, then Pomodoro and talk ones, then running ones by time left, then paused ones. */
    fun sortedExtras(now: Long): List<TimerItem> = extras.sortedWith(
        compareBy<TimerItem>({ if (it.ringing(now)) 0 else if (it.pomo != null || it.talk != null) 1 else if (it.running) 2 else 3 }, { it.remaining(now) }),
    )

    fun remove(id: Long) = if (id == MAIN_ID) stopMain() else copy(extras = extras.filterNot { it.id == id })

    fun find(id: Long) = all.firstOrNull { it.id == id }

    companion object {
        const val MAIN_ID = 0L
        const val MAX_PRESETS = 6
        /** Extra timer ids start here so they never collide with the main timer's notification id. */
        const val EXTRA_ID_BASE = 100L
        val DefaultPresets = listOf(1, 3, 5, 10, 15, 30).map { it * 60_000L }
    }
}

/** "4:32", "1:02:03". */
fun formatCountdown(ms: Long): String {
    val total = (ms + 999) / 1000 // round up: a timer showing 0:00 should have ended
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

/** "5 min", "1 h", "1 h 30 min", "45 s". */
fun formatDuration(ms: Long): String {
    val total = ms / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    return buildList {
        if (h > 0) add("$h h")
        if (m > 0) add("$m min")
        if (s > 0 || (h == 0L && m == 0L)) add("$s s")
    }.joinToString(" ")
}
