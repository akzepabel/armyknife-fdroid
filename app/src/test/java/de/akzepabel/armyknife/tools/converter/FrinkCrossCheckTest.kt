package de.akzepabel.armyknife.tools.converter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File

/**
 * Checks every unit's factor against Frink's units file (https://frinklang.org/frinkdata/units.txt),
 * a well-sourced units database: a typo in a factor shows up as a mismatch here. Gradle fetches
 * the file into build/; without it (offline) the test is skipped.
 *
 * [frink] maps each unit to the Frink expression for what we mean by it. Where Frink's plain name
 * means something else (its fathom is in US survey feet, ours is the international one), the
 * expression says which variant and the comment says why. Units Frink does not know are listed in
 * [unchecked] with where their value comes from; every unit has to be in one of the two.
 */
class FrinkCrossCheckTest {
    private val frink = mapOf(
        "length" to mapOf(
            "um" to "micrometer", "mm" to "mm", "cm" to "cm", "m" to "m", "km" to "km", "thou" to "thou", "in" to "inch", "ft" to "foot",
            "yd" to "yard", "mi" to "mile", "nmi" to "nauticalmile", "ftin" to "foot", "ly" to "lightyear", "hand" to "hand",
            "dtppt" to "computerpoint", "pica" to "computerpica", "didot" to "didotpoint", "cicero" to "cicero",
            "px" to "1/96 inch", "px300" to "1/300 inch",
            // Frink's fathom, rod, chain, furlong and league are in US survey feet (retired by NIST in 2023);
            // British measure, and ours, is in international feet: Frink's "int" variants.
            "ftm" to "intfathom", "rod" to "introd", "ch" to "intchain", "fur" to "intfurlong", "lea" to "intleague",
        ),
        "mass" to mapOf(
            "ug" to "microgram", "mg" to "mg", "g" to "gram", "kg" to "kg", "t" to "tonne", "ct" to "carat", "gr" to "grain", "dr" to "dram",
            "oz" to "ounce", "ozt" to "troyounce", "lb" to "pound", "st" to "stone", "cwt" to "brhundredweight",
            "uscwt" to "hundredweight", "lt" to "longton", "sht" to "shortton", "lboz" to "pound", "stlb" to "stone",
        ),
        // °C, °F and °Ré have an offset; their formulas are tested in UnitsTest.
        "temperature" to mapOf("k" to "K", "r" to "degreesrankine"),
        "volume" to mapOf(
            "ml" to "ml", "cm3" to "cc", "cl" to "cl", "dl" to "dl", "l" to "liter", "m3" to "m^3", "in3" to "inch^3", "ft3" to "foot^3", "tsp" to "teaspoon",
            "tbsp" to "tablespoon", "floz" to "floz", "cup" to "cup", "pt" to "pint", "qt" to "quart", "gal" to "gallon",
            "uktsp" to "brteaspoon", "dsp" to "dessertspoon", "uktbsp" to "brtablespoon", "mcup" to "metriccup",
            "ukcup" to "brcup", "ukfloz" to "brfloz", "ukgi" to "brgill", "ukpt" to "brpint", "ukqt" to "brquart", "ukgal" to "brgallon",
            "bbl" to "oilbarrel", "pk" to "brpeck", "bu" to "brbushel",
        ),
        "speed" to mapOf(
            "mps" to "m/s", "kmh" to "km/hour", "mph" to "mph", "kn" to "knot", "fps" to "foot/s", "fpm" to "foot/minute",
            // A pace is upside down: one minute per km is the speed 1/(minute/km).
            "pacekm" to "1/(minute/km)", "pacemi" to "1/(minute/mile)",
        ),
        // Base l/100 km; distance per volume upside down, as above. Frink's plain gallon is the US one.
        "fuel" to mapOf(
            "l100km" to "liter/(100 km)", "kml" to "1/(km/liter)", "mpg" to "1/mpg", "mpguk" to "1/(mile/brgallon)",
        ),
        "area" to mapOf(
            "mm2" to "mm^2", "cm2" to "cm^2", "m2" to "m^2", "a" to "are", "ha" to "hectare", "km2" to "km^2", "in2" to "inch^2",
            "ft2" to "foot^2", "yd2" to "yard^2", "ac" to "intacre", "mi2" to "mile^2", "rd2" to "introd^2", "rood" to "1/4 intacre", // international feet, as above
        ),
        "time" to mapOf(
            "ms" to "ms", "s" to "s", "min" to "minute", "h" to "hour", "d" to "day", "wk" to "week", "fn" to "fortnight",
            "yr" to "commonyear", "dec" to "10 commonyear", "cent" to "100 commonyear",
        ),
        "data" to mapOf(
            "b" to "byte", "kb" to "kilobyte", "mb" to "megabyte", "gb" to "gigabyte", "tb" to "terabyte", "pb" to "petabyte", "kib" to "kibibyte",
            "mib" to "mebibyte", "gib" to "gibibyte", "tib" to "tebibyte", "bit" to "bit", "kbit" to "kilobit",
            "mbit" to "megabit", "gbit" to "gigabit",
        ),
        "energy" to mapOf(
            // Food labels' calorie is the thermochemical one (4.184 J); Frink's plain calorie is the IT one.
            // Our therm is the UK one, 100 000 BTU; Frink's plain therm is the US one.
            "j" to "J", "kj" to "kJ", "cal" to "cal_th", "kcal" to "kilocal_th", "wh" to "Wh", "kwh" to "kWh",
            "ev" to "eV", "btu" to "BTU", "thm" to "100000 BTU", "ftlbf" to "foot lbf", "erg" to "erg",
        ),
        "power" to mapOf(
            "w" to "W", "kw" to "kW", "mw" to "MW", "hp" to "horsepower", "ps" to "metrichorsepower", "btuh" to "BTU/hour",
            "kcalh" to "kilocal_th/hour", "ftlbfs" to "foot lbf/s",
        ),
        "pressure" to mapOf(
            "pa" to "Pa", "hpa" to "hPa", "mbar" to "mbar", "kpa" to "kPa", "bar" to "bar", "psi" to "psi", "atm" to "atm",
            "mmhg" to "mmHg", "inhg" to "inHg", "at" to "at", "torr" to "torr",
        ),
        // Frink's lbf and kgf are at standard gravity, as ours.
        "torque" to mapOf("nm" to "N m", "lbft" to "lbf foot", "lbin" to "lbf inch", "kgfm" to "kgf m"),
        // Frink's "mil" is a thousandth of an inch; the NATO mil is 1/6400 of a circle.
        "angle" to mapOf(
            "deg" to "degree", "dms" to "degree", "arcmin" to "arcminute", "arcsec" to "arcsecond", "rad" to "radian",
            "grad" to "gon", "turn" to "turn", "mil" to "1/6400 circle",
        ),
    )

