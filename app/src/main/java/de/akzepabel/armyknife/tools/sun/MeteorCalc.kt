package de.akzepabel.armyknife.tools.sun

import android.content.Context
import io.github.cosinekitty.astronomy.Aberration
import io.github.cosinekitty.astronomy.Body
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Refraction
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.geoVector
import io.github.cosinekitty.astronomy.horizon
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.MonthDay
import java.time.ZoneId
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One line of the IMO working list; see data/sun/README.md. [zhr] is as printed: "150", "80+" or "Var". */
internal data class MeteorShower(
    val code: String,
    val nameEn: String,
    val nameDe: String,
    val from: MonthDay,
    val to: MonthDay,
    /** The peak in the calendar's own year; other years come from [longitude]. */
    val calendarPeak: MonthDay,
    /** The sun's longitude at the peak, equinox 2000.0. */
    val longitude: Double,
    /** Whether the calendar's figures are fine enough to give the peak an hour rather than only a day. */
    val hourKnown: Boolean,
    val ra: Double,
    val dec: Double,
    val zhr: String,
) {
    val variable get() = zhr == "Var"
    /** For ordering; a variable shower has no figure and comes last. */
    val rate get() = zhr.trimEnd('+').toIntOrNull() ?: 0

    fun activeOn(day: MonthDay) = if (from <= to) day in from..to else day >= from || day <= to

    /** A night runs into the next day: it counts if the shower is active on either date. */
    fun activeInNight(date: LocalDate) = activeOn(MonthDay.from(date)) || activeOn(MonthDay.from(date.plusDays(1)))
}

/** A shower on one night here: the radiant at its highest in the dark, and the moon then ([moonLit] null when it's down). */
internal data class MeteorNight(val shower: MeteorShower, val peak: Instant, val night: LocalDate, val best: SkyMoment, val moonLit: Int?)

/** A shower active on the night asked about; [atPeak] when that night is the peak's. */
internal data class MeteorTonight(val night: MeteorNight, val atPeak: Boolean)

internal data class MeteorSky(val active: List<MeteorTonight>, val next: MeteorNight?)

internal object MeteorCalc {
    /** Same limits as the planets: 5° up, sun below civil twilight. */
    private const val DARK_SUN = -6.0
    /** A "big" shower for the Night card's next peak: ZHR from here up. */
    private const val BIG_RATE = 10
    /** Rows on the Night card. */
    private const val SHOWN = 3
    private const val DEGREES_PER_DAY = 360.0 / 365.2422
    private const val OBLIQUITY_J2000 = 23.4392911

    @Volatile private var cached: List<MeteorShower>? = null

    fun showers(context: Context): List<MeteorShower> = cached ?: synchronized(this) {
        cached ?: context.assets.open("sun/meteor_showers.tsv").bufferedReader().useLines(::parse).also { cached = it }
    }

    fun parse(lines: Sequence<String>): List<MeteorShower> = lines.filter { it.isNotBlank() }.map { line ->
        val f = line.split('\t')
        MeteorShower(
            f[0], f[1], f[2], MonthDay.parse("--" + f[3]), MonthDay.parse("--" + f[4]), MonthDay.parse("--" + f[5]),
            f[6].toDouble(), f[7] == "1", f[8].toDouble(), f[9].toDouble(), f[10],
        )
    }.toList()

    /** The sun's geocentric longitude on the mean ecliptic of J2000, which is what the calendar's λ⊙ are given for. */
    internal fun sunLongitude(at: Time): Double {
        val v = geoVector(Body.Sun, at, Aberration.Corrected)
        val e = Math.toRadians(OBLIQUITY_J2000)
        val longitude = Math.toDegrees(atan2(v.y * cos(e) + v.z * sin(e), v.x))
        return (longitude + 360) % 360
    }

