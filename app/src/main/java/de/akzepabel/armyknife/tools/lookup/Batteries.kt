package de.akzepabel.armyknife.tools.lookup

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.worldclock.fold

/** How a battery is drawn: standing, as a block, or a coin seen edge-on. */
enum class BatteryShape { ROUND, BLOCK, COIN }

/**
 * A battery size: its common name, its other names (IEC, ANSI, the German ones, watch numbers),
 * diameter (or width) and height in mm, a block's depth, and its volts. From English Wikipedia's
 * "List of battery sizes" (CC BY-SA 4.0), which follows IEC 60086 and ANSI C18.
 */
data class Battery(val name: String, val other: List<String>, val width: Double, val height: Double, val volts: String, val depth: Double? = null) {
    val names: List<String> get() = listOf(name) + other
}

data class BatteryGroup(@param:StringRes val title: Int, val shape: BatteryShape, val sizes: List<Battery>)

private fun b(name: String, other: String, w: Double, h: Double, volts: String, depth: Double? = null) =
    Battery(name, other.split(" · ").filter { it.isNotEmpty() }, w, h, volts, depth)

/** Silver oxide 1.55 V, alkaline (LR) 1.5 V. */
private const val SR = "1.55 V · LR 1.5 V"
private const val ROUND = "1.5 V · NiMH 1.2 V"

val BatteryGroups: List<BatteryGroup> = listOf(
    BatteryGroup(
        R.string.battery_round, BatteryShape.ROUND,
        listOf(
            b("AAA", "LR03 · Micro · 24A · MN2400", 10.5, 44.5, ROUND),
            b("AA", "LR6 · Mignon · 15A · MN1500", 14.5, 50.5, ROUND),
            b("C", "LR14 · Baby · 14A · MN1400", 26.2, 50.0, ROUND),
            b("D", "LR20 · Mono · 13A · MN1300", 34.2, 61.5, ROUND),
            b("N", "LR1 · Lady · 910A · MN9100", 12.0, 30.2, "1.5 V"),
            b("AAAA", "LR8D425 · 25A · MX2500", 8.3, 42.5, "1.5 V"),
            b("A23", "8LR932 · 23A", 10.3, 28.5, "12 V"),
            b("A27", "8LR732 · 27A · MN27", 8.0, 28.2, "12 V"),
        ),
    ),
    BatteryGroup(
        R.string.battery_block, BatteryShape.BLOCK,
        listOf(
            b("9 V", "6LR61 · E-Block · PP3 · 1604A", 26.5, 48.5, "9 V", 17.5),
            b("4.5 V", "3LR12 · MN1203", 62.0, 67.0, "4.5 V", 22.0),
        ),
    ),
    BatteryGroup(
        R.string.battery_photo, BatteryShape.ROUND,
        listOf(
            b("CR123A", "CR17345 · 123", 17.0, 34.5, "3 V · Li-ion 3.6 V"),
            b("CR2", "CR15H270 · 15270", 15.6, 27.0, "3 V · Li-ion 3.6 V"),
        ),
    ),
    BatteryGroup(
        R.string.battery_coin, BatteryShape.COIN,
        listOf(
            b("CR2032", "5004LC", 20.0, 3.2, "3 V"), b("CR2025", "5003LC", 20.0, 2.5, "3 V"), b("CR2016", "5000LC", 20.0, 1.6, "3 V"),
            b("CR2450", "5029LC", 24.5, 5.0, "3 V"), b("CR2430", "5011LC", 24.5, 3.0, "3 V"), b("CR2477", "", 24.5, 7.7, "3 V"),
            b("CR2412", "", 24.5, 1.2, "3 V"), b("CR2330", "", 23.0, 3.0, "3 V"), b("CR2354", "", 23.0, 5.4, "3 V"),
            b("CR2320", "", 23.0, 2.0, "3 V"), b("CR2050", "", 20.0, 5.0, "3 V"), b("CR2040", "", 20.0, 4.0, "3 V"),
            b("CR2020", "", 20.0, 2.0, "3 V"), b("CR2012", "", 20.0, 1.2, "3 V"), b("CR1632", "", 16.0, 3.2, "3 V"),
            b("CR1620", "5009LC", 16.0, 2.0, "3 V"), b("CR1616", "", 16.0, 1.6, "3 V"), b("CR1225", "5020LC", 12.5, 2.5, "3 V"),
            b("CR1220", "5012LC", 12.5, 2.0, "3 V"), b("CR1216", "5034LC", 12.5, 1.6, "3 V"), b("CR1130", "", 11.5, 3.0, "3 V"),
            b("CR1025", "5033LC", 10.0, 2.5, "3 V"), b("CR927", "", 9.5, 2.7, "3 V"), b("CR3032", "", 30.0, 3.2, "3 V"),
        ),
    ),
    BatteryGroup(
        R.string.battery_button, BatteryShape.COIN,
        listOf(
            b("SR44", "LR44 · AG13 · 357 · 303 · A76", 11.6, 5.4, SR), b("SR43", "LR43 · AG12 · 386 · 301 · 186", 11.6, 4.2, SR),
            b("SR54", "LR54 · AG10 · 389 · 390 · 189 · LR1130", 11.6, 3.1, SR), b("SR55", "LR55 · AG8 · 391 · 381 · 191 · LR1120", 11.6, 2.1, SR),
            b("SR41", "LR41 · AG3 · 392 · 384 · 192", 7.9, 3.6, SR), b("SR48", "LR48 · AG5 · 393 · 309 · 193", 7.9, 5.4, SR),
            b("SR59", "LR59 · AG2 · 396 · 397 · 196", 7.9, 2.6, SR), b("SR58", "LR58 · AG11 · 361 · 362 · 162", 7.9, 2.1, SR),
            b("SR731", "SR731SW · 329 · 24", 7.9, 3.1, SR), b("SR45", "LR45 · AG9 · 394 · 380 · 194", 9.5, 3.6, SR),
            b("SR57", "LR57 · AG7 · 395 · 399 · 195 · LR927", 9.5, 2.6, SR), b("SR69", "LR69 · AG6 · 371 · 370 · 171 · SR920", 9.5, 2.1, SR),
            b("SR68", "SR916SW · 373", 9.5, 1.6, SR), b("SR66", "LR66 · AG4 · 377 · 376 · 177 · SR626SW", 6.8, 2.6, SR),
            b("SR60", "LR60 · AG1 · 364 · 164", 6.8, 2.1, SR), b("SR65", "SR616SW · 321", 6.8, 1.65, SR),
            b("SR64", "LR64 · 319", 5.8, 2.7, SR), b("SR63", "LR63 · AG0 · 379", 5.8, 2.1, SR), b("SR62", "SR516SW · 317", 5.8, 1.6, SR),
            b("SR714", "SR714SW · 341", 7.9, 1.4, SR), b("SR712", "SR712SW · 346", 7.9, 1.2, SR), b("SR416", "SR416SW · 337", 4.8, 1.6, SR),
        ),
    ),
    BatteryGroup(
        R.string.battery_hearing, BatteryShape.COIN,
        listOf(
            b("10", "PR70", 5.8, 3.6, "1.2 V"), b("312", "PR41", 7.9, 3.6, "1.2 V"),
            b("13", "PR48", 7.9, 5.4, "1.2 V"), b("675", "PR44", 11.6, 5.4, "1.2 V"),
        ),
    ),
    BatteryGroup(
        R.string.battery_liion, BatteryShape.ROUND,
        listOf(
            b("18650", "", 18.0, 65.0, "3.6 V"), b("21700", "2170", 21.0, 70.0, "3.6 V"), b("14500", "", 14.0, 50.0, "3.6 V"),
            b("10440", "", 10.0, 44.0, "3.6 V"), b("16340", "RCR123A", 16.0, 34.0, "3.6 V"), b("26650", "", 26.0, 65.0, "3.6 V"),
        ),
    ),
)

