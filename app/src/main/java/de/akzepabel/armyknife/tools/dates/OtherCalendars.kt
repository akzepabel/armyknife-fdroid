package de.akzepabel.armyknife.tools.dates

import android.icu.text.DateFormat
import android.icu.text.SimpleDateFormat
import android.icu.util.BuddhistCalendar
import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import android.icu.util.CopticCalendar
import android.icu.util.EthiopicCalendar
import android.icu.util.GregorianCalendar
import android.icu.util.HebrewCalendar
import android.icu.util.IndianCalendar
import android.icu.util.IslamicCalendar
import android.icu.util.JapaneseCalendar
import android.icu.util.TimeZone
import android.icu.util.ULocale
import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import java.time.LocalDate
import java.util.Date

/**
 * Today in the world's other calendars, worked out and named by ICU (Android's copy of it), so the
 * month names follow the app's language. [primary] ones show at once, the others when the list is opened.
 */
enum class OtherCalendar(@param:StringRes val title: Int, val primary: Boolean, private val make: (ULocale) -> Calendar) {
    Hebrew(R.string.calendar_hebrew, true, { HebrewCalendar(TimeZone.GMT_ZONE, it) }),
    Islamic(R.string.calendar_islamic, true, {
        IslamicCalendar(TimeZone.GMT_ZONE, it).apply { calculationType = IslamicCalendar.CalculationType.ISLAMIC_UMALQURA }
    }),
    // The Gregorian rules never take over: the Julian calendar throughout.
    Julian(R.string.calendar_julian, true, { GregorianCalendar(TimeZone.GMT_ZONE, it).apply { gregorianChange = Date(Long.MAX_VALUE) } }),
    Persian(R.string.calendar_persian, false, { Calendar.getInstance(TimeZone.GMT_ZONE, it.setKeywordValue("calendar", "persian")) }),
    Chinese(R.string.calendar_chinese, false, { ChineseCalendar(TimeZone.GMT_ZONE, it) }),
    Ethiopic(R.string.calendar_ethiopic, false, { EthiopicCalendar(TimeZone.GMT_ZONE, it) }),
    Coptic(R.string.calendar_coptic, false, { CopticCalendar(TimeZone.GMT_ZONE, it) }),
    Indian(R.string.calendar_indian, false, { IndianCalendar(TimeZone.GMT_ZONE, it) }),
    Buddhist(R.string.calendar_buddhist, false, { BuddhistCalendar(TimeZone.GMT_ZONE, it) }),
    Japanese(R.string.calendar_japanese, false, { JapaneseCalendar(TimeZone.GMT_ZONE, it) });

    companion object {
        private val stems = listOf("jia", "yi", "bing", "ding", "wu", "ji", "geng", "xin", "ren", "gui")
        private val branches = listOf("zi", "chou", "yin", "mao", "chen", "si", "wu", "wei", "shen", "you", "xu", "hai")

        /** The name of year [n] (1–60) of the Chinese sexagenary cycle, as CLDR's root data writes it: 43 is "bing-wu". */
        fun cycleYear(n: Int): String = stems[(n - 1) % 10] + "-" + branches[(n - 1) % 12]
    }

    /** The calendar set to noon of [date], so no day boundary is near. */
    fun at(date: LocalDate, locale: ULocale): Calendar =
        make(locale).apply { timeInMillis = date.toEpochDay() * 86_400_000L + 43_200_000L }

    /**
     * [date] written in this calendar, in [locale]'s words. CLDR has no German Chinese month names
     * ("M09") and no era names for the Ethiopian and Coptic calendars ("ERA1"), so the Chinese date
     * is written from its numbers ([chinese]) and those two eras, the only ones in use, are left out.
     */
    fun format(date: LocalDate, locale: java.util.Locale, chinese: (month: Int, leap: Boolean, day: Int, year: String) -> String): String {
        val u = ULocale.forLocale(locale)
        val cal = at(date, u)
        val f = DateFormat.getDateInstance(cal, DateFormat.LONG, u).apply { timeZone = TimeZone.GMT_ZONE }
        if (this == Chinese) {
            return chinese(cal.get(Calendar.MONTH) + 1, cal.get(ChineseCalendar.IS_LEAP_MONTH) == 1, cal.get(Calendar.DAY_OF_MONTH), cycleYear(cal.get(Calendar.YEAR)))
        }
        if ((this == Ethiopic || this == Coptic) && f is SimpleDateFormat) {
            f.applyPattern(f.toPattern().replace(Regex("[,\\s]*G+[,\\s]*"), " ").trim())
        }
        return f.format(cal.time)
    }
}