    /** The first time from [from] on that the sun reaches [longitude]. */
    fun peakAfter(longitude: Double, from: Instant): Instant {
        val start = Time.fromMillisecondsSince1970(from.toEpochMilli())
        var t = start.addDays(((longitude - sunLongitude(start) + 360) % 360) / DEGREES_PER_DAY)
        repeat(4) {
            val off = ((longitude - sunLongitude(t) + 540) % 360) - 180
            t = t.addDays(off / DEGREES_PER_DAY)
        }
        return Instant.ofEpochMilli(t.toMillisecondsSince1970())
    }

    /** The night nearest to an instant, named by the date it begins on. */
    fun nightOf(at: Instant, zone: ZoneId): LocalDate = at.atZone(zone).minusHours(12).toLocalDate()

    /** The radiant at its highest with the sun down, at least 5° up; null when that doesn't happen on this night here. */
    private fun night(shower: MeteorShower, peak: Instant, date: LocalDate, place: SunPlace, darkTimes: List<Instant>): MeteorNight? {
        val observer = Observer(place.lat, place.lon, 0.0)
        var best: SkyMoment? = null
        for (at in darkTimes) {
            val h = horizon(Time.fromMillisecondsSince1970(at.toEpochMilli()), observer, shower.ra / 15, shower.dec, Refraction.Normal)
            if (h.altitude >= SkyCalc.MIN_ALTITUDE && (best == null || h.altitude > best.altitude)) best = SkyMoment(at, h.altitude, h.azimuth)
        }
        val top = best ?: return null
        val zoned = top.at.atZone(place.zone)
        val moonUp = SunCalc.moonPosition(zoned, place.lat, place.lon).altitude > 0
        return MeteorNight(shower, peak, date, top, if (moonUp) (SunCalc.moon(zoned).fraction * 100).roundToInt() else null)
    }

    /** Every 10 minutes from noon to noon that the sun is below the limit. */
    private fun darkTimes(date: LocalDate, place: SunPlace): List<Instant> {
        val start = date.atTime(LocalTime.NOON).atZone(place.zone)
        val minutes = Duration.between(start, date.plusDays(1).atTime(LocalTime.NOON).atZone(place.zone)).toMinutes()
        return (0..minutes step 10).map { start.plusMinutes(it) }
            .filter { SunCalc.altitude(it, place.lat, place.lon) < DARK_SUN }
            .map { it.toInstant() }
    }

    private fun atPeak(shower: MeteorShower, peak: Instant, place: SunPlace): MeteorNight? {
        val date = nightOf(peak, place.zone)
        return night(shower, peak, date, place, darkTimes(date, place))
    }

    /** Each shower's next peak within a year from [from] that can be seen here, in date order. */
    fun year(showers: List<MeteorShower>, place: SunPlace, from: LocalDate): List<MeteorNight> {
        val start = from.atStartOfDay(place.zone).toInstant()
        return showers.mapNotNull { atPeak(it, peakAfter(it.longitude, start), place) }.sortedBy { it.peak }
    }

    /** The biggest showers active on the night of [date] with the radiant up in the dark, then the next big peak after it. */
    fun sky(showers: List<MeteorShower>, place: SunPlace, date: LocalDate): MeteorSky {
        val dark = darkTimes(date, place)
        val halfYearBack = date.minusDays(182).atStartOfDay(place.zone).toInstant()
        val active = showers.filter { it.activeInNight(date) }
            .mapNotNull { night(it, peakAfter(it.longitude, halfYearBack), date, place, dark) }
            .sortedWith(compareByDescending<MeteorNight> { it.shower.rate }.thenBy { it.peak })
            .take(SHOWN)
            .map { MeteorTonight(it, nightOf(it.peak, place.zone) == date) }
        val listed = active.map { it.night.shower }
        val after = date.plusDays(1).atStartOfDay(place.zone).toInstant()
        val next = showers.filter { it.rate >= BIG_RATE && it !in listed }
            .map { it to peakAfter(it.longitude, after) }
            .sortedBy { it.second }
            .firstNotNullOfOrNull { (shower, peak) -> atPeak(shower, peak, place) }
        return MeteorSky(active, next)
    }
}
