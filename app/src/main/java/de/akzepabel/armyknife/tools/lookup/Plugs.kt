package de.akzepabel.armyknife.tools.lookup

import android.content.Context

/**
 * A country's sockets: the plug types (IEC letters A–O), the household voltage (Brazil has two)
 * and the frequency. From English Wikipedia's "Mains electricity by country" (data/lookup/build_plugs.py).
 */
data class Power(val iso: String, val plugs: List<Char>, val volts: List<Int>, val hertz: List<Int>) {
    /**
     * The kinds of socket in the walls: [plugs] less the Europlug (C), which is a plug only and
     * goes into the round-pin sockets (E, F, J, K, L, N).
     */
    val sockets: List<Char> get() = plugs.filter { it != EUROPLUG }.ifEmpty { plugs }

    /** Low (100–127 V) or high (220–240 V) voltage countries. */
    val low: Boolean get() = volts.firstOrNull()?.let { it < 150 } == true

    companion object {
        /**
         * Which sockets each plug goes into: a Europlug (C) into most of Europe's (not old Israeli H),
         * a Schuko (F, as hybrid E/F) into French E too, but not into Italian L or Swiss J.
         */
        private val Fits = mapOf(
            'A' to "AB", 'B' to "B", 'C' to "EFJKLN", 'D' to "D", 'E' to "EF", 'F' to "EF", 'G' to "G", 'H' to "H",
            'I' to "I", 'J' to "J", 'K' to "K", 'L' to "L", 'M' to "M", 'N' to "N", 'O' to "O",
        )

        /** The plugs of [home] that go into [there]'s sockets. */
        fun fitting(home: Power, there: Power): List<Char> = home.plugs.filter { p -> there.sockets.any { it in Fits[p].orEmpty() } }

        /** Which of [there]'s sockets [plug] goes into: a country often has several kinds (Italy's newer F and older L). */
        fun socketsFor(plug: Char, there: Power): List<Char> = there.sockets.filter { it in Fits[plug].orEmpty() }

        /** The plugs a [socket] takes. */
        fun takes(socket: Char): List<Char> = Fits.filterValues { socket in it }.keys.toList()

        /** The sockets [plug] goes into, for the Europlug, which has none of its own. */
        fun fitsInto(plug: Char): List<Char> = Fits[plug].orEmpty().toList()

        const val EUROPLUG = 'C'

        val TYPES: List<Char> = ('A'..'O').toList()

        @Volatile private var cached: Map<String, Power>? = null

        fun all(context: Context): Map<String, Power> = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/plugs.tsv").bufferedReader().useLines { lines ->
                lines.filter { it.isNotBlank() }.map { line ->
                    val f = line.split('\t') + List(4) { "" }
                    fun ints(s: String) = s.split(',').mapNotNull { it.trim().toIntOrNull() }
                    Power(f[0], f[1].split(',').mapNotNull { it.trim().firstOrNull() }, ints(f[2]), ints(f[3]))
                }.associateBy { it.iso }
            }.also { cached = it }
        }
    }
}
