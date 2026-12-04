package de.akzepabel.armyknife.tools.dates

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import java.time.Instant
import java.time.Year
import java.time.ZoneOffset
import java.util.Locale

/** Counts that number a moment rather than name a day: they tick, so the page shows them live. */
enum class TimeCount(@param:StringRes val title: Int) {
    /** Star Trek (TNG on): 1000 units a year, 41000 at the start of 2364. Before 2323 it is negative. */
    Stardate(R.string.calendar_stardate),

    /** Days since noon UT on 1 Jan 4713 BC (proleptic Julian), with the fraction of the day. */
    JulianDate(R.string.calendar_julian_date),

    /** Seconds since 1 Jan 1970 00:00 UTC, leap seconds not counted. */
    Unix(R.string.calendar_unix_time);

    fun format(now: Instant, locale: Locale): String = when (this) {
        Stardate -> String.format(locale, "%.1f", stardate(now))
        JulianDate -> String.format(locale, "%.5f", julianDate(now))
        Unix -> now.epochSecond.toString()
    }

    companion object {
        /** JD 2440587.5 is 1 Jan 1970 00:00 UT. */
        fun julianDate(now: Instant): Double = now.toEpochMilli() / 86_400_000.0 + 2_440_587.5

        fun stardate(now: Instant): Double {
            val t = now.atOffset(ZoneOffset.UTC)
            val start = Year.of(t.year).atDay(1).atStartOfDay().toInstant(ZoneOffset.UTC)
            val length = Year.of(t.year).length() * 86_400_000.0
            return 1000.0 * (t.year - 2323) + 1000.0 * (now.toEpochMilli() - start.toEpochMilli()) / length
        }
    }
}
