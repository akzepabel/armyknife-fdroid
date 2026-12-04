package de.akzepabel.armyknife.widgets

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.LinearGradient
import android.graphics.Path
import android.graphics.Shader
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.sun.SunPlaces
import de.akzepabel.armyknife.tools.sun.Moon
import de.akzepabel.armyknife.tools.sun.SunCalc
import de.akzepabel.armyknife.tools.sun.SunStore
import de.akzepabel.armyknife.tools.sun.TownIndex
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Date
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Today's sun and moon where the Sun tool looks (here or its city), as a sky arc: the sun's height
 * through the day with now on it, sunrise and sunset with their three twilights, the day length,
 * and the moon's rise, set and phase. Small: sunrise and sunset; in one wide row, also the place and
 * the day length. Redrawn every quarter hour, when the place
 * changes and when the clock or the zone does.
 */
class SunWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
        scheduleNext(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        manager.updateAppWidget(id, build(context, manager, id))
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            ACTION_TICK, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED, Intent.ACTION_LOCALE_CHANGED -> refresh(context)
        }
    }

    override fun onDisabled(context: Context) {
        context.getSystemService(AlarmManager::class.java).cancel(broadcast(context, SunWidget::class.java, ACTION_TICK, 0))
    }

    companion object {
        /** From these sizes (dp) on, the one-row and the large layout. */
        private val WIDE = SizeF(250f, 40f)
        private val LARGE = SizeF(250f, 100f)
        private const val ACTION_TICK = "de.akzepabel.armyknife.widget.SUN_TICK"

        fun refresh(context: Context) {
            if (refreshWidgets(context, SunWidget::class.java, ::build)) scheduleNext(context)
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            // The sky is drawn at the widget's size (portrait: its narrowest width, tallest height).
            val options = manager.getAppWidgetOptions(id)
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 360
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 180
            val (small, wide, large) = views(context, w, h)
            return responsive(manager, id, listOf(SizeF(40f, 40f) to small, WIDE to wide, LARGE to large))
        }

        /** Where the Sun tool looks: coordinates and zone, or null before "here" was ever found. */
        private fun place(context: Context): Triple<Double, Double, ZoneId>? {
            val id = SunStore.place.value
            if (id == SunStore.HERE) {
                SunStore.refreshFromCache(context)
                return SunStore.lastHere.value?.let { Triple(it.first, it.second, ZoneId.systemDefault()) }
            }
            return SunPlaces.position(context, id)
        }

        /** The small, the one-row and the large layout, each built when asked for. */
        internal fun views(context: Context, widthDp: Int = 360, heightDp: Int = 180): Triple<() -> RemoteViews, () -> RemoteViews, () -> RemoteViews> {
            val res = localized(context)
            val open = openTool(context, "sun")
            val where = place(context)
            val empty = {
                RemoteViews(context.packageName, R.layout.widget_sun_empty).apply { setOnClickPendingIntent(R.id.widget_root, open) }
            }
            if (where == null) return Triple(empty, empty, empty)
            val (lat, lon, zone) = where
            val today = LocalDate.now(zone)
            val day = SunCalc.day(today, zone, lat, lon)
            val format = android.text.format.DateFormat.getTimeFormat(res).apply { timeZone = TimeZone.getTimeZone(zone) }
            fun time(z: ZonedDateTime?) = z?.let { format.format(Date.from(it.toInstant())) } ?: "—"
            val riseText = when {
                day.alwaysUp -> res.getString(R.string.sun_midnight_sun)
                day.alwaysDown -> res.getString(R.string.sun_polar_night)
                else -> time(day.sun.up)
            }
            val setText = if (day.alwaysUp || day.alwaysDown) "" else time(day.sun.down)

            fun RemoteViews.sunRow() {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.sun_rise, riseText)
                setTextViewText(R.id.sun_set, setText)
                setContentDescription(R.id.sun_rise_icon, res.getString(R.string.sun_rise))
                setContentDescription(R.id.sun_set_icon, res.getString(R.string.sun_set))
            }

            val dayLength = when {
                day.alwaysUp -> res.getString(R.string.sun_all_day)
                day.alwaysDown -> res.getString(R.string.sun_no_sunrise)
                else -> res.getString(R.string.sun_day_length, day.dayLength.toHours().toInt(), (day.dayLength.toMinutes() % 60).toInt())
            }

            fun small() = RemoteViews(context.packageName, R.layout.widget_sun_small).apply { sunRow() }

            fun wide() = RemoteViews(context.packageName, R.layout.widget_sun_wide).apply {
                sunRow()
                // Midnight sun or polar night: one line says so, there's no sunset.
                setViewVisibility(R.id.sun_set_row, if (setText.isEmpty()) View.GONE else View.VISIBLE)
                setTextViewText(R.id.place, placeName(res))
                setTextViewText(R.id.day_length, dayLength)
            }

            // The twilight times in a row, in time order, the deeper ones fainter; short times, as
            // the big ones above say which clock it is.
            val short = java.text.SimpleDateFormat(if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm", res.resources.configuration.locales[0])
                .apply { timeZone = TimeZone.getTimeZone(zone) }
            val onSky = ContextCompat.getColor(context, R.color.widget_sun_on_sky)
            fun twilights(times: List<Pair<ZonedDateTime?, Float>>): CharSequence = SpannableStringBuilder().apply {
                times.forEachIndexed { i, (at, alpha) ->
                    if (i > 0) append("  ")
                    val start = length
                    append(at?.let { short.format(Date.from(it.toInstant())) } ?: "—")
                    setSpan(ForegroundColorSpan(onSky and 0x00FFFFFF or ((alpha * 255).roundToInt() shl 24)), start, length, 0)
                }
            }

            fun large() = RemoteViews(context.packageName, R.layout.widget_sun).apply {
                setOnClickPendingIntent(R.id.widget_root, open)
                setTextViewText(R.id.place, placeName(res))
                setTextViewText(R.id.sun_rise, if (day.alwaysUp || day.alwaysDown) riseText else "↑ $riseText")
                setTextViewText(R.id.sun_set, if (setText.isEmpty()) "" else "↓ $setText")
                setContentDescription(R.id.sun_rise, res.getString(R.string.sun_rise) + " " + riseText)
                setContentDescription(R.id.sun_set, res.getString(R.string.sun_set) + " " + setText)
                val dawn = twilights(listOf(day.astronomical.up to 0.55f, day.nautical.up to 0.75f, day.civil.up to 1f))
                val dusk = twilights(listOf(day.civil.down to 1f, day.nautical.down to 0.75f, day.astronomical.down to 0.55f))
                setTextViewText(R.id.dawn, dawn)
                setTextViewText(R.id.dusk, dusk)
                setContentDescription(R.id.dawn, res.getString(R.string.sun_year_dawn) + " " + dawn)
                setContentDescription(R.id.dusk, res.getString(R.string.sun_year_dusk) + " " + dusk)
                setTextViewText(R.id.day_length, dayLength)
                setImageViewBitmap(R.id.sky, skyBitmap(context, today, zone, lat, lon, widthDp, heightDp))
                setContentDescription(R.id.sky, res.getString(R.string.sun_curve))
                val moon = SunCalc.moon(ZonedDateTime.now(zone))
                val phases = res.resources.getStringArray(R.array.moon_phases)
                setImageViewBitmap(R.id.moon_disc, moonBitmap(context, moon, lat < 0))
                setContentDescription(R.id.moon_disc, phases[moon.phase.ordinal])
                setTextViewText(R.id.moon_lit, res.getString(R.string.widget_moon_percent, (moon.fraction * 100).roundToInt()))
                setContentDescription(R.id.moon_lit, res.getString(R.string.moon_lit, (moon.fraction * 100).roundToInt()))
                // the moon's rise and set today, in the order they come; either may not happen on a day.
                // Full times: the moon keeps any hours, so "3:27" alone wouldn't say morning or afternoon.
                val moonTimes = listOfNotNull(day.moonRise?.let { it to true }, day.moonSet?.let { it to false }).sortedBy { it.first }
                setTextViewText(R.id.moon_times, moonTimes.joinToString("  ") { (at, rise) -> (if (rise) "↑ " else "↓ ") + time(at) })
                setContentDescription(
                    R.id.moon_times,
                    moonTimes.joinToString(", ") { (at, rise) -> res.getString(if (rise) R.string.compass_moonrise else R.string.compass_moonset, time(at)) },
                )
            }

            return Triple(::small, ::wide, ::large)
        }

        /** The chosen place's name in the app's language; for "here" the town nearest the phone's last place, else its coordinates. */
        private fun placeName(res: Context): String {
            val id = SunStore.place.value
            val locale = res.resources.configuration.locales[0]
            if (id == SunStore.HERE) {
                val (lat, lon) = SunStore.lastHere.value ?: return res.getString(R.string.sun_here)
                val (town, km) = TownIndex.get(res).nearest(lat, lon)
                return if (km <= 50) town.name(locale) else SunPlaces.shortCoordinates(lat, lon)
            }
            return SunPlaces.name(res, id, locale) { res.getString(R.string.sun_near, it) }
        }

        /**
         * The sky arc: the sun's height through [date] as a curve across the widget, the horizon at
         * 45 % of the height. One scale for the whole curve, so it keeps its true shape: as large
         * as the year's highest noon allows above the horizon (so winter days sit visibly lower), and down to at least −30° below it, deeper
         * nights running off the bottom. Above the horizon the day, lit under the curve; below it
         * the twilights as bands at their true depths (civil to −6°, nautical to −12°,
         * astronomical to −18°, then night), so where the curve crosses a band edge is that
         * twilight's time. Now is a dot on the curve.
         */
        private fun skyBitmap(context: Context, date: LocalDate, zone: ZoneId, lat: Double, lon: Double, widthDp: Int, heightDp: Int): Bitmap {
            val density = context.resources.displayMetrics.density
            val w = (widthDp * density).roundToInt().coerceIn(1, 2000)
            val h = (heightDp * density).roundToInt().coerceIn(1, 1200)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            fun color(id: Int) = ContextCompat.getColor(context, id)
            val start = date.atStartOfDay(zone)
            val dayMs = java.time.Duration.between(start, date.plusDays(1).atStartOfDay(zone)).toMillis()
            val alts = (0..SAMPLES).map { SunCalc.altitude(start.plusNanos(it * dayMs / SAMPLES * 1_000_000), lat, lon) }
            val horizon = h * 0.45f
            val pad = 16 * density
            val high = maxOf(SunCalc.yearMaxAltitude(lat), 5.0)
            // pixels per degree, the same above and below the horizon
            val scale = minOf((horizon - pad) / high, (h - horizon) / 30.0).toFloat()
            fun y(a: Double) = horizon - a.toFloat() * scale
            fun x(i: Int) = i / SAMPLES.toFloat() * w

            // Rounded like the widget, for launchers that don't clip it.
            val radius = 24 * density
            canvas.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), radius, radius, Path.Direction.CW) })
            // The twilight bands, each a little darker towards its lower edge.
            val bands = listOf(
                0.0 to R.color.widget_sky_civil,
                -6.0 to R.color.widget_sky_nautical,
                -12.0 to R.color.widget_sky_astronomical,
                -18.0 to R.color.widget_sky_night,
            )
            bands.forEachIndexed { i, (top, id) ->
                val y0 = y(top)
                val y1 = if (i < bands.lastIndex) y(top - 6) else h.toFloat()
                if (y0 >= h) return@forEachIndexed
                val next = color(bands.getOrNull(i + 1)?.second ?: id)
                val c = color(id)
                canvas.drawRect(0f, y0, w.toFloat(), y1, Paint().apply {
                    shader = if (i < bands.lastIndex) LinearGradient(0f, y0, 0f, y1, c, blend(c, next, 0.35f), Shader.TileMode.CLAMP) else null
                    color = c
                })
            }
            val curve = Path().apply { alts.forEachIndexed { i, a -> if (i == 0) moveTo(x(i), y(a)) else lineTo(x(i), y(a)) } }
            // The day: under the curve, above the horizon.
            canvas.save()
            canvas.clipRect(0f, 0f, w.toFloat(), horizon)
            val day = color(R.color.widget_sky_day)
            canvas.drawPath(Path(curve).apply { lineTo(w.toFloat(), horizon); lineTo(0f, horizon); close() }, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(0f, pad, 0f, horizon, day and 0x00FFFFFF or (0xE6 shl 24), day and 0x00FFFFFF or (0x40 shl 24), Shader.TileMode.CLAMP)
            })
            canvas.restore()
            val ink = color(R.color.widget_sun_ink)
            canvas.drawLine(0f, horizon, w.toFloat(), horizon, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; alpha = 90; strokeWidth = 1.5f * density })
            // In ink by day; at night faint and light, so it doesn't cross out the times.
            fun stroke(c: Int, a: Int) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = c; alpha = a; style = Paint.Style.STROKE; strokeWidth = 2.5f * density; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
            }
            canvas.save()
            canvas.clipRect(0f, 0f, w.toFloat(), horizon)
            canvas.drawPath(curve, stroke(ink, 217))
            canvas.restore()
            canvas.save()
            canvas.clipRect(0f, horizon, w.toFloat(), h.toFloat())
            canvas.drawPath(curve, stroke(color(R.color.widget_sun_on_sky), 125))
            canvas.restore()
            val now = ZonedDateTime.now(zone)
            if (now.toLocalDate() == date) {
                val f = java.time.Duration.between(start, now).toMillis().toFloat() / dayMs
                val nx = f * w
                val ny = y(SunCalc.altitude(now, lat, lon))
                canvas.drawCircle(nx, ny, 9 * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.widget_sun_tint) })
                canvas.drawCircle(nx, ny, 6.5f * density, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = color(R.color.widget_sun_accent) })
            }
            return bitmap
        }

        /** The moon as seen, like in the app: lit on the right while waxing in the north. */
        private fun moonBitmap(context: Context, moon: Moon, south: Boolean): Bitmap {
            val px = (44 * context.resources.displayMetrics.density).roundToInt()
            val bitmap = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val dark = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.widget_moon_dark) }
            val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = ContextCompat.getColor(context, R.color.widget_moon_lit) }
            val r = px / 2f
            canvas.drawCircle(r, r, r, dark)
            val litRight = moon.waxing != south
            canvas.drawArc(RectF(0f, 0f, px.toFloat(), px.toFloat()), if (litRight) -90f else 90f, 180f, true, lit)
            val w = abs(1 - 2 * moon.fraction).toFloat() * r
            canvas.drawOval(RectF(r - w, 0f, r + w, px.toFloat()), if (moon.fraction < 0.5) dark else lit)
            return bitmap
        }

        /**
         * Every quarter hour, so the sun moves along its curve; just after midnight a new day. Not a
         * wake-up alarm: while the phone sleeps nobody looks, and it redraws when the screen is on.
         */
        private fun scheduleNext(context: Context) {
            val zone = place(context)?.third ?: ZoneId.systemDefault()
            val now = System.currentTimeMillis()
            val quarter = (now / QUARTER + 1) * QUARTER
            val midnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() + 60_000
            context.getSystemService(AlarmManager::class.java)
                .setWindow(AlarmManager.RTC, minOf(quarter, midnight), 60_000, broadcast(context, SunWidget::class.java, ACTION_TICK, 0))
        }

        private const val QUARTER = 15 * 60_000L
        private const val SAMPLES = 288

        /** [a] moved by [f] towards [b], channel by channel. */
        private fun blend(a: Int, b: Int, f: Float): Int {
            fun ch(shift: Int) = ((a shr shift and 0xFF) * (1 - f) + (b shr shift and 0xFF) * f).roundToInt() shl shift
            return ch(24) or ch(16) or ch(8) or ch(0)
        }
    }
}
