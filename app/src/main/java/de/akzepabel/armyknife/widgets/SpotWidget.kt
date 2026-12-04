package de.akzepabel.armyknife.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.spot.SpotStore
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Date

/**
 * 1×1 (the default): a "Save" button, which opens the tool and saves as soon as the GPS has a fix.
 * Wider, "Save this spot"; 2×2 and up, the newest spot (tap for the way back). No live distance:
 * that would need the location in the background.
 */
class SpotWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        manager.updateAppWidget(id, build(context, manager, id))
    }

    companion object {

        fun refresh(context: Context) {
            refreshWidgets(context, SpotWidget::class.java, ::build)
        }

        private fun build(context: Context, manager: AppWidgetManager, id: Int): RemoteViews {
            val (tiny, small, large) = views(context)
            return responsive(manager, id, listOf(SizeF(40f, 40f) to tiny, SizeF(100f, 40f) to small, SizeF(100f, 100f) to large))
        }

        /** The 1×1, the wide and the large layout, each built when asked for. */
        internal fun views(context: Context): Triple<() -> RemoteViews, () -> RemoteViews, () -> RemoteViews> {
            val res = localized(context)
            val locale = res.resources.configuration.locales[0]
            val spot = SpotStore.spots.value.firstOrNull()
            val save = openTool(context, "spot?save=true")

            fun tiny() = RemoteViews(context.packageName, R.layout.widget_spot_tiny).apply {
                setTextViewText(R.id.spot_save, res.getString(R.string.spot_save_short))
                setContentDescription(R.id.widget_root, res.getString(R.string.spot_save))
                setOnClickPendingIntent(R.id.widget_root, save)
            }

            fun small() = RemoteViews(context.packageName, R.layout.widget_spot_small).apply {
                setTextViewText(R.id.spot_save, res.getString(R.string.spot_save))
                setOnClickPendingIntent(R.id.widget_root, save)
            }

            fun large() = if (spot == null) small() else RemoteViews(context.packageName, R.layout.widget_spot).apply {
                setTextViewText(R.id.spot_name, spot.note.ifBlank { res.getString(R.string.spot_name, spot.number) })
                // A date with the time, so it never needs redrawing ("Today" would go stale).
                val day = SimpleDateFormat(android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
                val time = android.text.format.DateFormat.getTimeFormat(res)
                setTextViewText(R.id.spot_when, day.format(Date(spot.savedAt)) + " · " + time.format(Date(spot.savedAt)))
                setOnClickPendingIntent(R.id.widget_root, openTool(context, "spot?open=${spot.savedAt}"))
            }

            return Triple(::tiny, ::small, ::large)
        }
    }
}
