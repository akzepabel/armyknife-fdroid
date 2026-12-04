package de.akzepabel.armyknife

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareTextTest {
    @Test fun sharedPlainTextIsTrimmed() {
        assertEquals("DE89 3704", extractSharedText(Intent.ACTION_SEND, "text/plain", "  DE89 3704\n", null))
    }

    @Test fun selectedTextUsesProcessTextExtra() {
        assertEquals("#BB1E10", extractSharedText(Intent.ACTION_PROCESS_TEXT, null, "ignored", " #BB1E10 "))
    }

    @Test fun onlyFirst500CharactersAreSearched() {
        val text = "x".repeat(501)
        assertEquals("x".repeat(500), extractSharedText(Intent.ACTION_SEND, "text/plain", text, null))
    }

    @Test fun unsupportedOrEmptyInputIsIgnored() {
        assertNull(extractSharedText(Intent.ACTION_SEND, "image/png", "text", null))
        assertNull(extractSharedText(Intent.ACTION_SEND, "text/plain", "  ", null))
        assertNull(extractSharedText("other", "text/plain", "text", null))
    }
}
