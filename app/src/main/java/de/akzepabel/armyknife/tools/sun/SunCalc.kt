package de.akzepabel.armyknife.tools.sun

import org.shredzone.commons.suncalc.MoonIllumination
import org.shredzone.commons.suncalc.MoonPhase
import org.shredzone.commons.suncalc.MoonPosition
import org.shredzone.commons.suncalc.MoonTimes
import org.shredzone.commons.suncalc.SunPosition
import org.shredzone.commons.suncalc.SunTimes
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.sin

/** When the sun crosses one altitude on a day: [up] in the morning, [down] in the evening; null where it doesn't that day. */
data class Crossing(val up: ZonedDateTime?, val down: ZonedDateTime?)

/** Everything the Sun tool shows for one day at one place, in that place's [zone]. */
data class SunDay(
    val date: LocalDate,
    val zone: ZoneId,
    val sun: Crossing,
    val civil: Crossing,
    val nautical: Crossing,
    val astronomical: Crossing,
    /** 4° below the horizon: blue hour turns golden in the morning, golden turns blue in the evening. */
    val blueGolden: Crossing,
    /** 6° above the horizon: where golden hour ends in the morning and starts in the evening. */
    val golden: Crossing,
    val noon: ZonedDateTime?,
    /** The sun's height at noon, in degrees. */
    val noonAltitude: Double,
    val alwaysUp: Boolean,
    val alwaysDown: Boolean,
    val dayLength: Duration,
    val moonRise: ZonedDateTime?,
    val moonSet: ZonedDateTime?,
    /** Where the sun rises and sets, in degrees from true north, clockwise. */
    val riseAzimuth: Double?,
    val setAzimuth: Double?,
) {
    /** Blue hour (6° to 4° below) and golden hour (4° below to 6° above), morning and evening. */
    val blueMorning get() = Span(civil.up, blueGolden.up)
    val goldenMorning get() = Span(blueGolden.up, golden.up)
    val goldenEvening get() = Span(golden.down, blueGolden.down)
    val blueEvening get() = Span(blueGolden.down, civil.down)
}

/** From [start] to [end]; either is null where the sun doesn't get there that day. */
data class Span(val start: ZonedDateTime?, val end: ZonedDateTime?)

/** Where something is in the sky: [altitude] above the horizon and [azimuth] from true north, in degrees. */
data class SkyPosition(val altitude: Double, val azimuth: Double)

/** The next sunrise or sunset after an instant, whichever comes first. */
data class NextSunEvent(val at: ZonedDateTime, val rise: Boolean)

/** A solstice or equinox: [quarter] 0 March equinox, 1 June solstice, 2 September equinox, 3 December solstice. */
data class Season(val quarter: Int, val at: ZonedDateTime)

/** A run of days without sunset ([from] to [to], inclusive), or without sunrise; [days] long. */
data class Spell(val from: LocalDate, val to: LocalDate, val days: Int)

/**
 * One day of the year: sunrise to sunset and civil dawn to dusk as clock hours for the chart (a
 * sunset after midnight is past 24), and the times themselves for reading out.
 */
data class DaySpan(
    val date: LocalDate,
    val rise: Double,
    val set: Double,
    val dawn: Double,
    val dusk: Double,
    val sun: Crossing = Crossing(null, null),
    val civil: Crossing = Crossing(null, null),
    val nautical: Crossing = Crossing(null, null),
    val astronomical: Crossing = Crossing(null, null),
    val alwaysUp: Boolean = false,
    val alwaysDown: Boolean = false,
    val length: Duration = Duration.ZERO,
)

/** One year at one place: every day's [days] for the chart and the extremes. */
data class SunYear(
    val year: Int,
    val days: List<DaySpan>,
    val longest: Pair<LocalDate, Duration>?,
    val shortest: Pair<LocalDate, Duration>?,
    val earliestRise: ZonedDateTime?,
    val latestRise: ZonedDateTime?,
    val earliestSet: ZonedDateTime?,
    val latestSet: ZonedDateTime?,
    val midnightSun: Spell?,
    val polarNight: Spell?,
    val seasons: List<Season>,
)

