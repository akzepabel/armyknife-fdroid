package de.akzepabel.armyknife.tools.lookup

/**
 * The Beaufort scale as the WMO defines it: each force's lowest wind speed in km/h, knots and m/s
 * (the next force's lowest is its limit), and the waves it raises in the open sea, probable and
 * highest, in metres. Names and descriptions are string arrays, index = force.
 */
object Beaufort {
    const val MAX = 12
    private val kmh = intArrayOf(0, 1, 6, 12, 20, 29, 39, 50, 62, 75, 89, 103, 118)
    private val knots = intArrayOf(0, 1, 4, 7, 11, 17, 22, 28, 34, 41, 48, 56, 64)
    private val ms = doubleArrayOf(0.0, 0.3, 1.6, 3.4, 5.5, 8.0, 10.8, 13.9, 17.2, 20.8, 24.5, 28.5, 32.7)
    private val waves = doubleArrayOf(0.0, 0.1, 0.2, 0.6, 1.0, 2.0, 3.0, 4.0, 5.5, 7.0, 9.0, 11.5, 14.0)
    private val wavesMax = doubleArrayOf(0.0, 0.1, 0.3, 1.0, 1.5, 2.5, 4.0, 5.5, 7.5, 10.0, 12.5, 16.0, 16.0)

    /** [force]'s range in km/h: from, to (null for 12, which has no top). */
    fun kmh(force: Int): Pair<Int, Int?> = kmh[force] to kmh.getOrNull(force + 1)?.minus(1)

    fun knots(force: Int): Pair<Int, Int?> = knots[force] to knots.getOrNull(force + 1)?.minus(1)

    fun ms(force: Int): Pair<Double, Double?> = ms[force] to ms.getOrNull(force + 1)?.minus(0.1)

    /** Probable and highest waves in the open sea, in metres; near the coast and on lakes they stay lower. */
    fun waves(force: Int): Pair<Double, Double> = waves[force] to wavesMax[force]

    /** The force of a wind of [metresPerSecond]. */
    fun forceOf(metresPerSecond: Double): Int = ms.indexOfLast { metresPerSecond >= it - 0.05 }.coerceIn(0, MAX)

    private val Query = Regex("""^\s*(?:(bft|beaufort|windstärke|windstaerke|force)\s*)?(\d+(?:[.,]\d+)?)\s*(km/?h|kmh|kn|kts?|knots?|knoten|m/?s|mph|bft|beaufort)?\s*$""", RegexOption.IGNORE_CASE)

    /**
     * The force a search means: "6 Bft", "Bft 6", "30 km/h", "15 kn", "8 m/s", "20 mph"; a bare
     * number up to 12 is a force, a larger one km/h. Null when it isn't a wind speed.
     */
    fun parse(text: String): Int? {
        val m = Query.matchEntire(text) ?: return null
        val n = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = m.groupValues[3].lowercase()
        val force = m.groupValues[1].isNotEmpty() || unit == "bft" || unit == "beaufort"
        return when {
            force -> n.toInt().takeIf { n == n.toInt().toDouble() && it in 0..MAX }
            unit.startsWith("km") -> forceOf(n / 3.6)
            unit.startsWith("k") -> forceOf(n * 0.514444)
            unit.startsWith("m/") || unit == "ms" -> forceOf(n)
            unit == "mph" -> forceOf(n * 0.44704)
            n <= MAX && n == n.toInt().toDouble() -> n.toInt()
            else -> forceOf(n / 3.6)
        }
    }
}
