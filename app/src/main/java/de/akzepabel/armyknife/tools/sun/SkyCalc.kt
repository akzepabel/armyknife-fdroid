package de.akzepabel.armyknife.tools.sun

import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.ApsisKind
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Direction
import io.github.cosinekitty.astronomy.EquatorEpoch
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.Visibility
import io.github.cosinekitty.astronomy.constellation
import io.github.cosinekitty.astronomy.equator
import io.github.cosinekitty.astronomy.geoVector
import io.github.cosinekitty.astronomy.helioDistance
import io.github.cosinekitty.astronomy.horizon
import io.github.cosinekitty.astronomy.illumination
import io.github.cosinekitty.astronomy.libration
import io.github.cosinekitty.astronomy.nextLunarApsis
import io.github.cosinekitty.astronomy.searchLunarApsis
import io.github.cosinekitty.astronomy.searchMoonPhase
import io.github.cosinekitty.astronomy.nextPlanetApsis
import io.github.cosinekitty.astronomy.searchHourAngle
import io.github.cosinekitty.astronomy.searchMaxElongation
import io.github.cosinekitty.astronomy.searchPlanetApsis
import io.github.cosinekitty.astronomy.searchRelativeLongitude
import io.github.cosinekitty.astronomy.searchRiseSet
import io.github.cosinekitty.astronomy.searchTransit
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** The five planets you can see without a telescope, in the order of [names]. */
internal enum class SkyPlanet(val body: Body) { MERCURY(Body.Mercury), VENUS(Body.Venus), MARS(Body.Mars), JUPITER(Body.Jupiter), SATURN(Body.Saturn) }

internal data class TimeSpan(val from: Instant, val to: Instant) {
    val length: Duration get() = Duration.between(from, to)
}

/** A rise, a set or the highest point, with its height and direction in degrees. */
internal data class SkyMoment(val at: Instant, val altitude: Double, val azimuth: Double)

/** One planet through one night. [dark] are the spans it is up with the sun below −6°. */
internal data class PlanetNight(
    val planet: SkyPlanet,
    val magnitude: Double,
    /** The IAU constellation name, Latin in every language. */
    val constellation: String,
    val elongation: Double,
    val up: List<TimeSpan>,
    val dark: List<TimeSpan>,
    /** Its highest point while the sky is dark; null if it isn't up then. */
    val best: SkyMoment?,
    val rise: SkyMoment?,
    val highest: SkyMoment?,
    val set: SkyMoment?,
) {
    /** Counted as in the dark sky from 5° up: lower than that, haze and the horizon hide it. */
    val visible: Boolean get() = best != null && best.altitude >= SkyCalc.MIN_ALTITUDE
}

/**
 * The moon through one night, told as [PlanetNight] tells a planet: its rise, highest point and set,
 * how bright it is and where among the stars, plus its distance, its age since new moon, and when
 * it is next nearest to and farthest from Earth.
 */
internal data class MoonNight(
    val rise: SkyMoment?,
    val highest: SkyMoment?,
    val set: SkyMoment?,
    val magnitude: Double,
    /** The IAU constellation name, Latin in every language. */
    val constellation: String,
    val distanceKm: Double,
    val ageDays: Double,
    val nearest: Pair<Instant, Double>,
    val farthest: Pair<Instant, Double>,
)

internal enum class NightKind {
    /** There is a time with a dark sky and no moon. */
    MOONLESS,
    /** Dark, but the moon is up the whole time. */
    MOON_ALL_NIGHT,
    /** The sun goes down but never reaches −18°. */
    NO_FULL_DARK,
    /** The sun doesn't set. */
    NO_NIGHT,
}

/** One night at one place, from a little before sunset to a little after sunrise. */
internal data class SkyNight(
    val date: LocalDate,
    val start: Instant,
    val end: Instant,
    val kind: NightKind,
    /** The sky below the horizon, −6°, −12° and −18°, in that order. */
    val below: List<List<TimeSpan>>,
    val moonUp: List<TimeSpan>,
    val moonRise: Instant?,
    val moonSet: Instant?,
    val moonless: List<TimeSpan>,
    /** The sun's lowest point: how far below (negative) and when. */
    val lowest: SkyMoment,
    val planets: List<PlanetNight>,
    val moon: MoonNight,
) {
    /** Dark without a moon, or, where that doesn't happen, the darkest the sky gets. */
    val heroSpan: TimeSpan?
        get() = when (kind) {
            NightKind.MOONLESS -> moonless.maxByOrNull { it.length }
            NightKind.MOON_ALL_NIGHT -> below[3].maxByOrNull { it.length }
            NightKind.NO_FULL_DARK -> below[2].firstOrNull() ?: below[1].firstOrNull() ?: below[0].firstOrNull()
            NightKind.NO_NIGHT -> null
        }
}

