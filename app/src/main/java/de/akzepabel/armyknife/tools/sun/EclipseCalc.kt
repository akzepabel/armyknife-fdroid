package de.akzepabel.armyknife.tools.sun

import io.github.cosinekitty.astronomy.EclipseKind
import io.github.cosinekitty.astronomy.GlobalSolarEclipseInfo
import io.github.cosinekitty.astronomy.LocalSolarEclipseInfo
import io.github.cosinekitty.astronomy.LunarEclipseInfo
import io.github.cosinekitty.astronomy.Observer
import io.github.cosinekitty.astronomy.Time
import io.github.cosinekitty.astronomy.globalSolarEclipsesAfter
import io.github.cosinekitty.astronomy.localSolarEclipsesAfter
import io.github.cosinekitty.astronomy.lunarEclipsesAfter
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.min
import kotlin.math.sqrt

internal enum class EclipseBody { SUN, MOON }
internal enum class EclipseType { PARTIAL, ANNULAR, TOTAL, HYBRID, PENUMBRAL }
internal enum class EclipseStage { PENUMBRAL_BEGIN, PARTIAL_BEGIN, TOTAL_BEGIN, PEAK, TOTAL_END, PARTIAL_END, PENUMBRAL_END }

/** One contact of an eclipse, and whether the sun or moon is above this place's horizon then. */
internal data class EclipseContact(val stage: EclipseStage, val at: Instant, val above: Boolean)

/** The sun or moon rising ([rises]) or setting at [at] while the eclipse is on. */
internal data class EclipseHorizon(val at: Instant, val rises: Boolean)

/** An eclipse that can be seen from the selected place, with its circumstances there. */
internal data class EclipseItem(
    val body: EclipseBody,
    val globalPeak: Instant,
    /** The kind at the worldwide greatest eclipse: a total one may be only partial here. */
    val globalType: EclipseType,
    /** Fraction of the disc obscured at the worldwide peak, where the library defines one. */
    val globalCoverage: Double? = null,
    /** Where the worldwide greatest eclipse is (solar only). */
    val globalLat: Double? = null,
    val globalLon: Double? = null,
    val localType: EclipseType,
    /** Fraction obscured at the local peak; absent when the peak is below the horizon. */
    val localCoverage: Double? = null,
    /** The local maximum, only when the sun or moon is up then. */
    val localPeak: Instant? = null,
    /** The visible moment closest to the maximum: what the list sorts and dates by. */
    val localVisibleAt: Instant,
    val peakAltitude: Double? = null,
    /** Every contact in time order, those below the horizon included. */
    val contacts: List<EclipseContact> = emptyList(),
    val horizon: EclipseHorizon? = null,
)

/** Astronomy Engine predicts the eclipses offline. Visibility means at least one eclipse phase is above the local horizon. */
internal object EclipseCalc {
    private fun Time.instant() = Instant.ofEpochMilli(toMillisecondsSince1970())
    private fun Instant.astro() = Time.fromMillisecondsSince1970(toEpochMilli())
    private fun EclipseKind.type() = when (this) {
        EclipseKind.Partial -> EclipseType.PARTIAL
        EclipseKind.Annular -> EclipseType.ANNULAR
        EclipseKind.Total -> EclipseType.TOTAL
        EclipseKind.Penumbral -> EclipseType.PENUMBRAL
    }

    // NASA GSFC's Five Millennium Catalog classifies these as hybrid. Astronomy Engine's global
    // search reports the kind at greatest eclipse, so it needs this distinction for the list.
    private val hybridDates = setOf(
        LocalDate.of(2005, 4, 8), LocalDate.of(2013, 11, 3), LocalDate.of(2023, 4, 20),
        LocalDate.of(2031, 11, 14), LocalDate.of(2049, 11, 25), LocalDate.of(2050, 5, 20),
        LocalDate.of(2067, 12, 6),
    )

    private fun GlobalSolarEclipseInfo.type(): EclipseType =
        if (peak.instant().atZone(ZoneOffset.UTC).toLocalDate() in hybridDates) EclipseType.HYBRID else kind.type()

    private fun altitude(body: EclipseBody, at: Instant, place: SunPlace): Double {
        val z = at.atZone(place.zone)
        return if (body == EclipseBody.SUN) SunCalc.sunPosition(z, place.lat, place.lon).altitude
        else SunCalc.moonPosition(z, place.lat, place.lon).altitude
    }