/** Hearing-aid cells' tab colours, by size. */
@StringRes fun hearingTab(name: String): Int? = when (name) {
    "10" -> R.string.battery_tab_yellow
    "312" -> R.string.battery_tab_brown
    "13" -> R.string.battery_tab_orange
    "675" -> R.string.battery_tab_blue
    else -> null
}

/** The sizes a search names: any of their names ("Mignon", "LR44", "357"), whole, or the start of one. */
fun batterySearch(query: String): List<Pair<BatteryGroup, Battery>> {
    val q = fold(query.trim()).replace(" ", "").replace("volt", "v")
    if (q.isEmpty()) return emptyList()
    val all = BatteryGroups.flatMap { g -> g.sizes.map { g to it } }
    fun names(b: Battery) = b.names.map { fold(it).replace(" ", "") }
    val exact = all.filter { (_, b) -> q in names(b) }
    // a bare number is a watch cell's or hearing aid's only when whole, so "3" doesn't list half the cells
    if (exact.isNotEmpty() || q.all(Char::isDigit)) return exact
    return all.filter { (_, b) -> names(b).any { it.startsWith(q) } }
}

/**
 * A lithium coin cell's name read as IEC 60086 writes it: CR2032 is lithium manganese dioxide
 * (C, 3 V), round (R), about 20 mm across and 3.2 mm high (the last two digits, in tenths).
 * Null when the name isn't one.
 */
data class CoinCode(val chemistry: Char, val diameter: Int, val tenths: Int)

fun coinCode(name: String): CoinCode? {
    val m = Regex("^([CB])R(\\d{1,2})(\\d{2})$").matchEntire(name.trim().uppercase()) ?: return null
    return CoinCode(m.groupValues[1][0], m.groupValues[2].toInt(), m.groupValues[3].toInt())
}