/** What the clock and the sun disagree by on a day, and how far away the sun is. */
internal data class SunClock(
    /** Minutes the sun is ahead of a mean clock (positive: solar noon comes earlier). */
    val equationOfTime: Double,
    /** Minutes solar noon comes later than 12:00 because of where the place lies in its time zone. */
    val place: Double,
    /** Minutes summer time moves solar noon later. */
    val summer: Double,
    val distanceKm: Double,
    val lightSeconds: Double,
    /** The zone's standard offset from UTC in minutes, without summer time. */
    val standardMinutes: Double = 0.0,
) {
    /** Minutes after 12:00 on the clock that solar noon comes; negative before. */
    val noonOffset: Double get() = place + summer - equationOfTime
}

/** One day's sun on the analemma: where it is at 12:00 standard time. */
internal data class AnalemmaPoint(val date: LocalDate, val altitude: Double, val azimuth: Double)

/** The year's clock extremes, Earth's nearest and farthest, and the analemma. */
internal data class YearSky(
    val ahead: Pair<LocalDate, Double>,
    val behind: Pair<LocalDate, Double>,
    val perihelion: Pair<Instant, Double>?,
    val aphelion: Pair<Instant, Double>?,
    val analemma: List<AnalemmaPoint>,
)

internal sealed interface SkyHappening {
    val at: Instant

    /** Two bodies close together at [at], both at least 5° up in a dark sky; [moon] true when the first is the moon. */
    data class Meeting(override val at: Instant, val moon: Boolean, val first: SkyPlanet?, val second: SkyPlanet, val separation: Double, val altitude: Double, val azimuth: Double) : SkyHappening

    /** A planet opposite the sun; [at] is when it stands highest that night. */
    data class Opposition(override val at: Instant, val planet: SkyPlanet, val magnitude: Double, val constellation: String, val altitude: Double) : SkyHappening

    /** Mercury or Venus at its farthest from the sun; [at] is civil dawn or dusk that day and the height is then. */
    data class Elongation(override val at: Instant, val planet: SkyPlanet, val degrees: Double, val morning: Boolean, val altitude: Double, val azimuth: Double) : SkyHappening

    data class EarthDistance(override val at: Instant, val nearest: Boolean, val km: Double) : SkyHappening

    /** Mercury or Venus crossing the sun, while the sun is up here at some point of it. */
    data class Transit(override val at: Instant, val planet: SkyPlanet, val from: Instant, val to: Instant, val lowest: Double, val highest: Double) : SkyHappening
}

/** Planets, the night, the sun against the clock and what's coming up: Astronomy Engine (MIT), offline. */
internal object SkyCalc {
    const val MIN_ALTITUDE = 5.0
    /** The sun's height at sunset as commons-suncalc gives it, which doesn't bend the light below the horizon. */
    const val SUNSET_ALTITUDE = -0.833
    private const val MOON_LIMIT = 3.0
    private const val PLANET_LIMIT = 2.0
    private const val KM_PER_AU = 149_597_870.7
    private const val LIGHT_SECONDS_PER_AU = 499.004784
    private val GEOCENTRE = Observer(0.0, 0.0, 0.0)

    private fun Instant.astro() = Time.fromMillisecondsSince1970(toEpochMilli())
    private fun Time.instant() = Instant.ofEpochMilli(toMillisecondsSince1970())

    private fun position(body: Body, at: Time, observer: Observer, refraction: Refraction = Refraction.Normal): SkyMoment {
        val e = equator(body, at, observer, EquatorEpoch.OfDate, Aberration.Corrected)
        val h = horizon(at, observer, e.ra, e.dec, refraction)
        return SkyMoment(at.instant(), h.altitude, h.azimuth)
    }

