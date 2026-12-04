package de.akzepabel.armyknife.tools.spot

import de.akzepabel.armyknife.tools.lookup.StreetAddress
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AddressNoteTest {
    private val bamberg = StreetAddress("Domplatz 2", "96049 Bamberg")

    @Test fun emptyNoteGetsTheAddress() = assertEquals("Domplatz 2, 96049 Bamberg", addressNote("", bamberg))

    @Test fun noteKeepsItsTextFirst() = assertEquals("Auto, Domplatz 2, 96049 Bamberg", addressNote("Auto", bamberg))

    @Test fun noStreetOnlyThePlace() = assertEquals("96049 Bamberg", addressNote("", StreetAddress("", "96049 Bamberg")))

    @Test fun aLongerNoteFitsWhole() = assertEquals(
        "Parkhaus Zentrum, Ebene 3, Reihe F, Stellplatz 42, Lange Straße 12, 96047 Bamberg (Inselstadt)",
        addressNote("Parkhaus Zentrum, Ebene 3, Reihe F, Stellplatz 42", StreetAddress("Lange Straße 12", "96047 Bamberg (Inselstadt)")),
    )

    @Test fun tooLongDropsThePostcodeThenCuts() {
        val note = "Parkhaus Zentrum, Ebene 3, Reihe F, Stellplatz 42, gleich neben dem Aufzug zur Fußgängerzone, Ausfahrt über die Rampe hinten"
        val long = addressNote(note, StreetAddress("Lange Straße 12", "96047 Bamberg (Inselstadt)"))
        assertTrue(long.length <= 160)
        assertTrue(!long.contains("96047"))
    }
}