/** The moon at an instant: [fraction] lit (0..1), [phase] the closest of the eight named phases, [waxing]. */
data class Moon(val fraction: Double, val phase: MoonPhase.Phase, val waxing: Boolean)

/** A main moon phase: when, and the moon's distance then; [superMoon] as commons-suncalc counts it (under 360,000 km). */
data class PhaseEvent(val phase: MoonPhase.Phase, val at: ZonedDateTime, val distanceKm: Double, val superMoon: Boolean)

/** Sun and moon times from commons-suncalc (Apache 2.0), offline. */
object SunCalc {
    /** The sun's highest noon of the year at [lat] (summer solstice), so charts can keep one scale all year. */
    fun yearMaxAltitude(lat: Double): Double = (90.0 - Math.abs(lat) + 23.44).coerceAtMost(90.0)

    private fun crossing(date: LocalDate, zone: ZoneId, lat: Double, lon: Double, twilight: SunTimes.Twilight): Pair<Crossing, SunTimes> =
        crossing(date, zone, lat, lon, SunTimes.compute().twilight(twilight))

    private fun crossing(date: LocalDate, zone: ZoneId, lat: Double, lon: Double, degrees: Double): Crossing =
        crossing(date, zone, lat, lon, SunTimes.compute().twilight(degrees)).first

    private fun crossing(date: LocalDate, zone: ZoneId, lat: Double, lon: Double, params: SunTimes.Parameters): Pair<Crossing, SunTimes> {
        val t = params.on(date).timezone(zone).at(lat, lon).oneDay().execute()
        // Rise and set within the day; a set before the rise belongs to the night before.
        return Crossing(t.rise, t.set) to t
    }

    fun day(date: LocalDate, zone: ZoneId, lat: Double, lon: Double): SunDay {
        val (sun, times) = crossing(date, zone, lat, lon, SunTimes.Twilight.VISUAL)
        val start = date.atStartOfDay(zone)
        val end = date.plusDays(1).atStartOfDay(zone)
        val length = when {
            times.isAlwaysUp -> Duration.between(start, end)
            times.isAlwaysDown -> Duration.ZERO
            else -> {
                val rise = sun.up ?: start
                val set = sun.down?.takeIf { it.isAfter(rise) } ?: end
                Duration.between(rise, set)
            }
        }
        val noon = times.noon?.takeIf { !it.isBefore(start) && it.isBefore(end) }
            ?: SunTimes.compute().on(date).timezone(zone).at(lat, lon).fullCycle().execute().noon
        val moon = MoonTimes.compute().on(date).timezone(zone).at(lat, lon).oneDay().execute()
        return SunDay(
            date = date,
            zone = zone,
            sun = sun,
            civil = crossing(date, zone, lat, lon, SunTimes.Twilight.CIVIL).first,
            nautical = crossing(date, zone, lat, lon, SunTimes.Twilight.NAUTICAL).first,
            astronomical = crossing(date, zone, lat, lon, SunTimes.Twilight.ASTRONOMICAL).first,
            blueGolden = crossing(date, zone, lat, lon, -4.0),
            golden = crossing(date, zone, lat, lon, 6.0),
            noon = noon,
            noonAltitude = noon?.let { altitude(it, lat, lon) } ?: 0.0,
            alwaysUp = times.isAlwaysUp,
            alwaysDown = times.isAlwaysDown,
            dayLength = length,
            moonRise = moon.rise,
            moonSet = moon.set,
            riseAzimuth = sun.up?.let { sunPosition(it, lat, lon).azimuth },
            setAzimuth = sun.down?.let { sunPosition(it, lat, lon).azimuth },
        )
    }

    fun sunPosition(at: ZonedDateTime, lat: Double, lon: Double): SkyPosition =
        SunPosition.compute().on(at).at(lat, lon).execute().let { SkyPosition(it.altitude, it.azimuth) }

    fun moonPosition(at: ZonedDateTime, lat: Double, lon: Double): SkyPosition =
        MoonPosition.compute().on(at).at(lat, lon).execute().let { SkyPosition(it.altitude, it.azimuth) }