    /** The spans where [values], sampled from [start] every [stepMs], meet [test], with the edges interpolated to the threshold. */
    private fun spans(values: DoubleArray, start: Instant, stepMs: Long, threshold: Double, above: Boolean): List<TimeSpan> {
        fun on(v: Double) = if (above) v > threshold else v < threshold
        fun edge(i: Int): Instant {
            val a = values[i - 1]
            val b = values[i]
            return start.plusMillis(((i - 1 + (threshold - a) / (b - a)) * stepMs).toLong())
        }
        val out = mutableListOf<TimeSpan>()
        var from: Instant? = if (on(values[0])) start else null
        for (i in 1 until values.size) {
            val was = on(values[i - 1])
            val now = on(values[i])
            if (now && !was) from = edge(i)
            if (!now && was) { out += TimeSpan(from!!, edge(i)); from = null }
        }
        from?.let { out += TimeSpan(it, start.plusMillis((values.size - 1) * stepMs)) }
        return out
    }

    /** The overlaps of two lists of spans. */
    internal fun intersect(a: List<TimeSpan>, b: List<TimeSpan>): List<TimeSpan> = a.flatMap { x ->
        b.mapNotNull { y ->
            val from = maxOf(x.from, y.from)
            val to = minOf(x.to, y.to)
            if (from < to) TimeSpan(from, to) else null
        }
    }

    /** [within] with the times in [gaps] taken out. */
    internal fun subtract(within: List<TimeSpan>, gaps: List<TimeSpan>): List<TimeSpan> = within.flatMap { span ->
        val out = mutableListOf<TimeSpan>()
        var from = span.from
        gaps.sortedBy { it.from }.forEach { g ->
            if (g.to > from && g.from < span.to) {
                if (g.from > from) out += TimeSpan(from, g.from)
                from = maxOf(from, g.to)
            }
        }
        if (from < span.to) out += TimeSpan(from, span.to)
        out
    }

    private fun elongation(body: Body, at: Time): Double {
        val a = geoVector(body, at, Aberration.Corrected)
        val s = geoVector(Body.Sun, at, Aberration.Corrected)
        val dot = a.x * s.x + a.y * s.y + a.z * s.z
        return Math.toDegrees(acos((dot / sqrt((a.x * a.x + a.y * a.y + a.z * a.z) * (s.x * s.x + s.y * s.y + s.z * s.z))).coerceIn(-1.0, 1.0)))
    }

    /**
     * The last rise of [body] before [t], for a body already up then. Searching forward from a fixed time
     * back and taking the first rise found can land on the day before's (the moon rises about 50 min later
     * each day): the Moon card once showed yesterday's rise and set while the chart showed tonight's.
     */
    internal fun lastRiseBefore(body: Body, observer: Observer, t: Instant): Time? {
        var rise = searchRiseSet(body, observer, Direction.Rise, t.minus(Duration.ofHours(30)).astro(), 1.3)
        while (rise != null) {
            val later = searchRiseSet(body, observer, Direction.Rise, rise.addDays(1.0 / 1440), 1.3)
            if (later == null || later.instant() >= t) break
            rise = later
        }
        return rise?.takeIf { it.instant() < t }
    }

