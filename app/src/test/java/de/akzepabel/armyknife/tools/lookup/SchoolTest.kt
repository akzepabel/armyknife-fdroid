package de.akzepabel.armyknife.tools.lookup

import de.akzepabel.armyknife.tools.lookup.school.SchoolEngines
import de.akzepabel.armyknife.tools.lookup.school.SchoolIndex
import de.akzepabel.armyknife.tools.lookup.school.sketchIds
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class SchoolTest {
    @Test fun assetIsComplete() {
        val asset = File("src/main/assets/lookup/school.json")
        val topics = SchoolIndex.parse(asset.readText()).topics
        assertTrue(topics.isNotEmpty())
        assertEquals(topics.size, topics.map { it.id }.toSet().size)
        topics.forEach { t ->
            assertTrue(t.id, t.subject in setOf("Mathe", "Physik", "Chemie"))
            // a rule topic like Teilbarkeit has no formula; every other topic has one
            assertTrue(t.id, (t.tex.isNotBlank() || t.id == "teilbarkeit") && t.title.de.isNotBlank() && t.title.en.isNotBlank() && t.area.de.isNotBlank() && t.area.en.isNotBlank())
            // the English rule box has no German words or decimal commas
            assertFalse(t.id, Regex("[äöüÄÖÜß]|\\{,\\}").containsMatchIn(t.texEn))
            assertTrue(t.id, t.fig == null || t.fig in sketchIds)
            assertTrue(t.id, t.calc == null || SchoolEngines.byId[t.calc] != null)
            if (t.id in setOf("quadrat", "biquad", "quadfkt", "ableitregeln", "kurven", "skalar", "gleichung", "stoffmenge")) assertNotNull(t.id, SchoolEngines.forTopic(t))
            for (blocks in listOf(t.de, t.en)) blocks.forEach { b ->
                assertTrue(t.id, b.body.isNotEmpty() && b.credit.text.isNotBlank() && b.credit.url.startsWith("https://"))
                b.image?.let { assertTrue(t.id, File("src/main/assets/lookup/${it.file}").exists() && it.credit.url.startsWith("https://")) }
            }
            assertTrue(t.id, t.de.isNotEmpty() || t.legendDe.isNotEmpty())
            assertTrue(t.id, t.en.isNotEmpty() || t.legendEn.isNotEmpty())
        }
    }
    @Test fun searchRanksTitlesAndFoldsAccents() {
        val topics = SchoolIndex.parse(File("src/main/assets/lookup/school.json").readText())
        assertTrue(topics.search("pythagoras").isNotEmpty())
        assertEquals(topics.search("Pythágoras"), topics.search("pythagoras"))
    }
    /** Android's ICU regex rejects an unescaped "}" that the JVM accepts: the app crashed on device twice. */
    @Test fun regexLiteralsEscapeClosingBraces() {
        val dir = File("src/main/java/de/akzepabel/armyknife/tools/lookup")
        val literal = Regex("Regex\\(\"((?:[^\"\\\\]|\\\\.)*)\"")
        dir.walk().filter { it.extension == "kt" }.forEach { file ->
            literal.findAll(file.readText()).forEach { m ->
                val pattern = m.groupValues[1]
                var inClass = false
                pattern.forEachIndexed { i, c ->
                    val escaped = pattern.substring(0, i).endsWith("\\\\")
                    if (c == '[' && !escaped) inClass = true
                    if (c == ']' && !escaped) inClass = false
                    if (c == '}' && !escaped && !inClass) {
                        // a quantifier like {2} or {1,3} is fine
                        val open = pattern.lastIndexOf('{', i)
                        val quantifier = open >= 0 && pattern.substring(open + 1, i).matches(Regex("[0-9]+(,[0-9]*)?")) && !pattern.substring(0, open).endsWith("\\\\")
                        assertTrue("${file.name}: unescaped } in $pattern", quantifier)
                    }
                }
            }
        }
    }
}
