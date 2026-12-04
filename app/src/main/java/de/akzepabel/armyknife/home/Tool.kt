package de.akzepabel.armyknife.home

import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.vector.ImageVector
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.ui.components.AppIcons
import de.akzepabel.armyknife.ui.theme.ToolPalette
import de.akzepabel.armyknife.ui.theme.ToolPalettes

/**
 * Every tool, in default home order. [id] is stable: it is stored in settings and used in deep
 * links (`armyknife://tool/<id>`), so never rename one.
 */
enum class Tool(
    val id: String,
    @param:StringRes val title: Int,
    val palette: ToolPalette,
) {
    FLASHLIGHT("flashlight", R.string.tool_flashlight, ToolPalettes.Flashlight),
    TIMER("timer", R.string.tool_timer, ToolPalettes.Timer),
    CONVERTER("converter", R.string.tool_converter, ToolPalettes.Converter),
    STOPWATCH("stopwatch", R.string.tool_stopwatch, ToolPalettes.Stopwatch),
    COMPASS("compass", R.string.tool_compass, ToolPalettes.Compass),
    LEVEL("level", R.string.tool_level, ToolPalettes.Level),
    CALCULATOR("calculator", R.string.tool_calculator, ToolPalettes.Calculator),
    MONEY("money", R.string.tool_money, ToolPalettes.Money),
    MAGNIFIER("magnifier", R.string.tool_magnifier, ToolPalettes.Magnifier),
    MIRROR("mirror", R.string.tool_mirror, ToolPalettes.Mirror),
    RULER("ruler", R.string.tool_ruler, ToolPalettes.Ruler),
    COUNTER("counter", R.string.tool_counter, ToolPalettes.Counter),
    DECIDE("decide", R.string.tool_decide, ToolPalettes.Decide),
    WORLD_CLOCK("worldclock", R.string.tool_worldclock, ToolPalettes.WorldClock),
    DATES("dates", R.string.tool_dates, ToolPalettes.Dates),
    SPOT("spot", R.string.tool_spot, ToolPalettes.Spot),
    SUN("sun", R.string.tool_sun, ToolPalettes.Sun),
    TRAVEL("travel", R.string.tool_travel, ToolPalettes.Travel),
    LANGUAGE("language", R.string.tool_language, ToolPalettes.Language),
    HOUSEHOLD("household", R.string.tool_household, ToolPalettes.Household),
    FORMULAS("formulas", R.string.lookup_elements, ToolPalettes.Formulas),
    SOUND("sound", R.string.tool_sound, ToolPalettes.Sound),
    KITCHEN("kitchen", R.string.tool_kitchen, ToolPalettes.Kitchen),
    COLOURS("colours", R.string.tool_colours, ToolPalettes.Colours),
    CODES("codes", R.string.tool_codes, ToolPalettes.Codes),
    EMERGENCY("emergency", R.string.tool_emergency, ToolPalettes.Emergency);

    val icon: ImageVector
        get() = when (this) {
            FLASHLIGHT -> AppIcons.Flashlight
            TIMER -> AppIcons.Timer
            CONVERTER -> AppIcons.Converter
            STOPWATCH -> AppIcons.Stopwatch
            COMPASS -> AppIcons.Compass
            LEVEL -> AppIcons.Level
            CALCULATOR -> AppIcons.Calculator
            MONEY -> AppIcons.Money
            MAGNIFIER -> AppIcons.Magnifier
            MIRROR -> AppIcons.Mirror
            RULER -> AppIcons.Ruler
            COUNTER -> AppIcons.Counter
            DECIDE -> AppIcons.Decide
            WORLD_CLOCK -> AppIcons.WorldClock
            DATES -> AppIcons.Dates
            SPOT -> AppIcons.Pin
            SUN -> AppIcons.Sunrise
            TRAVEL -> AppIcons.Road
            LANGUAGE -> AppIcons.Bubbles
            HOUSEHOLD -> AppIcons.Drawer
            FORMULAS -> AppIcons.Elements
            SOUND -> AppIcons.Sound
            KITCHEN -> AppIcons.Kitchen
            COLOURS -> AppIcons.Palette
            CODES -> AppIcons.Codes
            EMERGENCY -> AppIcons.Handset
        }

    /** The tool's picture: a small object on its colour (drawn on the design canvas, row "Tool icons"). */
    val picture: Int
        @DrawableRes get() = when (this) {
            FLASHLIGHT -> R.drawable.tool_flashlight
            TIMER -> R.drawable.tool_timer
            CONVERTER -> R.drawable.tool_converter
            STOPWATCH -> R.drawable.tool_stopwatch
            COMPASS -> R.drawable.tool_compass
            LEVEL -> R.drawable.tool_level
            CALCULATOR -> R.drawable.tool_calculator
            MONEY -> R.drawable.tool_money
            MAGNIFIER -> R.drawable.tool_magnifier
            MIRROR -> R.drawable.tool_mirror
            RULER -> R.drawable.tool_ruler
            COUNTER -> R.drawable.tool_counter
            DECIDE -> R.drawable.tool_decide
            WORLD_CLOCK -> R.drawable.tool_worldclock
            DATES -> R.drawable.tool_dates
            SPOT -> R.drawable.tool_spot
            SUN -> R.drawable.tool_sun
            TRAVEL -> R.drawable.tool_travel
            LANGUAGE -> R.drawable.tool_language
            HOUSEHOLD -> R.drawable.tool_household
            FORMULAS -> R.drawable.lookup_elements
            SOUND -> R.drawable.tool_sound
            KITCHEN -> R.drawable.tool_kitchen
            COLOURS -> R.drawable.tool_colours
            CODES -> R.drawable.tool_codes
            EMERGENCY -> R.drawable.lookup_emergency
        }

    /** False when the device lacks the hardware; such tools never show. The flashlight falls back to the screen. */
    fun isSupported(pm: PackageManager): Boolean = when (this) {
        COMPASS -> pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_COMPASS)
        LEVEL -> pm.hasSystemFeature(PackageManager.FEATURE_SENSOR_ACCELEROMETER)
        MAGNIFIER -> pm.hasSystemFeature(PackageManager.FEATURE_CAMERA)
        MIRROR -> pm.hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)
        else -> true
    }

    companion object {
        /** The id Look up was stored under before it split into these tools. */
        const val OLD_LOOKUP_ID = "lookup"
        val FromLookup = listOf(TRAVEL, LANGUAGE, HOUSEHOLD, FORMULAS)

        fun fromId(id: String?): Tool? = entries.firstOrNull { it.id == id }
    }
}
