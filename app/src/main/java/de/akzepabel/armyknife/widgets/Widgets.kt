package de.akzepabel.armyknife.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.widget.RemoteViews
import de.akzepabel.armyknife.AppLanguage
import de.akzepabel.armyknife.MainActivity
import de.akzepabel.armyknife.TOOL_URI

/** Redraws every placed widget of [provider] and says whether there is any. */
internal fun refreshWidgets(context: Context, provider: Class<out AppWidgetProvider>, build: (Context, AppWidgetManager, Int) -> RemoteViews): Boolean {
    val manager = AppWidgetManager.getInstance(context) ?: return false
    val ids = runCatching { manager.getAppWidgetIds(ComponentName(context, provider)) }.getOrNull() ?: return false
    ids.forEach { manager.updateAppWidget(it, build(context, manager, it)) }
    return ids.isNotEmpty()
}

/**
 * The [large] layout once the widget is at least [width]×[height] dp, else [small]. Android 12 and
 * later switch between them by themselves as the widget is resized; before, by the reported size.
 */
internal fun responsive(manager: AppWidgetManager, id: Int, width: Float, height: Float, small: () -> RemoteViews, large: () -> RemoteViews): RemoteViews =
    responsive(manager, id, listOf(SizeF(40f, 40f) to small, SizeF(width, height) to large))

/**
 * The largest of [layouts] (each from its minimum size in dp on) that fits; the first is the smallest.
 * Android 12 and later take the fitting one closest to the widget's size; before, the last one in
 * the list that fits, so list them from least to most preferred (e.g. one wide row before 4×2).
 */
internal fun responsive(manager: AppWidgetManager, id: Int, layouts: List<Pair<SizeF, () -> RemoteViews>>): RemoteViews {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) return RemoteViews(layouts.associate { (size, build) -> size to build() })
    val options = manager.getAppWidgetOptions(id)
    val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return (layouts.lastOrNull { (size, _) -> w >= size.width && h >= size.height } ?: layouts.first()).second()
}

/** Strings in the app's own language (Settings › Language), not only the phone's. */
internal fun localized(context: Context): Context = AppLanguage.wrap(context)

/** Opens a tool, optionally with query parameters (`spot?open=…`). */
internal fun openTool(context: Context, path: String): PendingIntent {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(TOOL_URI + path), context, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    return PendingIntent.getActivity(context, path.hashCode(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}

/** A broadcast back to [provider] with [action]; [code] keeps several of them apart. */
internal fun broadcast(context: Context, provider: Class<out AppWidgetProvider>, action: String, code: Int, extras: Intent.() -> Unit = {}): PendingIntent {
    val intent = Intent(context, provider).setAction(action).apply(extras)
    return PendingIntent.getBroadcast(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
}