    /** The next sunrise or sunset within two days of [from]; null in midnight sun or polar night. */
    fun nextSunEvent(from: ZonedDateTime, lat: Double, lon: Double): NextSunEvent? {
        val t = SunTimes.compute().on(from).at(lat, lon).limit(Duration.ofDays(2)).execute()
        val rise = t.rise
        val set = t.set
        return when {
            rise != null && (set == null || rise.isBefore(set)) -> NextSunEvent(rise, true)
            set != null -> NextSunEvent(set, false)
            else -> null
        }
    }

    /** The next full or new moon after [from], in [from]'s zone. */
    fun nextMoonPhase(from: ZonedDateTime, phase: MoonPhase.Phase): ZonedDateTime =
        MoonPhase.compute().on(from).phase(phase).execute().time.withZoneSameInstant(from.zone)

    /** The next [count] new moons, first quarters, full moons and last quarters after [from], in order. */
    fun nextMoonPhases(from: ZonedDateTime, count: Int): List<PhaseEvent> {
        val main = listOf(MoonPhase.Phase.NEW_MOON, MoonPhase.Phase.FIRST_QUARTER, MoonPhase.Phase.FULL_MOON, MoonPhase.Phase.LAST_QUARTER)
        val out = mutableListOf<PhaseEvent>()
        var at = from
        while (out.size < count) {
            val next = main.map { it to MoonPhase.compute().on(at).phase(it).execute() }.minBy { it.second.time }
            val t = next.second.time.withZoneSameInstant(from.zone)
            out += PhaseEvent(next.first, t, next.second.distance, next.second.isSuperMoon)
            at = t.plusHours(1)
        }
        return out
    }