    /** Units Frink has no entry for, and why their factors can be trusted anyway. */
    private val unchecked = mapOf(
        "length" to setOf("zoll", "fuss", "elle", "klafter", "rute", "meile", // Prussian, all from the 1816 Fuß
            "giraffe", "bluewhale", "cologne", "eiffel", "equator", "moon"), // yardsticks: Wikidata
        "mass" to setOf("lot", "pfund", "ztr", "dz", // defined in grams (1858 customs pound = 500 g)
            "beetle", "elephant", "bluewhale", "eiffel"), // yardsticks: de.wikipedia, Wikidata
        "temperature" to setOf("c", "f", "re"), // offset scales, see above
        "volume" to setOf("mass", "quart", "eimer", "scheffel", // Bavarian Maß; Prussian, from the Zoll
            "bathtub", "pool", "constance"), // yardsticks: de/en.wikipedia, Wikidata
        "area" to setOf("qrute", "morgen", "tagwerk", "joch", "pitch", "saarland", // Prussian from the Rute; Bavarian, Austrian; 105 × 68 m, Wikidata
            "a4sheet", "tennis", "handball", "vatican", "constance", "berlin", "luxembourg", "wales", "germany"), // ISO 216, ITF, IHF; Wikidata
    )

    /** Each category's base unit (the one with factor 1) in Frink. */
    private val base = mapOf(
        "length" to "m", "mass" to "kg", "temperature" to "K", "volume" to "liter", "speed" to "m/s", "area" to "m^2",
        "time" to "s", "data" to "byte", "energy" to "J", "power" to "W", "pressure" to "Pa",
        "fuel" to "liter/(100 km)", "torque" to "N m", "angle" to "degree",
    )

    @Test fun everyUnitIsCheckedOrAccountedFor() {
        for (cat in Units.all) {
            val known = frink[cat.id].orEmpty().keys + unchecked[cat.id].orEmpty()
            assertEquals(cat.id, cat.units.map { it.id }.toSet(), known)
            assertTrue(cat.id, cat.id in base)
        }
    }