    /** The night that starts on the evening of [date]. */
    fun night(date: LocalDate, place: SunPlace): SkyNight {
        val observer = Observer(place.lat, place.lon, 0.0)
        val noon = date.atTime(LocalTime.NOON).atZone(place.zone).toInstant()
        val nextNoon = date.plusDays(1).atTime(LocalTime.NOON).atZone(place.zone).toInstant()
        val sunset = searchRiseSet(Body.Sun, observer, Direction.Set, noon.astro(), 1.0)?.instant()?.takeIf { it < nextNoon }
        val sunrise = sunset?.let { searchRiseSet(Body.Sun, observer, Direction.Rise, it.astro(), 1.0)?.instant() }?.takeIf { it < nextNoon }
        // Whole hours from an hour before sunset to an hour after sunrise; noon to noon where there's no sunset.
        val start = (sunset?.minus(Duration.ofHours(1))?.truncatedTo(ChronoUnit.HOURS) ?: noon).coerceAtLeast(noon)
        val end = (sunrise?.plus(Duration.ofHours(2))?.truncatedTo(ChronoUnit.HOURS) ?: nextNoon).coerceAtMost(nextNoon)
        val stepMs = 5 * 60_000L
        val count = (Duration.between(start, end).toMillis() / stepMs).toInt() + 1
        val times = List(count) { start.plusMillis(it * stepMs).astro() }
        // Twilights are defined without the air's bending of the light, so the sun's height is too; −0.833° is sunset by that measure.
        val sun = DoubleArray(count) { position(Body.Sun, times[it], observer, Refraction.None).altitude }
        val below = listOf(-0.833, -6.0, -12.0, -18.0).map { spans(sun, start, stepMs, it, above = false) }
        val lowestIndex = sun.indices.minByOrNull { sun[it] }!!
        val lowest = position(Body.Sun, times[lowestIndex], observer, Refraction.None)

        // The moon from its real rise and set, so the dark time ends when the Moon card says it rises.
        fun moonUpAt(t: Instant) = position(Body.Moon, t.astro(), observer).altitude > -0.27
        val moonEvents = mutableListOf<TimeSpan>()
        var cursor = start
        var up = moonUpAt(start)
        var from: Instant? = if (up) start else null
        while (cursor < end) {
            val days = Duration.between(cursor, end).toMinutes() / 1440.0
            val next = searchRiseSet(Body.Moon, observer, if (up) Direction.Set else Direction.Rise, cursor.astro(), days)?.instant() ?: break
            if (up) { moonEvents += TimeSpan(from!!, next); from = null } else from = next
            up = !up
            cursor = next.plusSeconds(60)
        }
        from?.let { moonEvents += TimeSpan(it, end) }
        val moonRise = (if (moonUpAt(start)) lastRiseBefore(Body.Moon, observer, start) else searchRiseSet(Body.Moon, observer, Direction.Rise, start.astro(), 1.3))?.instant()
        val moonSet = moonRise?.let { searchRiseSet(Body.Moon, observer, Direction.Set, it.astro(), 1.3)?.instant() }
        val moonless = subtract(below[3], moonEvents).filter { it.length >= Duration.ofMinutes(1) }
        val kind = when {
            moonless.isNotEmpty() -> NightKind.MOONLESS
            below[3].isNotEmpty() -> NightKind.MOON_ALL_NIGHT
            below[0].isNotEmpty() -> NightKind.NO_FULL_DARK
            else -> NightKind.NO_NIGHT
        }

        val planets = SkyPlanet.entries.map { p ->
            val alt = DoubleArray(count) { position(p.body, times[it], observer).altitude }
            val upSpans = spans(alt, start, stepMs, 0.0, above = true)
            val bestIndex = alt.indices.filter { sun[it] < -6 && alt[it] > 0 }.maxByOrNull { alt[it] }
            val mid = times[bestIndex ?: (count / 2)]
            val eq = equator(p.body, mid, GEOCENTRE, EquatorEpoch.J2000, Aberration.Corrected)
            var rise = if (alt[0] > 0) lastRiseBefore(p.body, observer, start) else searchRiseSet(p.body, observer, Direction.Rise, start.astro(), 1.2)
            var set = rise?.let { searchRiseSet(p.body, observer, Direction.Set, it, 1.2) }
            // Gone before the sun sets: this night's is its next time up.
            if (sunset != null && set != null && set.instant() < sunset) {
                rise = searchRiseSet(p.body, observer, Direction.Rise, set, 1.2)
                set = rise?.let { searchRiseSet(p.body, observer, Direction.Set, it, 1.2) }
            }
            val high = rise?.let { searchHourAngle(p.body, observer, 0.0, it, 1) }
            PlanetNight(
                planet = p,
                magnitude = illumination(p.body, mid).mag,
                constellation = constellation(eq.ra, eq.dec).name,
                elongation = elongation(p.body, mid),
                up = upSpans,
                dark = intersect(upSpans, below[1]),
                best = bestIndex?.let { position(p.body, times[it], observer) },
                rise = rise?.let { position(p.body, it, observer) },
                highest = high?.let { position(p.body, it.time, observer) },
                set = set?.let { position(p.body, it, observer) },
            )
        }
        return SkyNight(date, start, end, kind, below, moonEvents, moonRise, moonSet, moonless, lowest, planets, moonNight(start.plus(Duration.ofHours(1)), moonRise, moonSet, observer))
    }

