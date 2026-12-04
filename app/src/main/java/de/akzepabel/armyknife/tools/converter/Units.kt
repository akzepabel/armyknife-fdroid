package de.akzepabel.armyknife.tools.converter

import androidx.annotation.StringRes
import de.akzepabel.armyknife.R
import de.akzepabel.armyknife.tools.calculator.formatNumber

/**
 * A unit within a [UnitCategory]. Linear units convert via [factor] (how many base units one of
 * this is); temperature units supply their own affine conversion to and from the base (kelvin).
 * A [reciprocal] unit measures the base upside down: [factor] ÷ value (mpg against L/100 km, a
 * running pace in min/km against m/s).
 * A [compound] unit (feet & inches) converts like its major unit but reads and types in two parts.
 * Units may be listed under a [group] heading (UK, US); historic ones (furlong, Prussian Elle) come
 * last, after the ones in use today; the press's yardsticks (football pitch, Saarland) come before
 * them, their symbol a word with a German form of its own [symbolDe]. Units made at
 * run time (currencies) bring their own [label] instead of a string resource, and money reads in
 * whole [decimals] (12.50 €).
 */
class MeasureUnit(
    val id: String,
    @param:StringRes val name: Int,
    symbol: String,
    private val factor: Double = 1.0,
    private val toBaseFn: ((Double) -> Double)? = null,
    private val fromBaseFn: ((Double) -> Double)? = null,
    val compound: Compound? = null,
    val group: UnitGroup? = null,
    val label: ((java.util.Locale) -> String)? = null,
    val decimals: Int? = null,
    val reciprocal: Boolean = false,
    private val symbolDe: String? = null,
) {
    private val plainSymbol = symbol
    val symbol: String get() = if (symbolDe != null && java.util.Locale.getDefault().language == "de") symbolDe else plainSymbol

    fun toBase(v: Double) = toBaseFn?.invoke(v) ?: if (reciprocal) factor / v else v * factor
    fun fromBase(v: Double) = fromBaseFn?.invoke(v) ?: if (reciprocal) factor / v else v / factor

    val historic: Boolean get() = group == UnitGroup.Historic

    /** False for units with an offset (°C, °F), where "1 of this" is no conversion rate. */
    val proportional: Boolean get() = toBaseFn == null
}

/** A heading in the unit picker; units of one group are listed together. */
enum class UnitGroup(@param:StringRes val label: Int) {
    Metric(R.string.unit_group_metric),
    UK(R.string.unit_group_uk),
    US(R.string.unit_group_us),
    ImperialAndUS(R.string.unit_group_imperial_us),
    Print(R.string.unit_group_print),
    Comparison(R.string.unit_group_comparison),
    Historic(R.string.converter_historic),
}

class UnitCategory(val id: String, @param:StringRes val name: Int, val units: List<MeasureUnit>, val defaultFrom: String, val defaultTo: String) {
    fun unit(id: String?) = units.firstOrNull { it.id == id }
}

fun convert(value: Double, from: MeasureUnit, to: MeasureUnit): Double = to.fromBase(from.toBase(value))

/**
 * A value for display: 8 significant digits, but never fewer than the whole-number part has, so
 * 1 GiB reads 1 073 741 824 B rather than 1 073 741 800. Money keeps its cents: 108.20 USD.
 */
fun formatValue(value: Double, unit: MeasureUnit): String {
    unit.compound?.let { c -> return c.format(value) { formatNumber(it.toDouble()) ?: it.toString() } }
    val wholeDigits = kotlin.math.abs(value).toLong().toString().length
    val d = unit.decimals ?: return formatNumber(value, maxOf(8, wholeDigits)) ?: "—"
    if (!value.isFinite()) return "—"
    val rounded = java.math.BigDecimal(value).setScale(d, java.math.RoundingMode.HALF_UP).toDouble()
    val text = formatNumber(rounded, wholeDigits + d) ?: return "—"
    if (d == 0 || '×' in text) return text
    val frac = text.substringAfter('.', "")
    return (if (frac.isEmpty()) "$text." else text) + "0".repeat(d - frac.length)
}

/**
 * The line under the converter that tells how the two units relate: "1 km = 0.62137119 mi".
 * Temperatures get their formula instead, as one degree of a scale with an offset converts to
 * nothing meaningful (1 °F = −17.2 °C). Where "1 x =" would only repeat itself (1 ft = 1 ft, when
 * converting to feet & inches), it names the two-part unit's own split (1 ft = 12 in); for the
 * same unit on both sides, there is nothing to say.
 */
