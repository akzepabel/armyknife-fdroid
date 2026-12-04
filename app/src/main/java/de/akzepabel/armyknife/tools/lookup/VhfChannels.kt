package de.akzepabel.armyknife.tools.lookup

import android.content.Context

/**
 * A maritime VHF voice channel from the Bundesnetzagentur's VVSB (data/lookup/build_vhf.py): the ship's transmit and
 * receive frequency (MHz, as printed: "156,800") and the conditions of use at sea and inland.
 */
data class VhfChannel(val channel: String, val transmit: String, val receive: String, val sea: String, val inland: String) {
    val simplex: Boolean get() = transmit == receive
}

class VhfChannels(val all: List<VhfChannel>) {
    /** By channel ("16", "6" for 06, "Kanal 16") or by frequency ("156,8", "156.800"). */
    fun search(query: String): List<VhfChannel> {
        val q = query.trim().removePrefix("Kanal").removePrefix("kanal").removePrefix("Ch").removePrefix("ch").trim()
        if (q.isEmpty()) return all
        val digits = q.trimStart('0')
        val byChannel = all.filter { it.channel == q || it.channel.trimStart('0') == digits }
        val mhz = q.replace('.', ',')
        val byFrequency = if (mhz.contains(',')) all.filter { it.transmit.startsWith(mhz) || it.receive.startsWith(mhz) } else emptyList()
        return (byChannel + byFrequency).distinct()
    }

    companion object {
        fun parse(lines: Sequence<String>) = VhfChannels(
            lines.filter { it.isNotBlank() }.map { line ->
                val f = line.split('\t') + List(5) { "" }
                VhfChannel(f[0], f[1], f[2], f[3], f[4])
            }.toList(),
        )

        @Volatile private var cached: VhfChannels? = null

        fun get(context: Context): VhfChannels = cached ?: synchronized(this) {
            cached ?: context.assets.open("lookup/vhf.tsv").bufferedReader().useLines(::parse).also { cached = it }
        }
    }
}