    /** The moon at [at] (the Moon card's moment) with the night's [rise] and [set]. */
    private fun moonNight(at: Instant, rise: Instant?, set: Instant?, observer: Observer): MoonNight {
        val t = at.astro()
        val eq = equator(Body.Moon, t, GEOCENTRE, EquatorEpoch.J2000, Aberration.Corrected)
        val high = searchHourAngle(Body.Moon, observer, 0.0, (rise ?: at.minus(Duration.ofHours(12))).astro(), 1)
        // the last new moon before now: the first after a month ago, then any later one still before
        var newMoon = searchMoonPhase(0.0, t.addDays(-30.0), 30.0)
        while (newMoon != null) {
            val later = searchMoonPhase(0.0, newMoon.addDays(1.0), 30.0) ?: break
            if (later.ut > t.ut) break
            newMoon = later
        }
        var apsis = searchLunarApsis(t)
        val apsides = mutableMapOf<ApsisKind, Pair<Instant, Double>>()
        while (apsides.size < 2) {
            apsides.putIfAbsent(apsis.kind, apsis.time.instant() to apsis.distanceKm)
            apsis = nextLunarApsis(apsis)
        }
        return MoonNight(
            rise = rise?.let { position(Body.Moon, it.astro(), observer) },
            highest = position(Body.Moon, high.time, observer),
            set = set?.let { position(Body.Moon, it.astro(), observer) },
            magnitude = illumination(Body.Moon, t).mag,
            constellation = constellation(eq.ra, eq.dec).name,
            distanceKm = libration(t).distanceKm,
            ageDays = newMoon?.let { t.ut - it.ut } ?: 0.0,
            nearest = apsides.getValue(ApsisKind.Pericenter),
            farthest = apsides.getValue(ApsisKind.Apocenter),
        )
    }

    /** The equation of time in minutes (Meeus, Astronomical Algorithms, ch. 28): positive when the sun is ahead of a mean clock. */
    fun equationOfTime(at: Instant): Double {
        val t = at.astro()
        val centuries = (at.toEpochMilli() / 86_400_000.0 + 2440587.5 - 2451545.0) / 36525.0
        val l0 = 280.46646 + 36000.76983 * centuries + 0.0003032 * centuries * centuries
        val ra = equator(Body.Sun, t, GEOCENTRE, EquatorEpoch.OfDate, Aberration.Corrected).ra * 15
        val nutationCorrection = t.nutationPsi() / 3600 * cos(Math.toRadians(23.44))
        var e = (l0 - 0.0057183 - ra + nutationCorrection) % 360
        if (e > 180) e -= 360
        if (e < -180) e += 360
        return e * 4
    }

    fun clock(date: LocalDate, place: SunPlace): SunClock {
        val noon = date.atTime(LocalTime.NOON).atZone(place.zone).toInstant()
        val rules = place.zone.rules
        val standard = rules.getStandardOffset(noon).totalSeconds / 60.0
        val au = helioDistance(Body.Earth, noon.astro())
        return SunClock(
            equationOfTime = equationOfTime(noon),
            place = standard - place.lon * 4,
            summer = rules.getDaylightSavings(noon).toMinutes().toDouble(),
            distanceKm = au * KM_PER_AU,
            lightSeconds = au * LIGHT_SECONDS_PER_AU,
            standardMinutes = standard,
        )
    }

    fun year(year: Int, place: SunPlace): YearSky {
        val days = generateSequence(LocalDate.of(year, 1, 1)) { it.plusDays(1) }.takeWhile { it.year == year }.toList()
        val clock = days.map { it to equationOfTime(it.atTime(LocalTime.NOON).atOffset(ZoneOffset.UTC).toInstant()) }
        val analemma = days.map { d ->
            val offset = place.zone.rules.getStandardOffset(d.atStartOfDay(place.zone).toInstant())
            val at = d.atTime(LocalTime.NOON).atOffset(offset).toInstant().atZone(place.zone)
            val p = SunCalc.sunPosition(at, place.lat, place.lon)
            AnalemmaPoint(d, p.altitude, p.azimuth)
        }
        var near: Pair<Instant, Double>? = null
        var far: Pair<Instant, Double>? = null
        val zoneStart = LocalDate.of(year, 1, 1).atStartOfDay(place.zone).toInstant()
        var apsis = searchPlanetApsis(Body.Earth, zoneStart.astro())
        while (apsis.time.instant().atZone(place.zone).year == year) {
            val value = apsis.time.instant() to apsis.distanceKm
            if (apsis.kind == ApsisKind.Pericenter) near = value else far = value
            apsis = nextPlanetApsis(Body.Earth, apsis)
        }
        return YearSky(clock.maxByOrNull { it.second }!!, clock.minByOrNull { it.second }!!, near, far, analemma)
    }

