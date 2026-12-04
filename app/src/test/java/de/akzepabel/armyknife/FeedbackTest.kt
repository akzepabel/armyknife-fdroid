package de.akzepabel.armyknife

import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackTest {
    @Test fun crashBufferDropsOldestAndCapsEachFile() {
        val dir = Files.createTempDirectory("crash-buffer").toFile()
        try {
            val store = CrashLogStore(dir)
            repeat(7) { store.write("crash $it") }
            val files = dir.listFiles().orEmpty()
            assertEquals(5, files.size)
            assertFalse(files.any { it.readText() == "crash 0" || it.readText() == "crash 1" })
            assertEquals("crash 6", store.newest()?.readText())
            store.write("é".repeat(40_000))
            assertTrue(store.newest()!!.length() <= CrashLogStore.MAX_BYTES)
            assertFalse(store.newest()!!.readText().contains('\uFFFD'))
            store.clear()
            assertEquals(null, store.newest())
        } finally { dir.deleteRecursively() }
    }

    @Test fun mailBodiesHaveStructuredLabelsAndEmptyDescription() {
        assertEquals("App version: 1.10\nAndroid version: 16",
            MailBodies.feedback("App version", "1.10", "Android version", "16"))
        assertEquals("Tabelle: enumbers\nEintrag: E 100\nApp-Version: 1.10\nSprache: de\nBeschreibung: ",
            MailBodies.error("Tabelle", "enumbers", "Eintrag", "E 100", "App-Version", "1.10", "Sprache", "de", "Beschreibung"))
    }

    @Test fun changelogExtractionStopsAtNextVersion() {
        val source = "# Changelog\n\n## 1.10 (today)\n\n- New\n  - Detail\n\n## 1.9 (before)\n\n- Old\n"
        assertEquals("## 1.10 (today)\n\n- New\n  - Detail", WhatsNew.section(source, "1.10"))
        assertEquals("", WhatsNew.section(source, "1.11"))
    }
}
