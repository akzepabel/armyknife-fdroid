package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import de.akzepabel.armyknife.tools.worldclock.fold

/**
 * A Bild of the Binnenschifffahrtsstraßen-Ordnung, Anlage 3 (data/lookup/build_binsch_marks.py): its [number] (27a),
 * the pictures by night and by day (assets lookup/binsch_marks/NAME.webp) and the paragraphs with their wording.
 */
data class VesselMark(val number: String, val night: List<String>, val day: List<String>, val caption: String)

/**
 * Anlage 3: its legend pictures, its notes on reading them, and every Bild, the pictures in assets lookup/[pictures]/; in
 * English in our translation (build_binsch_en.py, "Figure" for "Bild"), the key's pictures with English words.
 */
class BinschMarks(val legend: List<String>, val notes: List<String>, val all: List<VesselMark>) {
    val pictures = "binsch_marks"
    private val folded = all.map { fold(it.caption) }

    /** By number ("27", "Bild 27a"), by paragraph ("3.14") or by a word of the wording ("Fähre"). */
    fun search(query: String): List<VesselMark> {
        val q = query.trim().removePrefix("Bild").removePrefix("bild").removePrefix("Figure").removePrefix("figure").trim()
        if (q.isEmpty()) return all
        val byNumber = all.filter { it.number.equals(q, ignoreCase = true) || it.number.takeWhile { c -> c.isDigit() } == q }
        val f = fold(q)
        val named = if (f.length >= 3 || f.contains('.')) all.indices.filter { folded[it].contains(f) }.map { all[it] } else emptyList()
        return (byNumber + named).distinct()
    }

    companion object {
        fun parse(lines: Sequence<String>): BinschMarks {
            var legend = emptyList<String>()
            var notes = emptyList<String>()
            val marks = mutableListOf<VesselMark>()
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t') + List(5) { "" }
                fun list(s: String) = s.split(';').filter { it.isNotBlank() }
                if (f[0] == "legend") {
                    legend = list(f[3])
                    notes = f[4].split(" / ").filter { it.isNotBlank() }
                } else marks += VesselMark(f[1], list(f[2]), list(f[3]), f[4])
            }
            return BinschMarks(legend, notes, marks)
        }

        @Volatile private var cached: Pair<String, BinschMarks>? = null

        /** German: BinSchStrO Anlage 3; any other language: in English. */
        fun get(context: Context): BinschMarks {
            val name = if (context.resources.configuration.locales[0].language == "de") "binsch_marks" else "binsch_marks_en"
            cached?.let { if (it.first == name) return it.second }
            return synchronized(this) {
                context.assets.open("lookup/$name.tsv").bufferedReader().useLines(::parse).also { cached = name to it }
            }
        }
    }
}

/**
 * A sound signal of Anlage 6: its section (A "Allgemeine Zeichen" …), the heading and case above it, its [tones]
 * (S short, L long, V a series of very short tones, B a group of bell strokes; "*" repeated; empty: no signal), the
 * wording of its tones, its meaning, who gives it and the paragraphs.
 */
data class SoundSignal(
    val section: Char, val sectionTitle: String, val heading: String, val case: String, val tones: String,
    val wording: String, val meaning: String, val who: String, val references: String,
) {
    val repeated: Boolean get() = tones.endsWith('*')
    val playable: Boolean get() = tones.isNotEmpty() && 'B' !in tones

    fun steps(): List<Pair<Boolean, Long>> = toneSteps(tones)
}

/**
 * [tones] (S, L, V; see [SoundSignal]) as on/off spans in ms, timed as Anlage 6's Vorbemerkung says: short 1 s, long 4 s,
 * 1 s apart; very short ¼ s. (The KVR's prolonged blast is four to six seconds: four.)
 */
fun toneSteps(tones: String): List<Pair<Boolean, Long>> {
        val out = mutableListOf<Pair<Boolean, Long>>()
        tones.trimEnd('*').forEach { t ->
            when (t) {
                'S' -> out += listOf(true to 1000L, false to 1000L)
                'L' -> out += listOf(true to 4000L, false to 1000L)
                // "at least six tones": eight of them
                'V' -> repeat(8) { out += listOf(true to 250L, false to 250L) }
            }
        }
        return out
}

/** Anlage 6: its Vorbemerkung and every signal. */
class BinschSounds(val note: String, val all: List<SoundSignal>) {
    companion object {
        fun parse(lines: Sequence<String>): BinschSounds {
            var note = ""
            val all = mutableListOf<SoundSignal>()
            lines.filter { it.isNotBlank() }.forEach { line ->
                val f = line.split('\t') + List(9) { "" }
                if (f[0] == "note") note = f[5]
                else all += SoundSignal(f[0].firstOrNull() ?: 'A', f[1], f[2], f[3], f[4], f[5], f[6], f[7], f[8])
            }
            return BinschSounds(note, all)
        }

        @Volatile private var cached: Pair<String, BinschSounds>? = null

        /** German: BinSchStrO Anlage 6; any other language: in English (build_binsch_en.py). */
        fun get(context: Context): BinschSounds {
            val name = if (context.resources.configuration.locales[0].language == "de") "binsch_sounds" else "binsch_sounds_en"
            cached?.let { if (it.first == name) return it.second }
            return synchronized(this) {
                context.assets.open("lookup/$name.tsv").bufferedReader().useLines(::parse).also { cached = name to it }
            }
        }
    }
}