    /**
     * The sun's apparent ecliptic longitude in degrees (Meeus, Astronomical Algorithms, ch. 25):
     * good to about 0.01°, so solstices and equinoxes come out within a few minutes.
     */
    internal fun apparentLongitude(at: Instant): Double {
        val t = (at.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0) / 36525.0
        val l0 = 280.46646 + 36000.76983 * t + 0.0003032 * t * t
        val m = Math.toRadians(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val c = (1.914602 - 0.004817 * t) * sin(m) + (0.019993 - 0.000101 * t) * sin(2 * m) + 0.000289 * sin(3 * m)
        val omega = Math.toRadians(125.04 - 1934.136 * t)
        return ((l0 + c - 0.00569 - 0.00478 * sin(omega)) % 360 + 360) % 360
    }

    /** The solstice or equinox [quarter] (0 March … 3 December) of [year]: when the longitude reaches quarter × 90°. */
    fun season(year: Int, quarter: Int, zone: ZoneId): Season {
        val target = quarter * 90.0
        // It always falls within a few days of the 21st of March, June, September or December.
        var lo = LocalDate.of(year, 3 + quarter * 3, 21).atStartOfDay(ZoneId.of("UTC")).toInstant().minus(Duration.ofDays(10))
        var hi = lo.plus(Duration.ofDays(20))
        repeat(40) {
            val mid = lo.plusMillis(Duration.between(lo, hi).toMillis() / 2)
            if (((apparentLongitude(mid) - target + 540) % 360) - 180 < 0) lo = mid else hi = mid
        }
        return Season(quarter, hi.atZone(zone))
    }

    /** The next solstice or equinox after [from]. */
    fun nextSeason(from: ZonedDateTime): Season =
        (from.year..from.year + 1).flatMap { y -> (0..3).map { season(y, it, from.zone) } }.first { it.at.isAfter(from) }

    /** Every day of [year]: the chart's spans, the longest and shortest day, the earliest and latest sunrise and sunset. */
    fun year(year: Int, zone: ZoneId, lat: Double, lon: Double): SunYear {
        // An event with how long after its day's midnight it came, so a sunset after midnight counts as late.
        class Timed(val at: ZonedDateTime, val sinceMidnight: Duration)
        val days = mutableListOf<DaySpan>()
        val lengths = mutableListOf<Pair<LocalDate, Duration>>()
        val rises = mutableListOf<Timed>()
        val sets = mutableListOf<Timed>()
        val up = mutableListOf<Boolean>()
        val down = mutableListOf<Boolean>()
        var date = LocalDate.of(year, 1, 1)
        while (date.year == year) {
            val start = date.atStartOfDay(zone)
            fun hours(z: ZonedDateTime) = Duration.between(start, z).toMinutes() / 60.0
            val (sun, t) = crossing(date, zone, lat, lon, SunTimes.Twilight.VISUAL)
            val civil = crossing(date, zone, lat, lon, SunTimes.Twilight.CIVIL).first
            val nautical = crossing(date, zone, lat, lon, SunTimes.Twilight.NAUTICAL).first
            val astronomical = crossing(date, zone, lat, lon, SunTimes.Twilight.ASTRONOMICAL).first
            up += t.isAlwaysUp
            down += t.isAlwaysDown
            // A sunset that only comes after midnight still belongs to this day.
            val set = sun.down?.takeIf { sun.up == null || it.isAfter(sun.up) }
                ?: sun.up?.let { SunTimes.compute().on(it).timezone(zone).at(lat, lon).limit(Duration.ofHours(24)).execute().set }
            val length = when {
                t.isAlwaysUp -> Duration.ofHours(24)
                sun.up != null && set != null -> Duration.between(sun.up, set)
                else -> Duration.ZERO
            }
            days += when {
                t.isAlwaysUp -> DaySpan(date, 0.0, 24.0, 0.0, 24.0, alwaysUp = true, length = length)
                t.isAlwaysDown -> DaySpan(date, 12.0, 12.0, civil.up?.let(::hours) ?: 12.0, civil.down?.let(::hours) ?: 12.0, civil = civil, nautical = nautical, astronomical = astronomical, alwaysDown = true)
                else -> DaySpan(date, sun.up?.let(::hours) ?: 0.0, set?.let(::hours) ?: 24.0, civil.up?.let(::hours) ?: 0.0, civil.down?.let(::hours) ?: 24.0, Crossing(sun.up, set), civil, nautical, astronomical, length = length)
            }
            if (sun.up != null && set != null) {
                lengths += date to Duration.between(sun.up, set)
                rises += Timed(sun.up, Duration.between(start, sun.up))
                sets += Timed(set, Duration.between(start, set))
            }
            date = date.plusDays(1)
        }
        val midnightSun = spell(year, up)
        val polarNight = spell(year, down)
        return SunYear(
            year = year,
            days = days,
            longest = lengths.maxByOrNull { it.second }.takeIf { midnightSun == null },
            shortest = lengths.minByOrNull { it.second }.takeIf { polarNight == null },
            earliestRise = rises.minByOrNull { it.sinceMidnight }?.at,
            latestRise = rises.maxByOrNull { it.sinceMidnight }?.at,
            earliestSet = sets.minByOrNull { it.sinceMidnight }?.at,
            latestSet = sets.maxByOrNull { it.sinceMidnight }?.at,
            midnightSun = midnightSun,
            polarNight = polarNight,
            seasons = (0..3).map { season(year, it, zone) },
        )
    }

    /** The days flagged in [on] as one spell; one that runs over New Year is joined into a single spell. */
    private fun spell(year: Int, on: List<Boolean>): Spell? {
        val days = on.count { it }
        if (days == 0) return null
        val first = LocalDate.of(year, 1, 1)
        if (days == on.size) return Spell(first, first.plusDays(on.size - 1L), days)
        val (from, to) = if (on.first() && on.last()) on.lastIndexOf(false) + 1 to on.indexOf(false) - 1 else on.indexOf(true) to on.lastIndexOf(true)
        return Spell(first.plusDays(from.toLong()), first.plusDays(to.toLong()), days)
    }

    /** The sun's apparent height in degrees (negative: below the horizon). */
    fun altitude(at: ZonedDateTime, lat: Double, lon: Double): Double =
        SunPosition.compute().on(at).at(lat, lon).execute().altitude

    fun moon(at: ZonedDateTime): Moon {
        val m = MoonIllumination.compute().on(at).execute()
        // The phase runs from -180 (new, waxing) through 0 (full) to 180 (new again).
        return Moon(m.fraction, m.closestPhase, m.phase < 0)
    }
}
