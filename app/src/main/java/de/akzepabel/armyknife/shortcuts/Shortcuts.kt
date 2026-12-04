package de.akzepabel.armyknife.shortcuts

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import de.akzepabel.armyknife.MainActivity
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.TOOL_URI
import de.akzepabel.armyknife.home.Tool

/**
 * Launcher shortcuts: long-pressing the app icon offers the first tools in the user's home order,
 * and any tool can be pinned to the home screen as its own icon.
 */
object Shortcuts {
    private fun shortcut(context: Context, tool: Tool, rank: Int) =
        ShortcutInfoCompat.Builder(context, tool.id)
            .setShortLabel(context.getString(tool.title))
            .setIcon(IconCompat.createWithResource(context, iconRes(tool)))
            .setIntent(Intent(Intent.ACTION_VIEW, (TOOL_URI + tool.id).toUri(), context, MainActivity::class.java))
            .setRank(rank)
            .build()

    /** Keeps the long-press menu in step with the home order. */
    fun update(context: Context, visible: List<Tool>) {
        val max = ShortcutManagerCompat.getMaxShortcutCountPerActivity(context).coerceAtMost(4)
        runCatching {
            ShortcutManagerCompat.setDynamicShortcuts(context, visible.take(max).mapIndexed { i, t -> shortcut(context, t, i) })
        }
    }

    fun canPin(context: Context) = ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    /** Asks the launcher to add the tool to the home screen (it shows its own confirmation). */
    fun pin(context: Context, tool: Tool) {
        if (canPin(context)) ShortcutManagerCompat.requestPinShortcut(context, shortcut(context, tool, 0), null)
    }

    private fun iconRes(tool: Tool) = when (tool) {
        Tool.FLASHLIGHT -> R.drawable.ic_shortcut_flashlight
        Tool.TIMER -> R.drawable.ic_shortcut_timer
        Tool.CONVERTER -> R.drawable.ic_shortcut_converter
        Tool.STOPWATCH -> R.drawable.ic_shortcut_stopwatch
        Tool.COMPASS -> R.drawable.ic_shortcut_compass
        Tool.LEVEL -> R.drawable.ic_shortcut_level
        Tool.CALCULATOR -> R.drawable.ic_shortcut_calculator
        Tool.MONEY -> R.drawable.ic_shortcut_money
        Tool.MAGNIFIER -> R.drawable.ic_shortcut_magnifier
        Tool.MIRROR -> R.drawable.ic_shortcut_mirror
        Tool.RULER -> R.drawable.ic_shortcut_ruler
        Tool.COUNTER -> R.drawable.ic_shortcut_counter
        Tool.DECIDE -> R.drawable.ic_shortcut_decide
        Tool.WORLD_CLOCK -> R.drawable.ic_shortcut_worldclock
        Tool.DATES -> R.drawable.ic_shortcut_dates
        Tool.SPOT -> R.drawable.ic_shortcut_spot
        Tool.SUN -> R.drawable.ic_shortcut_sun
        Tool.TRAVEL -> R.drawable.ic_shortcut_travel
        Tool.LANGUAGE -> R.drawable.ic_shortcut_language
        Tool.HOUSEHOLD -> R.drawable.ic_shortcut_household
        Tool.FORMULAS -> R.drawable.ic_shortcut_formulas
        Tool.SOUND -> R.drawable.ic_shortcut_sound
        Tool.KITCHEN -> R.drawable.ic_shortcut_kitchen
        Tool.COLOURS -> R.drawable.ic_shortcut_colours
        Tool.CODES -> R.drawable.ic_shortcut_codes
        Tool.EMERGENCY -> R.drawable.ic_shortcut_emergency
    }
}