    private data class Pair3(val a: Body, val first: SkyPlanet?, val second: SkyPlanet, val limit: Double, val margin: Double)

    private fun separation(a: Body, b: Body, at: Time, observer: Observer): Double {
        val x = equator(a, at, observer, EquatorEpoch.OfDate, Aberration.Corrected)
        val y = equator(b, at, observer, EquatorEpoch.OfDate, Aberration.Corrected)
        return angle(x.ra, x.dec, y.ra, y.dec)
    }

    private fun angle(ra1: Double, dec1: Double, ra2: Double, dec2: Double): Double {
        val r1 = Math.toRadians(ra1 * 15)
        val r2 = Math.toRadians(ra2 * 15)
        val d1 = Math.toRadians(dec1)
        val d2 = Math.toRadians(dec2)
        return Math.toDegrees(acos((sin(d1) * sin(d2) + cos(d1) * cos(d2) * cos(r1 - r2)).coerceIn(-1.0, 1.0)))
    }

    private fun meetings(place: SunPlace, from: LocalDate, until: LocalDate): List<SkyHappening.Meeting> {
        val observer = Observer(place.lat, place.lon, 0.0)
        val pairs = buildList {
            // The moon moves up to 15° a day, the planets far less: a wider first look for the moon.
            SkyPlanet.entries.forEach { add(Pair3(Body.Moon, null, it, MOON_LIMIT, 10.0)) }
            SkyPlanet.entries.forEachIndexed { i, a -> SkyPlanet.entries.drop(i + 1).forEach { b -> add(Pair3(a.body, a, b, PLANET_LIMIT, 1.5)) } }
        }
        val closest = mutableMapOf<Pair3, MutableList<SkyHappening.Meeting>>()
        var date = from
        while (date < until) {
            val midnight = date.plusDays(1).atStartOfDay(place.zone).toInstant().astro()
            val rough = (listOf(Body.Moon) + SkyPlanet.entries.map { it.body }).associateWith { equator(it, midnight, GEOCENTRE, EquatorEpoch.OfDate, Aberration.Corrected) }
            val near = pairs.filter { p -> val x = rough[p.a]!!; val y = rough[p.second.body]!!; angle(x.ra, x.dec, y.ra, y.dec) <= p.limit + p.margin }
            if (near.isNotEmpty()) {
                val noon = date.atTime(LocalTime.NOON).atZone(place.zone).toInstant()
                val dark = (0..95).map { noon.plusSeconds(it * 900L).astro() }.filter { position(Body.Sun, it, observer, Refraction.None).altitude < -6 }
                near.forEach { p ->
                    var best: SkyHappening.Meeting? = null
                    dark.forEach { t ->
                        val a = position(p.a, t, observer)
                        val b = position(p.second.body, t, observer)
                        if (a.altitude >= MIN_ALTITUDE && b.altitude >= MIN_ALTITUDE) {
                            val s = separation(p.a, p.second.body, t, observer)
                            if (s <= p.limit && (best == null || s < best!!.separation)) {
                                best = SkyHappening.Meeting(t.instant(), p.first == null, p.first, p.second, s, b.altitude, b.azimuth)
                            }
                        }
                    }
                    best?.let { closest.getOrPut(p) { mutableListOf() } += it }
                }
            }
            date = date.plusDays(1)
        }
        // One approach, one row: the closest night of a run of nights.
        return closest.values.flatMap { nights ->
            val runs = mutableListOf<MutableList<SkyHappening.Meeting>>()
            nights.forEach { m ->
                val run = runs.lastOrNull()
                if (run != null && Duration.between(run.last().at, m.at).toDays() <= 4) run += m else runs += mutableListOf(m)
            }
            runs.map { run -> run.minByOrNull { it.separation }!! }
        }
    }

    private fun civilTwilight(date: LocalDate, place: SunPlace, morning: Boolean): Instant? {
        val day = SunCalc.day(date, place.zone, place.lat, place.lon)
        return (if (morning) day.civil.up else day.civil.down)?.toInstant()
    }