    @Test fun factorsMatchFrink() {
        val path = System.getProperty("frink.units")
        val file = path?.let(::File)
        assumeTrue("Frink's units.txt not available (offline?): $path", file != null && file.isFile)
        val db = FrinkUnits(file!!.readText())
        val mismatches = mutableListOf<String>()
        for (cat in Units.all) {
            val baseValue = db.eval(base.getValue(cat.id))
            for ((id, expr) in frink[cat.id].orEmpty()) {
                val ours = cat.unit(id)!!.toBase(1.0)
                val theirs = runCatching { db.eval(expr) / baseValue }.getOrElse {
                    mismatches += "${cat.id}/$id: Frink can't evaluate \"$expr\": ${it.message}"
                    continue
                }
                if (kotlin.math.abs(ours / theirs - 1) > 1e-9) mismatches += "${cat.id}/$id: ours $ours, Frink \"$expr\" = $theirs"
            }
        }
        assertTrue(mismatches.joinToString("\n", prefix = "\n"), mismatches.isEmpty())
    }
}

/**
 * Just enough of Frink's units file to get numbers out: `name := expr` units, `name :- expr` and
 * `name ::- expr` prefixes (the latter also usable alone), `dimension =!= name` base units (1).
 * Dimensions are ignored, as every check divides by its category's base. Implicit multiplication
 * (a space) has the same precedence as `*`; `ee` is an exact exponent, the same number to us.
 */
class FrinkUnits(text: String) {
    private val units = HashMap<String, String>()
    private val prefixes = HashMap<String, String>()
    private val standalone = HashSet<String>()
    private val cache = HashMap<String, Double>()

    init {
        val source = text.replace(Regex("""/\*.*?\*/""", RegexOption.DOT_MATCHES_ALL), "")
        val name = """[A-Za-z_][A-Za-z0-9_]*"""
        val def = Regex("""^($name)\s*(:=|::-|:-)\s*(.+)$""")
        val baseDef = Regex("""^$name\s*=!=\s*($name)""")
        for (raw in source.lines()) {
            val line = raw.substringBefore("//").trim()
            baseDef.find(line)?.let { units[it.groupValues[1]] = "1"; return@let }
            val m = def.find(line) ?: continue
            val (n, op, expr) = m.destructured
            when (op) {
                ":=" -> units[n] = expr.trim()
                ":-" -> prefixes[n] = expr.trim()
                else -> { prefixes[n] = expr.trim(); standalone += n }
            }
        }
    }

    fun eval(expr: String): Double = Parser(tokenize(expr)).run { expression().also { check(done) { "trailing input in \"$expr\"" } } }

    private fun lookup(token: String, depth: Int = 0): Double {
        cache[token]?.let { return it }
        check(depth < 60) { "definition loop at $token" }
        val value = units[token]?.let(::eval)
            ?: standalone.takeIf { token in it }?.let { eval(prefixes.getValue(token)) }
            ?: prefixes.keys.filter { token.startsWith(it) && token.length > it.length }.sortedByDescending { it.length }
                .firstNotNullOfOrNull { p -> runCatching { eval(prefixes.getValue(p)) * lookup(token.removePrefix(p), depth + 1) }.getOrNull() }
            ?: token.takeIf { it.endsWith("s") && it.length > 2 }?.let { lookup(it.dropLast(1), depth + 1) }
            ?: error("unknown unit $token")
        cache[token] = value
        return value
    }

    private fun tokenize(s: String): List<String> =
        Regex("""\d+(?:\.\d*)?(?:ee-?\d+|e-?\d+)?|\.\d+|[A-Za-z_][A-Za-z0-9_]*|[-+*/^()]""").findAll(s).map { it.value }.toList()

    private inner class Parser(private val tokens: List<String>) {
        private var i = 0
        val done get() = i == tokens.size
        private fun peek() = tokens.getOrNull(i)

        fun expression(): Double {
            var v = term()
            while (peek() == "+" || peek() == "-") v = if (tokens[i++] == "+") v + term() else v - term()
            return v
        }

        private fun term(): Double {
            var v = unary()
            while (true) {
                val t = peek() ?: break
                v = when {
                    t == "*" -> { i++; v * unary() }
                    t == "/" -> { i++; v / unary() }
                    t == "(" || t[0].isLetterOrDigit() || t[0] == '.' || t[0] == '_' -> v * unary()
                    else -> break
                }
            }
            return v
        }

        private fun unary(): Double = if (peek() == "-") { i++; -unary() } else power()

        private fun power(): Double {
            val b = atom()
            if (peek() != "^") return b
            i++
            return Math.pow(b, unary())
        }

        private fun atom(): Double {
            val t = tokens.getOrNull(i++) ?: error("unexpected end")
            return when {
                t == "(" -> expression().also { check(tokens.getOrNull(i++) == ")") { "missing )" } }
                t[0].isDigit() || t[0] == '.' -> t.replace("ee", "e").toDouble()
                t[0].isLetter() || t[0] == '_' -> lookup(t)
                else -> error("unexpected $t")
            }
        }
    }
}