fun relation(from: MeasureUnit, to: MeasureUnit): String {
    if (!from.proportional || !to.proportional) return Units.temperatureFormula(from, to)
    // One upside down to the other: more litres per 100 km are fewer miles per gallon.
    // Non-breaking spaces keep "÷ l/100 km" together when the line wraps.
    if (from.reciprocal != to.reciprocal) return "${to.symbol} = ${formatNumber(convert(1.0, from, to), 6) ?: "—"}\u00A0÷\u00A0${from.symbol.replace(' ', '\u00A0')}"
    val left = withUnit("1", if (from.reciprocal) from.symbol else from.compound?.major ?: from.symbol)
    val value = convert(1.0, from, to)
    val c = to.compound
    val right = when {
        // An exchange rate wants more than cents: 1 JPY = 0.0058 EUR.
        c == null && to.decimals != null -> withUnit(formatNumber(value, 5) ?: "—", to.symbol)
        c == null -> withUnit(formatValue(value, to), to.symbol)
        // Under one whole major unit, the two-part reading is coarse (1 cm = 0.4 in) or even
        // empty (1 mm = 0 ft): give it in the smaller part, precisely.
        c.split(value).first == 0L -> withUnit(formatNumber(value * c.minorPerMajor, 8) ?: "—", c.minor)
        else -> formatValue(value, to)
    }
    if (from !== to && left.replace(" ", "") != right.replace(" ", "")) return "$left = $right"
    val split = to.compound ?: from.compound ?: return ""
    return "${withUnit("1", split.major)} = ${withUnit(split.minorPerMajor.toString(), split.minor)}"
}

/** "12 in", but "60′" and "1°": angle signs sit against their number. */
private fun withUnit(number: String, symbol: String) = if (symbol in ANGLE_SIGNS) number + symbol else "$number $symbol"

private val ANGLE_SIGNS = setOf("°", "′", "″")

/**
 * Units read in parts, as people say them: "6 ft 2 in", "8 lb 13 oz", "5 min 30 s/km", and with a
 * [third] part "48° 51′ 24″". Values are in the major unit; the last part shows up to
 * [minorDecimals] decimals and carries into the one before when it rounds up to a whole one
 * (5 ft 11.97 in reads 6 ft 0 in). [tight] writes each number against its unit (48°), as angles are.
 */
