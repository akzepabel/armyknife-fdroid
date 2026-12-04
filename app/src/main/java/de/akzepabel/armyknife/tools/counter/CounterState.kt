package de.akzepabel.armyknife.tools.counter

/**
 * One counter. Each tap adds [step]; [target] (0: none) is a number to reach, such as rows or laps;
 * with [negative] it may go below zero, as scores can.
 */
data class Tally(val name: String, val count: Int = 0, val step: Int = 1, val target: Int = 0, val negative: Boolean = false) {
    val reached: Boolean get() = target > 0 && count >= target
}

/** The English name of a new counter; the screen passes the translated one. */
fun defaultName(n: Int) = "Counter $n"

/** Named tally counters; one is active. Counts stay at zero or above unless a counter allows negatives. */
data class CounterState(
    val counters: List<Tally> = listOf(Tally(defaultName(1))),
    val active: Int = 0,
) {
    val current: Tally get() = counters[active.coerceIn(0, counters.lastIndex)]

    fun add(by: Int) = add(active, by)

    /** Counts on any counter and makes it the active one, so the volume keys follow the last tap. */
    fun add(index: Int, by: Int) = select(index).update { t ->
        val next = t.count + by * t.step
        t.copy(count = if (t.negative) next.coerceIn(-MAX_COUNT, MAX_COUNT) else next.coerceIn(0, MAX_COUNT))
    }

    /** All counters added up, as for people counted at several doors. */
    val total: Long get() = counters.sumOf { it.count.toLong() }

    /** Step, target and whether it may go negative; turning negatives off lifts a negative count to zero. */
    fun configure(index: Int, step: Int, target: Int, negative: Boolean) = copy(
        counters = counters.mapIndexed { i, t ->
            if (i != index) t
            else t.copy(step = step.coerceIn(1, MAX_STEP), target = target.coerceIn(0, MAX_COUNT), negative = negative, count = if (negative) t.count else t.count.coerceAtLeast(0))
        },
    )

    fun reset() = reset(active)

    fun reset(index: Int) = copy(counters = counters.mapIndexed { i, t -> if (i == index) t.copy(count = 0) else t })

    fun select(index: Int) = copy(active = index.coerceIn(0, counters.lastIndex))

    /** Adds a counter with the next free "Counter N" name ([name] in the user's language) and makes it active. */
    fun newCounter(name: (Int) -> String = ::defaultName): CounterState {
        var n = counters.size + 1
        while (counters.any { it.name == name(n) }) n++
        return copy(counters = counters + Tally(name(n)), active = counters.size)
    }

    fun rename(index: Int, name: String) =
        copy(counters = counters.mapIndexed { i, t -> if (i == index) t.copy(name = name.trim().ifEmpty { t.name }) else t })

    /** Removes a counter; the last one left is reset instead, so there is always one. */
    fun delete(index: Int, name: (Int) -> String = ::defaultName): CounterState {
        if (counters.size == 1) return copy(counters = listOf(Tally(name(1))), active = 0)
        val left = counters.filterIndexed { i, _ -> i != index }
        val newActive = when {
            active > index -> active - 1
            active == index -> (index - 1).coerceAtLeast(0)
            else -> active
        }
        return copy(counters = left, active = newActive.coerceIn(0, left.lastIndex))
    }

    companion object {
        const val MAX_COUNT = 9_999_999
        const val MAX_STEP = 1_000
    }

    private fun update(f: (Tally) -> Tally) =
        copy(counters = counters.mapIndexed { i, t -> if (i == active) f(t) else t })
}
