package de.akzepabel.armyknife.tools.worldclock

import java.time.ZonedDateTime
import java.time.LocalTime
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs

/** How a city's clock relates to the one here at [at]. */
data class Relative(
    /** Minutes the city's clock is ahead of here (negative: behind). */
    val offsetMinutes: Int,
    /** The city's date minus today's date here: 1 is tomorrow, -1 yesterday. */
    val dayDiff: Int,
    /** Between 6:00 and 20:00 there. */
    val daytime: Boolean,
)

/**
 * [at] may be planned ahead with the slider; days still count from [today] here, so a planned
 * time past midnight is "Tomorrow" even where the planned date here has turned too.
 */
fun relative(at: Instant, zone: ZoneId, here: ZoneId, today: LocalDate): Relative {
    val there = at.atZone(zone)
    val offset = (there.offset.totalSeconds - at.atZone(here).offset.totalSeconds) / 60
    return Relative(
        offsetMinutes = offset,
        dayDiff = ChronoUnit.DAYS.between(today, there.toLocalDate()).toInt(),
        daytime = there.hour in 6 until 20,
    )
}

/** "3", "3½", "5¾" (Kathmandu), "½": hours as people say them, without the sign. */
fun hoursText(minutes: Int): String {
    val m = abs(minutes)
    val whole = m / 60
    val frac = when (m % 60) {
        0 -> ""
        15 -> "¼"
        30 -> "½"
        45 -> "¾"
        else -> ":" + (m % 60).toString().padStart(2, '0')
    }
    return if (whole == 0 && frac.isNotEmpty() && !frac.startsWith(":")) frac else "$whole$frac"
}

/** The name for the phone's own zone: a known city's or zone place's, else the zone's place name. */
fun hereName(zone: ZoneId, locale: Locale): String {
    val place = zone.id.substringAfterLast('/').replace('_', ' ')
    return Cities.firstOrNull { it.zone == zone.id && fold(it.name) == fold(place) }?.name(locale)
        ?: Places.byId(Places.ZONE_PREFIX + zone.id)?.name(locale)
        ?: place
}

/** A change of the clocks in a zone: [forward] in spring (summer time starts), by [minutes]. */
data class ClockChange(val at: Instant, val forward: Boolean, val minutes: Int)

/** The next [max] clock changes in [zone] after [from], within about a year; none where clocks never change. */
fun clockChanges(zone: ZoneId, from: Instant, max: Int = 2): List<ClockChange> {
    val limit = from.plus(Duration.ofDays(400))
    val out = mutableListOf<ClockChange>()
    var t = from
    while (out.size < max) {
        val tr = zone.rules.nextTransition(t) ?: break
        if (tr.instant > limit) break
        out += ClockChange(tr.instant, tr.isGap, abs(tr.duration.toMinutes()).toInt())
        t = tr.instant
    }
    return out
}

/** Monday to Friday, 9:00 to 18:00 there: a good time to call someone at work. */
fun isWorkingHours(at: Instant, zone: ZoneId): Boolean {
    val there = at.atZone(zone)
    return there.dayOfWeek.value <= 5 && there.hour in 9 until 18
}

/**
 * The instant at which the clock in [zone] shows [time] on the day it shows at [at]: tapping a
 * city's time and setting 15:00 plans for 15:00 there.
 */
fun planFor(at: Instant, zone: ZoneId, time: LocalTime): Instant =
    ZonedDateTime.of(at.atZone(zone).toLocalDate(), time, zone).toInstant()
