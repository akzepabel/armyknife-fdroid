package de.akzepabel.armyknife.tools.lookup

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Every table in the code book has a heading the Tabelle can show (a number or a known title). */
class CodeBookTablesTest {
    @Test fun everyTableHasAHeading() {
        val book = SignalCodeBook.parse(File("src/main/assets/lookup/signal_code.tsv").readText())
        val tables = book.entries.filter { it.kind == "table" }.map { it.code.substringBefore(':') }.distinct()
        val unknown = tables.filter { it.toIntOrNull() == null && it !in SignalCodeBook.TABLE_TITLES }
        assertTrue("no heading for $unknown", unknown.isEmpty())
        assertTrue("M-1" in tables && "UV" in tables)
    }
}
