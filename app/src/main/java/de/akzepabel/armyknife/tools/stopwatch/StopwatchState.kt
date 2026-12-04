package de.akzepabel.armyknife.tools.stopwatch

/**
 * Stopwatch state as plain data. Times are `SystemClock.elapsedRealtime()` millis, which keep
 * counting in deep sleep, so a running stopwatch survives the app being closed.
 */
data class StopwatchState(
    /** Time banked from earlier runs. */
    val accumulatedMs: Long = 0,
    /** When the current run began, or null when stopped. */
    val startedAt: Long? = null,
    /** Lap durations, oldest first. */
    val laps: List<Long> = emptyList(),
) {
    val running get() = startedAt != null

    fun elapsed(now: Long) = accumulatedMs + (startedAt?.let { (now - it).coerceAtLeast(0) } ?: 0)

    fun currentLap(now: Long) = elapsed(now) - laps.sum()

    fun start(now: Long) = if (running) this else copy(startedAt = now)

    fun stop(now: Long) = if (!running) this else copy(accumulatedMs = elapsed(now), startedAt = null)

    fun lap(now: Long) = if (!running) this else copy(laps = laps + currentLap(now))

    fun reset() = StopwatchState()

    /** elapsedRealtime values from another boot cannot be compared, even if uptime is now larger. */
    fun restored(now: Long, rebooted: Boolean): StopwatchState =
        if (startedAt != null && (rebooted || startedAt > now)) StopwatchState() else this

    /** Index of the fastest and slowest lap; only meaningful with two or more laps. */
    val fastestLap: Int? get() = if (laps.size < 2) null else laps.indices.minBy { laps[it] }
    val slowestLap: Int? get() = if (laps.size < 2) null else laps.indices.maxBy { laps[it] }
}

/** "01:12.48"; hours appear only when needed ("1:02:03.04"). */
fun formatStopwatch(ms: Long): String {
    val cs = (ms / 10) % 100
    val s = (ms / 1000) % 60
    val m = (ms / 60000) % 60
    val h = ms / 3600000
    return if (h > 0) "%d:%02d:%02d.%02d".format(h, m, s, cs) else "%02d:%02d.%02d".format(m, s, cs)
}