    /** Minute by minute from the first contact to the last: the moment the body crosses the horizon, if it does. */
    private fun horizon(body: EclipseBody, from: Instant, to: Instant, place: SunPlace): EclipseHorizon? {
        var up = altitude(body, from, place) > 0
        var at = from.plusSeconds(60)
        while (at <= to) {
            val now = altitude(body, at, place) > 0
            if (now != up) return EclipseHorizon(at, now)
            up = now
            at = at.plusSeconds(60)
        }
        return null
    }

    private fun solar(local: LocalSolarEclipseInfo, place: SunPlace): EclipseItem? {
        val start = local.partialBegin.time.instant()
        val end = local.partialEnd.time.instant()
        val peak = local.peak.time.instant()
        val steps = (Duration.between(start, end).toMinutes() / 2).toInt().coerceAtLeast(1)
        val visible = (0..steps).map { i -> start.plusMillis(Duration.between(start, end).toMillis() * i / steps) }
            .filter { altitude(EclipseBody.SUN, it, place) > 0.0 }
        if (visible.isEmpty()) return null
        val centralBegin = local.totalBegin?.time?.instant()
        val centralEnd = local.totalEnd?.time?.instant()
        val centralVisible = listOf(local.totalBegin, local.totalEnd).any { it != null && it.altitude > 0.0 } ||
            (centralBegin != null && centralEnd != null && visible.any { it >= centralBegin && it <= centralEnd })
        val localType = if (centralVisible) local.kind.type() else EclipseType.PARTIAL
        val peakUp = local.peak.altitude > 0.0
        val global = globalSolarEclipsesAfter(peak.minus(Duration.ofDays(1)).astro()).first()
        return EclipseItem(
            body = EclipseBody.SUN,
            globalPeak = global.peak.instant(),
            globalType = global.type(),
            globalCoverage = global.obscuration.takeIf { global.kind != EclipseKind.Partial && it.isFinite() },
            globalLat = global.latitude,
            globalLon = global.longitude,
            localType = localType,
            localCoverage = if (localType == EclipseType.TOTAL) 1.0 else local.obscuration.takeIf { peakUp && it.isFinite() },
            localPeak = peak.takeIf { peakUp },
            localVisibleAt = visible.minBy { abs(Duration.between(it, peak).toMillis()) },
            peakAltitude = local.peak.altitude.takeIf { peakUp },
            contacts = buildList {
                add(EclipseContact(EclipseStage.PARTIAL_BEGIN, start, local.partialBegin.altitude > 0))
                local.totalBegin?.let { add(EclipseContact(EclipseStage.TOTAL_BEGIN, it.time.instant(), it.altitude > 0)) }
                add(EclipseContact(EclipseStage.PEAK, peak, peakUp))
                local.totalEnd?.let { add(EclipseContact(EclipseStage.TOTAL_END, it.time.instant(), it.altitude > 0)) }
                add(EclipseContact(EclipseStage.PARTIAL_END, end, local.partialEnd.altitude > 0))
            },
            horizon = horizon(EclipseBody.SUN, start, end, place),
        )
    }

