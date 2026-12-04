package de.akzepabel.armyknife.tools.lookup

import android.content.Context
import java.security.MessageDigest

internal data class OutdoorsRow(
    val tool: String,
    val kind: String,
    val num: String,
    val english: String,
    val figure: String,
    val german: String?,
) {
    fun text(de: Boolean) = if (de) german ?: english else english
}

internal data class OutdoorsPage(val tool: String, val index: Int, val title: OutdoorsRow, val rows: List<OutdoorsRow>) {
    val id get() = "$tool:$index"
}

internal data class OutdoorsChapter(val tool: String, val title: OutdoorsRow, val intro: List<OutdoorsRow>, val pages: List<OutdoorsPage>)

internal data class OutdoorsHit(val label: String, val page: OutdoorsPage, val rowIndex: Int?) {
    val route get() = if (rowIndex == null) page.id else "${page.id}:$rowIndex"
}

internal class OutdoorsBook(val rows: List<OutdoorsRow>) {
    val chapters: List<OutdoorsChapter> = listOf("knots", "clouds", "shelter", "water", "fire").map { tool ->
        val own = rows.filter { it.tool == tool }
        val title = own[1]
        val heading = if (tool == "clouds") "h2" else "h1"
        val content = own.drop(2)
        val starts = content.indices.filter { content[it].kind == heading }
        OutdoorsChapter(tool, title, content.take(starts.first()), starts.mapIndexed { n, start ->
            OutdoorsPage(tool, n, content[start], content.subList(start + 1, starts.getOrNull(n + 1) ?: content.size))
        })
    }

    fun page(id: String): OutdoorsPage? = chapters.flatMap { it.pages }.firstOrNull { it.id == id }

    fun search(query: String, de: Boolean): List<OutdoorsHit> {
        val needle = query.trim().lowercase()
        if (needle.length < 2) return emptyList()
        return chapters.flatMap { chapter ->
            val chapterHit = if (chapter.title.text(de).lowercase().contains(needle))
                listOf(OutdoorsHit(chapter.title.text(de), chapter.pages.first(), null)) else emptyList()
            chapterHit + chapter.pages.flatMap { page ->
                val titleHit = if (page.title.text(de).lowercase().contains(needle))
                    listOf(OutdoorsHit(page.title.text(de), page, null)) else emptyList()
                titleHit + page.rows.mapIndexedNotNull { index, row ->
                    val label = when {
                        row.kind in setOf("h1", "h2", "h3", "cap") -> row.text(de)
                        row.kind == "li" && page.tool in setOf("knots", "fire") -> leadTerm(row.text(de))
                        else -> null
                    }
                    label?.takeIf { it.lowercase().contains(needle) }?.let { OutdoorsHit(it, page, index) }
                }
            }
        }.take(12)
    }

    /** The manual's definition-style bullets begin with a short name, then prose. */
    private fun leadTerm(text: String): String? {
        val end = listOf(text.indexOf(". "), text.indexOf(" (")).filter { it > 0 }.minOrNull() ?: return null
        return text.substring(0, end).trim().takeIf { it.length in 2..40 }
    }

    companion object {
        fun key(tool: String, kind: String, num: String, text: String): String =
            MessageDigest.getInstance("SHA-1").digest("$tool|$kind|$num|$text".toByteArray(Charsets.UTF_8))
                .take(4).joinToString("") { "%02x".format(it) }

        fun parse(english: Sequence<String>, german: Sequence<String>): OutdoorsBook {
            val translations = german.drop(1).mapNotNull { line ->
                val split = line.split('\t', limit = 2)
                if (split.size == 2) split[0] to split[1] else null
            }.toMap()
            val rows = english.drop(1).mapNotNull { line ->
                val cells = line.split('\t')
                if (cells.size != 5) null else OutdoorsRow(cells[0], cells[1], cells[2], cells[3], cells[4],
                    translations[key(cells[0], cells[1], cells[2], cells[3])])
            }.toList()
            return OutdoorsBook(rows)
        }
    }
}

internal object OutdoorsIndex {
    @Volatile private var cached: OutdoorsBook? = null
    fun get(context: Context): OutdoorsBook = cached ?: synchronized(this) {
        cached ?: OutdoorsBook.parse(
            context.assets.open("lookup/outdoors_en.tsv").bufferedReader().use { it.readLines() }.asSequence(),
            context.assets.open("lookup/outdoors_de.tsv").bufferedReader().use { it.readLines() }.asSequence(),
        ).also { cached = it }
    }
}