class Compound(
    val major: String,
    val minor: String,
    val minorPerMajor: Int,
    val minorDecimals: Int = 1,
    val third: String? = null,
    val thirdPerMinor: Int = 60,
    val tight: Boolean = false,
) {
    /** The parts' names, largest first. */
    val parts: List<String> get() = listOfNotNull(major, minor, third)

    /** How many of the last part make one of each part. */
    private val perPart: List<Long>
        get() = if (third == null) listOf(minorPerMajor.toLong(), 1) else listOf(minorPerMajor.toLong() * thirdPerMinor, thirdPerMinor.toLong(), 1)

    /** Whole major units and the (rounded) minor remainder, sign applied to the major part. */
    fun split(value: Double): Pair<Long, Double> = splitAll(value).let { it[0].toLong() to (if (third == null) it[1] else it[1] + it[2] / thirdPerMinor) }

    /** Every part: whole numbers but for the last, which is rounded; the sign goes on the first. */
    fun splitAll(value: Double): List<Double> {
        val negative = value < 0
        val per = perPart
        val total = Math.round(kotlin.math.abs(value) * per[0] * pow10()) / pow10()
        val out = ArrayList<Double>()
        var rest = total
        for (i in 0 until per.size - 1) {
            var whole = kotlin.math.floor(rest / per[i] + 1e-9)
            out += whole
            rest -= whole * per[i]
            if (rest < 0) rest = 0.0
        }
        out += rest
        if (negative) out[0] = -out[0]
        return out
    }

    /** "6 ft 2 in", "48° 51′ 24″"; zero parts are left out ("3 ft"), unless all are ("0 ft"). */
    fun format(value: Double, group: (Long) -> String = { it.toString() }): String {
        if (!value.isFinite()) return "—"
        val all = splitAll(value)
        val names = parts
        val shown = all.indices.filter { all[it] != 0.0 }.ifEmpty { listOf(0) }
        return shown.joinToString(" ") { i ->
            val number = if (i == names.lastIndex) trim(all[i]) else group(all[i].toLong())
            number + (if (tight) "" else " ") + names[i]
        }
    }

    /** Typed form "6|2" or "48|51|24" (parts in order) → value in the major unit. */
    fun parse(input: String): Double {
        val typed = input.replace('−', '-').split('|')
        val per = perPart
        return typed.indices.sumOf { i -> (typed[i].toDoubleOrNull() ?: 0.0) * per[i] / per[0] }
    }

    /** A value as the typed form, for carrying a result across when units are swapped. */
    fun toInput(value: Double): String {
        if (!value.isFinite()) return "0"
        val all = splitAll(value).toMutableList()
        while (all.size > 1 && all.last() == 0.0) all.removeAt(all.lastIndex)
        return all.indices.joinToString("|") { i -> if (i == parts.lastIndex) trim(all[i]) else all[i].toLong().toString() }
    }

    /** What has been typed, written out up to the cursor, and the name of the part being typed: ("6 ft 2", " in"). */
    fun typing(input: String): Pair<String, String> {
        val typed = input.split('|')
        val gap = if (tight) "" else " "
        val before = typed.dropLast(1).mapIndexed { i, t -> t + gap + parts[i] } + typed.last()
        return before.joinToString(" ") to gap + parts[typed.lastIndex]
    }

    private fun pow10() = Math.pow(10.0, minorDecimals.toDouble())

    private fun trim(v: Double) = java.math.BigDecimal(v).setScale(minorDecimals, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros().toPlainString()
}

object Units {
    private fun u(id: String, @StringRes name: Int, symbol: String, factor: Double, group: UnitGroup? = null) =
        MeasureUnit(id, name, symbol, factor, group = group)
    private fun old(id: String, @StringRes name: Int, symbol: String, factor: Double) = MeasureUnit(id, name, symbol, factor, group = UnitGroup.Historic)

    // Prussian measures (1816), the ones most of Germany used until the metre came in 1872:
    // 1 Fuß = 139.13 Paris lines; 12 Zoll to the Fuß, 12 Fuß to the Rute.
    private const val FUSS = 0.31385354
    private const val ZOLL = FUSS / 12
    private const val RUTE = FUSS * 12
    private const val DIDOT = 0.376065e-3
    private const val CUBIC_ZOLL_L = ZOLL * ZOLL * ZOLL * 1000

    val Length = UnitCategory(
        "length", R.string.category_length,
        listOf(
            u("um", R.string.unit_um, "µm", 1e-6), u("mm", R.string.unit_mm, "mm", 0.001), u("cm", R.string.unit_cm, "cm", 0.01), u("m", R.string.unit_m, "m", 1.0),
            u("km", R.string.unit_km, "km", 1000.0), u("thou", R.string.unit_thou, "thou", 2.54e-5), u("in", R.string.unit_in, "in", 0.0254),
            u("ft", R.string.unit_ft, "ft", 0.3048), u("yd", R.string.unit_yd, "yd", 0.9144), u("mi", R.string.unit_mi, "mi", 1609.344),
            u("nmi", R.string.unit_nmi, "nmi", 1852.0),
            MeasureUnit("ftin", R.string.unit_ftin, "ft in", 0.3048, compound = Compound("ft", "in", 12)),
            u("ly", R.string.unit_ly, "ly", 9.4607304725808e15),
            // Printers' and typesetters': the DTP point (1/72 in) and its pica, the Didot point of
            // DIN 16507 and its cicero, and pixels on screen (CSS) and in a 300 dpi print file.
            u("dtppt", R.string.unit_dtp_point, "pt", 0.0254 / 72, UnitGroup.Print), u("pica", R.string.unit_pica, "pc", 0.0254 / 6, UnitGroup.Print),
            u("didot", R.string.unit_didot, "dd", DIDOT, UnitGroup.Print), u("cicero", R.string.unit_cicero, "c", DIDOT * 12, UnitGroup.Print),
            u("px", R.string.unit_px, "px", 0.0254 / 96, UnitGroup.Print), u("px300", R.string.unit_px300, "px₃₀₀", 0.0254 / 300, UnitGroup.Print),
            // Wikidata, 2026-11-03: giraffe Q15083 (height), blue whale Q42196 (length), Cologne Cathedral Q4176 and
            // Eiffel Tower Q243 (height, preferred: with antenna), equator Q23538 (length), Moon Q405 (semi-major axis)
            MeasureUnit("giraffe", R.string.unit_giraffe, "giraffe", 5.5, group = UnitGroup.Comparison, symbolDe = "Giraffe"), MeasureUnit("bluewhale", R.string.unit_bluewhale, "blue whale", 27.1, group = UnitGroup.Comparison, symbolDe = "Blauwal"),
            MeasureUnit("cologne", R.string.unit_cologne, "Cologne Cathedral", 157.0, group = UnitGroup.Comparison, symbolDe = "Kölner Dom"), MeasureUnit("eiffel", R.string.unit_eiffel, "Eiffel Tower", 330.0, group = UnitGroup.Comparison, symbolDe = "Eiffelturm"),
            MeasureUnit("equator", R.string.unit_equator, "equator", 40_075e3, group = UnitGroup.Comparison, symbolDe = "Äquator"), MeasureUnit("moon", R.string.unit_moon, "Earth–Moon", 384_400e3, group = UnitGroup.Comparison, symbolDe = "Erde–Mond"),
            old("hand", R.string.unit_hand, "hh", 0.1016), old("ftm", R.string.unit_ftm, "ftm", 1.8288),
            old("rod", R.string.unit_rod, "rd", 5.0292), old("ch", R.string.unit_ch, "ch", 20.1168),
            old("fur", R.string.unit_fur, "fur", 201.168), old("lea", R.string.unit_lea, "lea", 4828.032),
            old("zoll", R.string.unit_zoll, "Zoll", ZOLL), old("fuss", R.string.unit_fuss, "Fuß", FUSS),
            old("elle", R.string.unit_elle, "Elle", ZOLL * 25.5), old("klafter", R.string.unit_klafter, "Klafter", FUSS * 6),
            old("rute", R.string.unit_rute, "Rute", RUTE), old("meile", R.string.unit_meile, "Meile", RUTE * 2000),
        ),
        "km", "mi",
    )

    val Mass = UnitCategory(
        "mass", R.string.category_mass,
        listOf(
            u("ug", R.string.unit_ug, "µg", 1e-9), u("mg", R.string.unit_mg, "mg", 1e-6), u("g", R.string.unit_g, "g", 0.001), u("kg", R.string.unit_kg, "kg", 1.0),
            u("t", R.string.unit_t, "t", 1000.0), u("ct", R.string.unit_ct, "ct", 0.0002), u("gr", R.string.unit_gr, "gr", 6.479891e-5),
            u("dr", R.string.unit_dr, "dr", 0.0017718451953125), u("oz", R.string.unit_oz, "oz", 0.028349523125),
            u("ozt", R.string.unit_ozt, "oz t", 0.0311034768), u("lb", R.string.unit_lb, "lb", 0.45359237),
            u("st", R.string.unit_st, "st", 6.35029318), u("cwt", R.string.unit_cwt, "cwt", 50.80234544),
            u("uscwt", R.string.unit_uscwt, "cwt US", 45.359237), u("lt", R.string.unit_lt, "long tn", 1016.0469088),
            u("sht", R.string.unit_sht, "sh tn", 907.18474),
            MeasureUnit("lboz", R.string.unit_lboz, "lb oz", 0.45359237, compound = Compound("lb", "oz", 16)),
            MeasureUnit("stlb", R.string.unit_stlb, "st lb", 6.35029318, compound = Compound("st", "lb", 14)),
            // de.wikipedia, 2026-11-03: VW Käfer rev. 271179822 (Leergewicht, Limousine 1300: 800 kg),
            // Afrikanischer Elefant rev. 271663503 (Maximalgewicht für Bullen 6048 kg), Blauwal rev. 269212801
            // (antarktische Blauwale: Durchschnittsgewicht 75 bis 150 t); Eiffel Tower: Wikidata Q243 (mass)
            MeasureUnit("beetle", R.string.unit_beetle, "VW Beetle", 800.0, group = UnitGroup.Comparison, symbolDe = "VW Käfer"), MeasureUnit("elephant", R.string.unit_elephant, "elephant", 6048.0, group = UnitGroup.Comparison, symbolDe = "Elefant"),
            MeasureUnit("bluewhale", R.string.unit_bluewhale, "blue whale", 150e3, group = UnitGroup.Comparison, symbolDe = "Blauwal"),
            MeasureUnit("eiffel", R.string.unit_eiffel, "Eiffel Tower", 10_100e3, group = UnitGroup.Comparison, symbolDe = "Eiffelturm"),
            // The customs-union pound of 1858: half a kilogram, 30 Lot.
            old("lot", R.string.unit_lot, "Lot", 0.5 / 30), old("pfund", R.string.unit_pfund, "Pfd", 0.5),
            old("ztr", R.string.unit_ztr, "Ztr", 50.0), old("dz", R.string.unit_dz, "dz", 100.0),
        ),
        "kg", "lb",
    )

    val Temperature = UnitCategory(
        "temperature", R.string.category_temperature,
        listOf(
            MeasureUnit("c", R.string.unit_c, "°C", toBaseFn = { it + 273.15 }, fromBaseFn = { it - 273.15 }),
            MeasureUnit("f", R.string.unit_f, "°F", toBaseFn = { (it - 32) * 5 / 9 + 273.15 }, fromBaseFn = { (it - 273.15) * 9 / 5 + 32 }),
            MeasureUnit("k", R.string.unit_k, "K"),
            MeasureUnit("r", R.string.unit_r, "°R", 5.0 / 9),
            MeasureUnit("re", R.string.unit_re, "°Ré", toBaseFn = { it * 5 / 4 + 273.15 }, fromBaseFn = { (it - 273.15) * 4 / 5 }, group = UnitGroup.Historic),
        ),
        "c", "f",
    )

    fun temperatureFormula(from: MeasureUnit, to: MeasureUnit): String = when (from.id + ">" + to.id) {
        "c>f" -> "°F = °C × 9/5 + 32"
        "f>c" -> "°C = (°F − 32) × 5/9"
        "c>k" -> "K = °C + 273.15"
        "k>c" -> "°C = K − 273.15"
        "f>k" -> "K = (°F − 32) × 5/9 + 273.15"
        "k>f" -> "°F = (K − 273.15) × 9/5 + 32"
        "c>r" -> "°R = (°C + 273.15) × 9/5"
        "r>c" -> "°C = °R × 5/9 − 273.15"
        "f>r" -> "°R = °F + 459.67"
        "r>f" -> "°F = °R − 459.67"
        "c>re" -> "°Ré = °C × 4/5"
        "re>c" -> "°C = °Ré × 5/4"
        "f>re" -> "°Ré = (°F − 32) × 4/9"
        "re>f" -> "°F = °Ré × 9/4 + 32"
        "k>re" -> "°Ré = (K − 273.15) × 4/5"
        "re>k" -> "K = °Ré × 5/4 + 273.15"
        "r>re" -> "°Ré = (°R − 491.67) × 4/9"
        "re>r" -> "°R = °Ré × 9/4 + 491.67"
        else -> ""
    }

    private val MET = UnitGroup.Metric
    private val UK = UnitGroup.UK
    private val US = UnitGroup.US
    private val IUS = UnitGroup.ImperialAndUS

    val Volume = UnitCategory(
        "volume", R.string.category_volume,
        listOf(
            u("ml", R.string.unit_ml, "ml", 0.001, MET), u("cm3", R.string.unit_cm3, "cm³", 0.001, MET), u("cl", R.string.unit_cl, "cl", 0.01, MET),
            u("dl", R.string.unit_dl, "dl", 0.1, MET), u("l", R.string.unit_l, "l", 1.0, MET), u("m3", R.string.unit_m3, "m³", 1000.0, MET),
            // British kitchens measure in metric spoons and cups; old recipes in the imperial cup (½ pint).
            u("uktsp", R.string.unit_uktsp, "tsp UK", 0.005, UK), u("dsp", R.string.unit_dsp, "dsp", 0.01, UK),
            u("uktbsp", R.string.unit_uktbsp, "tbsp UK", 0.015, UK), u("mcup", R.string.unit_mcup, "cup metric", 0.25, UK),
            u("ukcup", R.string.unit_ukcup, "cup UK", 0.284130625, UK),
            u("ukfloz", R.string.unit_ukfloz, "fl oz UK", 0.0284130625, UK), u("ukgi", R.string.unit_ukgi, "gi UK", 0.1420653125, UK),
            u("ukpt", R.string.unit_ukpt, "pt UK", 0.56826125, UK), u("ukqt", R.string.unit_ukqt, "qt UK", 1.1365225, UK),
            u("ukgal", R.string.unit_ukgal, "gal UK", 4.54609, UK),
            u("tsp", R.string.unit_tsp, "tsp", 0.00492892159375, US), u("tbsp", R.string.unit_tbsp, "tbsp", 0.01478676478125, US),
            u("floz", R.string.unit_floz, "fl oz", 0.0295735295625, US), u("cup", R.string.unit_cup, "cup", 0.2365882365, US),
            u("pt", R.string.unit_pt, "pt", 0.473176473, US), u("qt", R.string.unit_qt, "qt", 0.946352946, US),
            u("gal", R.string.unit_gal, "gal", 3.785411784, US), u("bbl", R.string.unit_bbl, "bbl", 158.987294928, US),
            u("in3", R.string.unit_in3, "in³", 0.016387064, IUS), u("ft3", R.string.unit_ft3, "ft³", 28.316846592, IUS),
            // de.wikipedia "Badewanne" rev. 269075462 ("Im Durchschnitt fassen Badewannen um die 150 Liter");
            // en.wikipedia "Olympic-size swimming pool" rev. 1347174103 (2,500,000 L at a nominal depth of 2 m);
            // Lake Constance: Wikidata Q4127 (volume 48 km³)
            MeasureUnit("bathtub", R.string.unit_bathtub, "bathtub", 150.0, group = UnitGroup.Comparison, symbolDe = "Badewanne"), MeasureUnit("pool", R.string.unit_pool, "Olympic pool", 2.5e6, group = UnitGroup.Comparison, symbolDe = "Olympiabecken"), MeasureUnit("constance", R.string.unit_constance, "Lake Constance", 48e12, group = UnitGroup.Comparison, symbolDe = "Bodensee"),
            old("pk", R.string.unit_pk, "pk", 9.09218), old("bu", R.string.unit_bu, "bu", 36.36872),
            old("mass", R.string.unit_mass, "Maß", 1.069),
            // Prussian, from the Zoll: 64 cubic Zoll to the Quart, 60 Quart to the Eimer, 3072 to the Scheffel.
            old("quart", R.string.unit_quart, "Quart", CUBIC_ZOLL_L * 64), old("eimer", R.string.unit_eimer, "Eimer", CUBIC_ZOLL_L * 64 * 60),
            old("scheffel", R.string.unit_scheffel, "Scheffel", CUBIC_ZOLL_L * 3072),
        ),
        "l", "gal",
    )

    val Speed = UnitCategory(
        "speed", R.string.category_speed,
        listOf(
            u("mps", R.string.unit_mps, "m/s", 1.0), u("kmh", R.string.unit_kmh, "km/h", 1 / 3.6),
            u("mph", R.string.unit_mph, "mph", 0.44704), u("kn", R.string.unit_kn, "kn", 1852.0 / 3600),
            u("fps", R.string.unit_fps, "ft/s", 0.3048), u("fpm", R.string.unit_fpm, "ft/min", 0.00508),
            // A runner's pace, typed and read in minutes and seconds: 5:30 per km is 10.9 km/h.
            MeasureUnit("pacekm", R.string.unit_pace_km, "min/km", 1000.0 / 60, compound = Compound("min", "s/km", 60), reciprocal = true),
            MeasureUnit("pacemi", R.string.unit_pace_mi, "min/mi", 1609.344 / 60, compound = Compound("min", "s/mi", 60), reciprocal = true),
        ),
        "kmh", "mph",
    )

    /** In litres per 100 km; the others are distance per volume, so upside down to it. */
    val Fuel = UnitCategory(
        "fuel", R.string.category_fuel,
        listOf(
            u("l100km", R.string.unit_l100km, "l/100 km", 1.0),
            MeasureUnit("kml", R.string.unit_kml, "km/l", 100.0, reciprocal = true),
            MeasureUnit("mpg", R.string.unit_mpg, "mpg", 100 * 3.785411784 / 1.609344, reciprocal = true),
            MeasureUnit("mpguk", R.string.unit_mpguk, "mpg UK", 100 * 4.54609 / 1.609344, reciprocal = true),
        ),
        "l100km", "mpg",
    )

    val Area = UnitCategory(
        "area", R.string.category_area,
        listOf(
            u("mm2", R.string.unit_mm2, "mm²", 1e-6), u("cm2", R.string.unit_cm2, "cm²", 1e-4), u("m2", R.string.unit_m2, "m²", 1.0), u("a", R.string.unit_a, "a", 100.0),
            u("ha", R.string.unit_ha, "ha", 1e4), u("km2", R.string.unit_km2, "km²", 1e6), u("in2", R.string.unit_in2, "in²", 0.00064516),
            u("ft2", R.string.unit_ft2, "ft²", 0.09290304), u("yd2", R.string.unit_yd2, "yd²", 0.83612736),
            u("ac", R.string.unit_ac, "ac", 4046.8564224), u("mi2", R.string.unit_mi2, "mi²", 2589988.110336),
            // a pitch of 105 × 68 m, as FIFA and the DFB recommend; Saarland as Wikidata has it (Q1201), as in the almanac
            // A4 per ISO 216; a doubles court per the ITF Rules of Tennis; a handball court per the IHF rules
            MeasureUnit("a4sheet", R.string.unit_a4sheet, "A4 sheet", 0.210 * 0.297, group = UnitGroup.Comparison, symbolDe = "A4-Blatt"),
            MeasureUnit("tennis", R.string.unit_tennis, "tennis court", 23.77 * 10.97, group = UnitGroup.Comparison, symbolDe = "Tennisplatz"),
            MeasureUnit("handball", R.string.unit_handball, "handball court", 40.0 * 20, group = UnitGroup.Comparison, symbolDe = "Handballfeld"),
            MeasureUnit("pitch", R.string.unit_pitch, "pitch", 105.0 * 68, group = UnitGroup.Comparison, symbolDe = "Fußballfeld"),
            // areas as Wikidata has them (preferred value where there are several), 2026-11-03:
            // Vatican Q237, Lake Constance Q4127, Berlin Q64, Saarland Q1201, Luxembourg Q32, Wales Q25, Germany Q183
            MeasureUnit("vatican", R.string.unit_vatican, "Vatican", 0.49e6, group = UnitGroup.Comparison, symbolDe = "Vatikanstadt"),
            MeasureUnit("constance", R.string.unit_constance, "Lake Constance", 536e6, group = UnitGroup.Comparison, symbolDe = "Bodensee"),
            MeasureUnit("berlin", R.string.unit_berlin, "Berlin", 891.12e6, group = UnitGroup.Comparison),
            MeasureUnit("saarland", R.string.unit_saarland, "Saarland", 2570e6, group = UnitGroup.Comparison),
            MeasureUnit("luxembourg", R.string.unit_luxembourg, "Luxembourg", 2593.05e6, group = UnitGroup.Comparison, symbolDe = "Luxemburg"),
            MeasureUnit("wales", R.string.unit_wales, "Wales", 21218e6, group = UnitGroup.Comparison),
            MeasureUnit("germany", R.string.unit_germany, "Germany", 357587.77e6, group = UnitGroup.Comparison, symbolDe = "Deutschland"),
            old("rd2", R.string.unit_rd2, "rd²", 25.29285264), old("rood", R.string.unit_rood, "ro", 1011.7141056),
            old("qrute", R.string.unit_qrute, "□Rute", RUTE * RUTE), old("morgen", R.string.unit_morgen, "Morgen", RUTE * RUTE * 180),
            old("tagwerk", R.string.unit_tagwerk, "Tagwerk", 3407.27), old("joch", R.string.unit_joch, "Joch", 5754.64),
        ),
        "m2", "ft2",
    )

    val Time = UnitCategory(
        "time", R.string.category_time,
        listOf(
            u("ms", R.string.unit_ms, "ms", 0.001), u("s", R.string.unit_s, "s", 1.0), u("min", R.string.unit_min, "min", 60.0),
            u("h", R.string.unit_h, "h", 3600.0), u("d", R.string.unit_d, "d", 86400.0), u("wk", R.string.unit_wk, "wk", 604800.0),
            u("fn", R.string.unit_fn, "fn", 1209600.0), u("yr", R.string.unit_yr, "yr", 31536000.0),
            u("dec", R.string.unit_dec, "dec", 315360000.0), u("cent", R.string.unit_cent, "c.", 3153600000.0),
        ),
        "h", "min",
    )

    val Data = UnitCategory(
        "data", R.string.category_data,
        listOf(
            u("b", R.string.unit_b, "B", 1.0), u("kb", R.string.unit_kb, "kB", 1e3), u("mb", R.string.unit_mb, "MB", 1e6),
            u("gb", R.string.unit_gb, "GB", 1e9), u("tb", R.string.unit_tb, "TB", 1e12), u("pb", R.string.unit_pb, "PB", 1e15), u("kib", R.string.unit_kib, "KiB", 1024.0),
            u("mib", R.string.unit_mib, "MiB", 1048576.0), u("gib", R.string.unit_gib, "GiB", 1073741824.0),
            u("tib", R.string.unit_tib, "TiB", 1099511627776.0),
            u("bit", R.string.unit_bit, "bit", 0.125), u("kbit", R.string.unit_kbit, "kbit", 125.0),
            u("mbit", R.string.unit_mbit, "Mbit", 1.25e5), u("gbit", R.string.unit_gbit, "Gbit", 1.25e8),
        ),
        "gb", "gib",
    )

    val Energy = UnitCategory(
        "energy", R.string.category_energy,
        listOf(
            u("j", R.string.unit_j, "J", 1.0), u("kj", R.string.unit_kj, "kJ", 1000.0), u("cal", R.string.unit_cal, "cal", 4.184),
            u("kcal", R.string.unit_kcal, "kcal", 4184.0), u("wh", R.string.unit_wh, "Wh", 3600.0), u("kwh", R.string.unit_kwh, "kWh", 3.6e6),
            u("ev", R.string.unit_ev, "eV", 1.602176634e-19), u("btu", R.string.unit_btu, "BTU", 1055.05585262),
            u("thm", R.string.unit_thm, "thm UK", 105505585.262), u("ftlbf", R.string.unit_ftlbf, "ft·lbf", 1.3558179483314004),
            old("erg", R.string.unit_erg, "erg", 1e-7),
        ),
        "kcal", "kj",
    )

    val Power = UnitCategory(
        "power", R.string.category_power,
        listOf(
            u("w", R.string.unit_w, "W", 1.0), u("kw", R.string.unit_kw, "kW", 1000.0), u("mw", R.string.unit_mw, "MW", 1e6),
            u("hp", R.string.unit_hp, "hp", 745.69987158227022), u("ps", R.string.unit_ps, "PS", 735.49875),
            u("btuh", R.string.unit_btuh, "BTU/h", 1055.05585262 / 3600), u("kcalh", R.string.unit_kcalh, "kcal/h", 4184.0 / 3600),
            u("ftlbfs", R.string.unit_ftlbfs, "ft·lbf/s", 1.3558179483314004),
        ),
        "kw", "hp",
    )

    val Pressure = UnitCategory(
        "pressure", R.string.category_pressure,
        listOf(
            u("pa", R.string.unit_pa, "Pa", 1.0), u("hpa", R.string.unit_hpa, "hPa", 100.0), u("mbar", R.string.unit_mbar, "mbar", 100.0),
            u("kpa", R.string.unit_kpa, "kPa", 1000.0), u("bar", R.string.unit_bar, "bar", 1e5), u("psi", R.string.unit_psi, "psi", 6894.757293168),
            u("atm", R.string.unit_atm, "atm", 101325.0), u("mmhg", R.string.unit_mmhg, "mmHg", 133.322387415),
            u("inhg", R.string.unit_inhg, "inHg", 3386.388640341), u("at", R.string.unit_at, "at", 98066.5),
            old("torr", R.string.unit_torr, "Torr", 101325.0 / 760),
        ),
        "bar", "psi",
    )

    // Pound-force at standard gravity, as Frink and the torque wrenches have it.
    private const val LBF_M = 0.45359237 * 9.80665

    val Torque = UnitCategory(
        "torque", R.string.category_torque,
        listOf(
            u("nm", R.string.unit_nm, "N·m", 1.0), u("lbft", R.string.unit_lbft, "lbf·ft", LBF_M * 0.3048),
            u("lbin", R.string.unit_lbin, "lbf·in", LBF_M * 0.0254), u("kgfm", R.string.unit_kgfm, "kgf·m", 9.80665),
        ),
        "nm", "lbft",
    )

    /** In degrees; degrees, minutes and seconds are typed and read as such (48° 51′ 24″). */
    val Angle = UnitCategory(
        "angle", R.string.category_angle,
        listOf(
            u("deg", R.string.unit_deg, "°", 1.0),
            MeasureUnit("dms", R.string.unit_dms, "° ′ ″", 1.0, compound = Compound("°", "′", 60, minorDecimals = 2, third = "″", thirdPerMinor = 60, tight = true)),
            u("arcmin", R.string.unit_arcmin, "′", 1.0 / 60), u("arcsec", R.string.unit_arcsec, "″", 1.0 / 3600),
            u("rad", R.string.unit_rad, "rad", 180 / Math.PI), u("grad", R.string.unit_grad, "gon", 0.9),
            u("turn", R.string.unit_turn, "tr", 360.0), u("mil", R.string.unit_mil, "mil", 360.0 / 6400),
        ),
        "deg", "dms",
    )

    val all = listOf(Length, Mass, Temperature, Volume, Speed, Fuel, Area, Time, Data, Energy, Power, Pressure, Torque, Angle)

    /**
     * Number systems, a category of its own: whole numbers typed in one and read in another, worked
     * out by [NumberSystems] rather than by factors. Not among [all], which home's search reads units from.
     */
    val Bases = UnitCategory(
        "bases", R.string.category_bases,
        NumberSystem.entries.map { MeasureUnit(it.id, it.label, it.id) },
        "dec", "hex",
    )

    fun category(id: String?) = all.firstOrNull { it.id == id }
}