    /** Sample the phases across the event: the global peak or totality may be below this place's horizon. */
    private fun lunar(e: LunarEclipseInfo, place: SunPlace): EclipseItem? {
        val peak = e.peak.instant()
        fun moment(offsetMinutes: Double) = peak.plusMillis((offsetMinutes * 60_000).toLong())
        val half = e.sdPenum
        val steps = (half * 2).toInt().coerceAtLeast(1)
        val samples = (0..steps).mapNotNull { i ->
            val offset = -half + i * (2 * half / steps)
            val at = moment(offset)
            val phase = when {
                abs(offset) <= e.sdTotal && e.sdTotal > 0 -> EclipseType.TOTAL
                abs(offset) <= e.sdPartial && e.sdPartial > 0 -> EclipseType.PARTIAL
                else -> EclipseType.PENUMBRAL
            }
            if (altitude(EclipseBody.MOON, at, place) > 0.0) phase to at else null
        }
        fun phaseVisible(halfDuration: Double): Boolean = halfDuration > 0 &&
            listOf(-halfDuration, halfDuration).any { altitude(EclipseBody.MOON, moment(it), place) > 0.0 }
        val localType = when {
            samples.any { it.first == EclipseType.TOTAL } || phaseVisible(e.sdTotal) -> EclipseType.TOTAL
            samples.any { it.first == EclipseType.PARTIAL } || phaseVisible(e.sdPartial) -> EclipseType.PARTIAL
            samples.isNotEmpty() -> EclipseType.PENUMBRAL
            else -> return null
        }
        val peakAltitude = altitude(EclipseBody.MOON, peak, place)
        val peakUp = peakAltitude > 0.0
        val contacts = buildList {
            add(EclipseStage.PENUMBRAL_BEGIN to moment(-e.sdPenum))
            if (e.sdPartial > 0) add(EclipseStage.PARTIAL_BEGIN to moment(-e.sdPartial))
            if (e.sdTotal > 0) add(EclipseStage.TOTAL_BEGIN to moment(-e.sdTotal))
            add(EclipseStage.PEAK to peak)
            if (e.sdTotal > 0) add(EclipseStage.TOTAL_END to moment(e.sdTotal))
            if (e.sdPartial > 0) add(EclipseStage.PARTIAL_END to moment(e.sdPartial))
            add(EclipseStage.PENUMBRAL_END to moment(e.sdPenum))
        }.map { (stage, at) -> EclipseContact(stage, at, altitude(EclipseBody.MOON, at, place) > 0.0) }
        return EclipseItem(
            body = EclipseBody.MOON,
            globalPeak = peak,
            globalType = e.kind.type(),
            globalCoverage = e.obscuration.takeIf { e.kind != EclipseKind.Penumbral && it.isFinite() },
            localType = localType,
            localCoverage = if (localType == EclipseType.TOTAL) 1.0
                else e.obscuration.takeIf { peakUp && e.kind != EclipseKind.Penumbral && it.isFinite() },
            localPeak = peak.takeIf { peakUp },
            localVisibleAt = samples.minBy { abs(Duration.between(it.second, peak).toMillis()) }.second,
            peakAltitude = peakAltitude.takeIf { peakUp },
            contacts = contacts,
            horizon = horizon(EclipseBody.MOON, contacts.first().at, contacts.last().at, place),
        )
    }

    /**
     * Every eclipse with at least one phase above the selected place's horizon, solar and lunar
     * merged into date order. Lazy: each is worked out only when it is taken.
     */
    fun visible(place: SunPlace, from: Instant): Sequence<EclipseItem> {
        val observer = Observer(place.lat, place.lon, 0.0)
        val solar = localSolarEclipsesAfter(from.astro(), observer).mapNotNull { solar(it, place) }.iterator()
        val lunar = lunarEclipsesAfter(from.astro()).mapNotNull { lunar(it, place) }.iterator()
        return sequence {
            var s = solar.next()
            var l = lunar.next()
            while (true) {
                if (s.localVisibleAt <= l.localVisibleAt) { yield(s); s = solar.next() }
                else { yield(l); l = lunar.next() }
            }
        }
    }

    /** Only the sun's or only the moon's: they sit on different tabs. */
    fun visible(place: SunPlace, from: Instant, body: EclipseBody): Sequence<EclipseItem> {
        val observer = Observer(place.lat, place.lon, 0.0)
        return if (body == EclipseBody.SUN) localSolarEclipsesAfter(from.astro(), observer).mapNotNull { solar(it, place) }
        else lunarEclipsesAfter(from.astro()).mapNotNull { lunar(it, place) }
    }

    /** The next two worth going out for: penumbral lunar eclipses are left to the list. */
    fun next(place: SunPlace, from: Instant): List<EclipseItem> =
        visible(place, from).filter { it.localType != EclipseType.PENUMBRAL }.take(2).toList()

    fun next(place: SunPlace, from: Instant, body: EclipseBody): List<EclipseItem> =
        visible(place, from, body).filter { it.localType != EclipseType.PENUMBRAL }.take(2).toList()
}

/**
 * How far a shadow disc of radius [shadow] sits from the centre of a disc of radius [disc] when it
 * covers [fraction] of its area; for drawing an eclipse as it looks.
 */
internal fun shadowOffset(fraction: Double, disc: Double, shadow: Double): Double {
    fun overlap(d: Double): Double {
        if (d >= disc + shadow) return 0.0
        if (d <= abs(shadow - disc)) return PI * min(disc, shadow) * min(disc, shadow)
        val a = disc * disc * acos((d * d + disc * disc - shadow * shadow) / (2 * d * disc))
        val b = shadow * shadow * acos((d * d + shadow * shadow - disc * disc) / (2 * d * shadow))
        return a + b - 0.5 * sqrt((-d + disc + shadow) * (d + disc - shadow) * (d - disc + shadow) * (d + disc + shadow))
    }
    var lo = abs(shadow - disc)
    var hi = disc + shadow
    repeat(40) {
        val mid = (lo + hi) / 2
        if (overlap(mid) / (PI * disc * disc) > fraction) lo = mid else hi = mid
    }
    return (lo + hi) / 2
}