    /** What's coming up for about [months] months from [from], in date order, then the next transits that can be seen here. */
    fun happenings(place: SunPlace, from: Instant, months: Long = 14): List<SkyHappening> {
        val observer = Observer(place.lat, place.lon, 0.0)
        val fromDate = from.atZone(place.zone).toLocalDate()
        val untilDate = fromDate.plusMonths(months)
        val until = untilDate.atStartOfDay(place.zone).toInstant()
        val out = mutableListOf<SkyHappening>()
        out += meetings(place, fromDate, untilDate)
        // Oppositions: the highest point nearest to it stands for that night.
        listOf(SkyPlanet.MARS, SkyPlanet.JUPITER, SkyPlanet.SATURN).forEach { p ->
            var t = searchRelativeLongitude(p.body, 0.0, from.astro())
            while (t.instant() < until) {
                val high = searchHourAngle(p.body, observer, 0.0, t.addDays(-0.6), 1)
                val eq = equator(p.body, t, GEOCENTRE, EquatorEpoch.J2000, Aberration.Corrected)
                val top = position(p.body, high.time, observer)
                if (top.altitude >= MIN_ALTITUDE) out += SkyHappening.Opposition(high.time.instant(), p, illumination(p.body, t).mag, constellation(eq.ra, eq.dec).name, top.altitude)
                t = searchRelativeLongitude(p.body, 0.0, t.addDays(30.0))
            }
        }
        listOf(SkyPlanet.MERCURY, SkyPlanet.VENUS).forEach { p ->
            var e = searchMaxElongation(p.body, from.astro())
            while (e.time.instant() < until) {
                val morning = e.visibility == Visibility.Morning
                val date = e.time.instant().atZone(place.zone).toLocalDate()
                civilTwilight(date, place, morning)?.let { twilight ->
                    val q = position(p.body, twilight.astro(), observer)
                    out += SkyHappening.Elongation(twilight, p, e.elongation, morning, q.altitude, q.azimuth)
                }
                e = searchMaxElongation(p.body, e.time.addDays(10.0))
            }
        }
        var apsis = searchPlanetApsis(Body.Earth, from.astro())
        while (apsis.time.instant() < until) {
            out += SkyHappening.EarthDistance(apsis.time.instant(), apsis.kind == ApsisKind.Pericenter, apsis.distanceKm)
            apsis = nextPlanetApsis(Body.Earth, apsis)
        }
        listOf(SkyPlanet.MERCURY, SkyPlanet.VENUS).forEach { p ->
            val transit = searchTransit(p.body, from.astro())
            val minutes = Duration.between(transit.start.instant(), transit.finish.instant()).toMinutes().toInt()
            val heights = (0..minutes step 5).map { position(Body.Sun, transit.start.addDays(it / 1440.0), observer).altitude }
            if (heights.max() > 0) {
                out += SkyHappening.Transit(transit.peak.instant(), p, transit.start.instant(), transit.finish.instant(), heights.min().coerceAtLeast(0.0), heights.max())
            }
        }
        return out.sortedBy { it.at }
    }

    /**
     * Where the sun is through a day, minute by minute, for the sun path dial.
     * [times] are epoch milliseconds, [altitude] and [azimuth] in degrees.
     */
    class SunDayPath(val times: LongArray, val altitude: DoubleArray, val azimuth: DoubleArray)

    fun sunDayPath(date: LocalDate, place: SunPlace): SunDayPath {
        val start = date.atStartOfDay(place.zone)
        val minutes = Duration.between(start, date.plusDays(1).atStartOfDay(place.zone)).toMinutes().toInt()
        val times = LongArray(minutes + 1) { start.toInstant().toEpochMilli() + it * 60_000L }
        val altitude = DoubleArray(minutes + 1)
        val azimuth = DoubleArray(minutes + 1)
        for (i in 0..minutes) {
            val p = SunCalc.sunPosition(start.plusMinutes(i.toLong()), place.lat, place.lon)
            altitude[i] = p.altitude
            azimuth[i] = p.azimuth
        }
        return SunDayPath(times, altitude, azimuth)
    }

    /** For chart ticks: the whole local hours in the span divisible by [every]. */
    fun ticks(start: Instant, end: Instant, zone: java.time.ZoneId, every: Int = 3): List<Pair<Instant, Int>> {
        val out = mutableListOf<Pair<Instant, Int>>()
        var t = start.atZone(zone).truncatedTo(ChronoUnit.HOURS)
        while (t.toInstant() <= end) {
            if (t.toInstant() >= start && t.hour % every == 0) out += t.toInstant() to t.hour
            t = t.plusHours(1)
        }
        return out
    }
}
